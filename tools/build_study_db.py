#!/usr/bin/env python3
"""Build the compact study database: cross-references, morphology, Strong's.

OpenBible.info cross-references are CC BY.
MorphGNT lemmatization and parsing are CC BY-SA 3.0; the SBLGNT wording is CC BY 4.0.
OSHB lemma and morphology are CC BY 4.0. Strong's dictionaries are public domain.
"""

from __future__ import annotations

import gzip
import re
import sqlite3
import struct
import sys
import unicodedata
import zipfile
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from build_scripture_db import (  # noqa: E402
    CANTILLATION,
    OSIS_TO_ID,
    SRC,
    clean_hebrew_word,
    load_verse_map,
    local,
    parse_osis,
)

ROOT = Path(__file__).resolve().parent.parent
OUT = Path("/tmp/bible-12/study-check.db")
BUNDLE = ROOT / "app" / "src" / "main" / "assets" / "study.bin.gz"
CROSS = Path("/tmp/bible-12/cross-references.zip")
MORPH = Path("/tmp/bible-12/morphgnt.zip")
STRONGS = Path("/tmp/bible-12/strongs.zip")

# OpenBible abbreviations that differ from the scripture builder's OSIS map.
OB_BOOK = dict(OSIS_TO_ID)
OB_BOOK.update({
    "Gen": 1, "Exod": 2, "Lev": 3, "Num": 4, "Deut": 5, "Josh": 6, "Judg": 7,
    "Ruth": 8, "1Sam": 9, "2Sam": 10, "1Kgs": 11, "2Kgs": 12, "1Chr": 13, "2Chr": 14,
    "Ezra": 15, "Neh": 16, "Esth": 17, "Job": 18, "Ps": 19, "Prov": 20, "Eccl": 21,
    "Song": 22, "Isa": 23, "Jer": 24, "Lam": 25, "Ezek": 26, "Dan": 27, "Hos": 28,
    "Joel": 29, "Amos": 30, "Obad": 31, "Jonah": 32, "Mic": 33, "Nah": 34, "Hab": 35,
    "Zeph": 36, "Hag": 37, "Zech": 38, "Mal": 39, "Matt": 40, "Mark": 41, "Luke": 42,
    "John": 43, "Acts": 44, "Rom": 45, "1Cor": 46, "2Cor": 47, "Gal": 48, "Eph": 49,
    "Phil": 50, "Col": 51, "1Thess": 52, "2Thess": 53, "1Tim": 54, "2Tim": 55,
    "Titus": 56, "Phlm": 57, "Heb": 58, "Jas": 59, "1Pet": 60, "2Pet": 61,
    "1John": 62, "2John": 63, "3John": 64, "Jude": 65, "Rev": 66,
    "1Sam": 9, "2Sam": 10,
})


def pack(book: int, chapter: int, verse: int) -> int:
    return book * 65536 + chapter * 256 + verse


def fold_greek(text: str) -> str:
    nfd = unicodedata.normalize("NFD", text)
    bare = "".join(ch for ch in nfd if not unicodedata.combining(ch))
    return bare.lower().replace("ς", "σ")


def text_of(el: ET.Element) -> str:
    return "".join(el.itertext())


def clean_def(raw: str) -> str:
    text = re.sub(r"\s+", " ", raw).strip()
    text = text.replace("--", "").replace(":", " ")
    text = re.sub(r"\s+", " ", text).strip(" ;,-")
    return text


def load_cross_refs() -> list[tuple[int, int, int]]:
    rows = []
    unknown = set()
    with zipfile.ZipFile(CROSS) as zf:
        with zf.open("cross_references.txt") as handle:
            for line in handle.read().decode("utf-8").splitlines()[1:]:
                src_s, dst_s, votes_s = line.split("\t")
                src = parse_ob(src_s, unknown)
                dst = parse_ob(dst_s, unknown)
                votes = int(votes_s)
                if src is None or dst is None or src == dst or votes < 1:
                    continue
                rows.append((pack(*src), pack(*dst), votes))
    if unknown:
        print("unknown OpenBible books", sorted(unknown))
    return rows


def parse_ob(ref: str, unknown: set[str]) -> tuple[int, int, int] | None:
    # A range such as Ps.148.4-Ps.148.5 is stored as its first verse.
    ref = ref.split("-", 1)[0]
    pieces = ref.split(".")
    if len(pieces) != 3:
        unknown.add(ref)
        return None
    book_s, chapter_s, verse_s = pieces
    book = OB_BOOK.get(book_s)
    if book is None:
        unknown.add(book_s)
        return None
    return book, int(chapter_s), int(verse_s)


def load_greek_dict() -> tuple[dict[str, list[int]], list[tuple]]:
    path = "strongs-master/greek/StrongsGreekDictionaryXML_1.4/strongsgreek.xml"
    by_lemma: dict[str, list[int]] = {}
    entries = []
    with zipfile.ZipFile(STRONGS) as zf:
        root = ET.fromstring(zf.read(path))
    for entry in root.iter("entry"):
        num = int(entry.attrib["strongs"])
        greek = ""
        for el in entry:
            if el.tag == "greek" and not greek:
                greek = el.attrib.get("unicode", "")
        gloss = clean_def(text_of(next((el for el in entry if el.tag == "kjv_def"), entry)))
        definition = clean_def(text_of(next((el for el in entry if el.tag == "strongs_def"), entry)))
        if len(definition) > 500:
            definition = definition[:497].rstrip() + "…"
        entries.append(("G", num, greek, gloss[:180], definition))
        key = fold_greek(greek)
        if key:
            by_lemma.setdefault(key, []).append(num)
    return by_lemma, entries


def load_hebrew_dict() -> list[tuple]:
    path = "strongs-master/hebrew/StrongHebrewG.xml"
    ns = {"o": "http://www.bibletechnologies.net/2003/OSIS/namespace"}
    entries = []
    with zipfile.ZipFile(STRONGS) as zf:
        root = ET.fromstring(zf.read(path))
    for div in root.findall(".//o:div", ns):
        if div.attrib.get("type") != "entry":
            continue
        word = div.find("o:w", ns)
        if word is None:
            continue
        ident = word.attrib.get("ID", "")
        if not ident.startswith("H"):
            continue
        num = int(re.sub(r"\D", "", ident) or "0")
        lemma = word.attrib.get("lemma", word.text or "")
        items = [clean_def(text_of(item)) for item in div.findall(".//o:item", ns)]
        items = [item for item in items if item]
        gloss = items[0][:180] if items else lemma
        definition = "; ".join(items)
        if len(definition) > 500:
            definition = definition[:497].rstrip() + "…"
        entries.append(("H", num, lemma, gloss, definition))
    return entries


def load_greek_words(by_lemma: dict[str, list[int]]) -> list[tuple]:
    rows = []
    with zipfile.ZipFile(MORPH) as zf:
        names = [name for name in zf.namelist() if name.endswith("-morphgnt.txt")]
        for name in sorted(names):
            for line in zf.read(name).decode("utf-8").splitlines():
                parts = line.split()
                if len(parts) < 7:
                    continue
                bcv, pos, parsing = parts[0], parts[1], parts[2]
                surface, lemma = parts[4], parts[6]
                book = 39 + int(bcv[0:2])
                chapter = int(bcv[2:4])
                verse = int(bcv[4:6])
                key = fold_greek(lemma)
                matches = by_lemma.get(key, [])
                strong = matches[0] if len(matches) == 1 else 0
                morph = f"{pos} {parsing}"
                rows.append((pack(book, chapter, verse), surface, lemma, strong, morph))
    return rows


def hebrew_strong(lemma: str) -> tuple[int, str]:
    numbers = re.findall(r"\d+", lemma)
    if not numbers:
        return 0, lemma
    return int(numbers[-1]), lemma


def load_hebrew_words() -> list[tuple]:
    verse_map = load_verse_map()
    wlc = SRC / "morphhb" / "wlc"
    raw: dict[tuple[str, int, int], list[tuple]] = {}
    for path in sorted(wlc.glob("*.xml")):
        if path.name == "VerseMap.xml":
            continue
        root = ET.parse(path).getroot()
        cur: tuple[str, int, int] | None = None
        for el in root.iter():
            tag = local(el.tag)
            if tag == "verse" and el.attrib.get("osisID") and "eID" not in el.attrib:
                parsed = parse_osis(el.attrib["osisID"].split()[0])
                cur = parsed
                continue
            if cur is None or tag != "w":
                continue
            if el.attrib.get("type") == "x-ketiv":
                continue
            surface = clean_hebrew_word(el.text or "")
            surface = CANTILLATION.sub("", surface)
            if not surface:
                continue
            lemma = el.attrib.get("lemma", "")
            morph = el.attrib.get("morph", "")
            strong, lemma_text = hebrew_strong(lemma)
            raw.setdefault(cur, []).append((surface, lemma_text, strong, morph))
    grouped: dict[tuple[int, int, int], list[tuple]] = {}
    consumed = set()
    for wlc_ref, targets in verse_map.items():
        words = raw.get(wlc_ref)
        if not words:
            continue
        consumed.add(wlc_ref)
        book_id = OSIS_TO_ID.get(wlc_ref[0])
        if not book_id:
            continue
        for chapter, verse in targets:
            grouped.setdefault((book_id, chapter, verse), []).extend(words)
    for ref, words in raw.items():
        if ref in consumed:
            continue
        book_id = OSIS_TO_ID.get(ref[0])
        if not book_id:
            continue
        grouped.setdefault((book_id, ref[1], ref[2]), []).extend(words)
    rows = []
    for (book, chapter, verse), words in grouped.items():
        bcv = pack(book, chapter, verse)
        for surface, lemma, strong, morph in words:
            rows.append((bcv, surface, lemma, strong, morph))
    return rows


def main() -> None:
    print("loading dictionaries")
    greek_index, greek_entries = load_greek_dict()
    hebrew_entries = load_hebrew_dict()
    print("strongs", len(greek_entries), len(hebrew_entries))
    print("loading greek words")
    greek = load_greek_words(greek_index)
    matched = sum(1 for row in greek if row[3])
    print("greek words", len(greek), "unique strong", matched)
    print("loading hebrew words")
    hebrew = load_hebrew_words()
    print("hebrew words", len(hebrew))
    print("loading cross references")
    refs = load_cross_refs()
    print("refs", len(refs))

    if OUT.exists():
        OUT.unlink()
    conn = sqlite3.connect(OUT)
    conn.executescript(
        """
        CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
        CREATE TABLE xref (src INTEGER NOT NULL, dst INTEGER NOT NULL, votes INTEGER NOT NULL);
        CREATE INDEX xref_src ON xref(src, votes DESC);
        CREATE TABLE lemma (id INTEGER PRIMARY KEY, text TEXT NOT NULL);
        CREATE TABLE morph (id INTEGER PRIMARY KEY, text TEXT NOT NULL);
        CREATE TABLE gword (
          bcv INTEGER NOT NULL,
          pos INTEGER NOT NULL,
          strong INTEGER NOT NULL,
          lemma INTEGER NOT NULL,
          morph INTEGER NOT NULL
        );
        CREATE INDEX gword_bcv ON gword(bcv, pos);
        CREATE INDEX gword_lemma ON gword(lemma);
        CREATE TABLE hword (
          bcv INTEGER NOT NULL,
          pos INTEGER NOT NULL,
          strong INTEGER NOT NULL,
          lemma INTEGER NOT NULL,
          morph INTEGER NOT NULL
        );
        CREATE INDEX hword_bcv ON hword(bcv, pos);
        CREATE INDEX hword_strong ON hword(strong);
        CREATE TABLE strong (
          lang TEXT NOT NULL,
          num INTEGER NOT NULL,
          lemma TEXT NOT NULL,
          gloss TEXT NOT NULL,
          definition TEXT NOT NULL,
          PRIMARY KEY (lang, num)
        );
        """
    )
    conn.executemany("INSERT INTO strong VALUES (?,?,?,?,?)", greek_entries + hebrew_entries)
    conn.executemany("INSERT INTO xref VALUES (?,?,?)", refs)
    lemmas: dict[str, int] = {}
    morphs: dict[str, int] = {}

    def lid(text: str) -> int:
        found = lemmas.get(text)
        if found is None:
            found = len(lemmas) + 1
            lemmas[text] = found
        return found

    def mid(text: str) -> int:
        found = morphs.get(text)
        if found is None:
            found = len(morphs) + 1
            morphs[text] = found
        return found

    def numbered(rows: list[tuple]) -> list[tuple]:
        out = []
        last = None
        pos = 0
        ordered = sorted(rows, key=lambda row: row[0])
        for bcv, _surface, lemma, strong, morph in ordered:
            pos = 0 if bcv != last else pos + 1
            last = bcv
            out.append((bcv, pos, strong, lid(lemma), mid(morph)))
        return out

    greek_rows = numbered(greek)
    hebrew_rows = numbered(hebrew)
    conn.executemany("INSERT INTO gword VALUES (?,?,?,?,?)", greek_rows)
    conn.executemany("INSERT INTO hword VALUES (?,?,?,?,?)", hebrew_rows)
    conn.executemany("INSERT INTO lemma VALUES (?,?)", [(i, t) for t, i in lemmas.items()])
    conn.executemany("INSERT INTO morph VALUES (?,?)", [(i, t) for t, i in morphs.items()])
    conn.executemany(
        "INSERT INTO meta VALUES (?,?)",
        [
            ("openbible", "OpenBible.info cross references, CC BY, file dated 2026-11-30"),
            ("morphgnt", "MorphGNT SBLGNT edition 6.12, morphology CC BY-SA 3.0, Tauber 2017"),
            ("oshb", "Open Scriptures Hebrew Bible morphology, CC BY 4.0"),
            ("strongs", "Strong's dictionaries, public domain, 1890"),
        ],
    )
    conn.commit()
    conn.execute("VACUUM")
    conn.commit()
    # sanity
    gen = pack(1, 1, 1)
    matt = pack(40, 1, 1)
    print("Gen 1:1 refs", conn.execute("SELECT COUNT(*) FROM xref WHERE src=?", (gen,)).fetchone()[0])
    print("Matt 1:1 greek", conn.execute(
        "SELECT g.strong, l.text, m.text FROM gword g JOIN lemma l ON l.id=g.lemma JOIN morph m ON m.id=g.morph WHERE g.bcv=? ORDER BY g.pos LIMIT 4",
        (matt,),
    ).fetchall())
    print("Gen 1:1 hebrew", conn.execute(
        "SELECT h.strong, l.text, m.text FROM hword h JOIN lemma l ON l.id=h.lemma JOIN morph m ON m.id=h.morph WHERE h.bcv=? ORDER BY h.pos LIMIT 4",
        (gen,),
    ).fetchall())
    conn.close()
    write_bundle(refs, greek_rows, hebrew_rows, lemmas, morphs, greek_entries + hebrew_entries)
    if OUT.exists():
        OUT.unlink()


def write_bundle(refs, greek_rows, hebrew_rows, lemmas, morphs, entries) -> None:
    def p32(n: int) -> bytes:
        return struct.pack("<I", n)

    def p16(n: int) -> bytes:
        return struct.pack("<H", n & 0xFFFF)

    def sstr(text: str) -> bytes:
        raw = text.encode("utf-8")[:2000]
        return p16(len(raw)) + raw

    blob = bytearray()
    blob += b"MFS1"
    ordered_refs = sorted(refs, key=lambda row: (row[0], -row[2], row[1]))
    blob += p32(len(ordered_refs))
    for src, dst, votes in ordered_refs:
        blob += p32(src) + p32(dst) + p16(min(votes, 65535))
    for rows in (greek_rows, hebrew_rows):
        blob += p32(len(rows))
        for bcv, pos, strong, lemma, morph in rows:
            blob += p32(bcv) + p16(pos) + p16(strong) + p16(lemma) + p16(morph)
    lemma_by_id = [""] * (len(lemmas) + 1)
    for text, index in lemmas.items():
        lemma_by_id[index] = text
    morph_by_id = [""] * (len(morphs) + 1)
    for text, index in morphs.items():
        morph_by_id[index] = text
    blob += p32(len(lemmas))
    for text in lemma_by_id[1:]:
        blob += sstr(text)
    blob += p32(len(morphs))
    for text in morph_by_id[1:]:
        blob += sstr(text)
    blob += p32(len(entries))
    for lang, num, lemma, gloss, definition in entries:
        blob += lang[:1].encode("ascii") + p16(num) + sstr(lemma) + sstr(gloss) + sstr(definition)
    payload = gzip.compress(bytes(blob), 9)
    BUNDLE.write_bytes(payload)
    print("bundle", BUNDLE, "raw", len(blob), "gzip", len(payload))


if __name__ == "__main__":
    main()
