#!/usr/bin/env python3
"""Build the offline scripture SQLite database for Miller Family Bible.

Reads public-domain and openly licensed sources from $BIBLE_SRC
(default /tmp/bible-sources) and writes app/src/main/assets/scripture.db.

Sources (see docs/SOURCES.md):
  BSB USFM          public domain          BSB-publishing/bsb2usfm v5.24
  WEB USFM          public domain          eBible.org eng-web
  KJV USFM          public domain          eBible.org eng-kjv (1769 text)
  SBLGNT + apparatus CC BY 4.0             Faithlife/SBLGNT
  Westminster Leningrad Codex (OSHB XML)   text public domain; file CC BY 4.0
  Swete Septuagint  GPL-3.0 transcription  eliranwong/LXX-Swete-1930
"""

from __future__ import annotations

import os
import re
import sqlite3
import unicodedata
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = Path(os.environ.get("BIBLE_SRC", "/tmp/bible-sources"))
OUT = ROOT / "app" / "src" / "main" / "assets" / "scripture.db"

# id, osis, name, abbrev, testament, chapters, usfm
BOOKS = [
    (1, "Gen", "Genesis", "Gen", "OT", 50, "GEN"),
    (2, "Exod", "Exodus", "Exod", "OT", 40, "EXO"),
    (3, "Lev", "Leviticus", "Lev", "OT", 27, "LEV"),
    (4, "Num", "Numbers", "Num", "OT", 36, "NUM"),
    (5, "Deut", "Deuteronomy", "Deut", "OT", 34, "DEU"),
    (6, "Josh", "Joshua", "Josh", "OT", 24, "JOS"),
    (7, "Judg", "Judges", "Judg", "OT", 21, "JDG"),
    (8, "Ruth", "Ruth", "Ruth", "OT", 4, "RUT"),
    (9, "1Sam", "1 Samuel", "1 Sam", "OT", 31, "1SA"),
    (10, "2Sam", "2 Samuel", "2 Sam", "OT", 24, "2SA"),
    (11, "1Kgs", "1 Kings", "1 Kgs", "OT", 22, "1KI"),
    (12, "2Kgs", "2 Kings", "2 Kgs", "OT", 25, "2KI"),
    (13, "1Chr", "1 Chronicles", "1 Chr", "OT", 29, "1CH"),
    (14, "2Chr", "2 Chronicles", "2 Chr", "OT", 36, "2CH"),
    (15, "Ezra", "Ezra", "Ezra", "OT", 10, "EZR"),
    (16, "Neh", "Nehemiah", "Neh", "OT", 13, "NEH"),
    (17, "Esth", "Esther", "Esth", "OT", 10, "EST"),
    (18, "Job", "Job", "Job", "OT", 42, "JOB"),
    (19, "Ps", "Psalms", "Ps", "OT", 150, "PSA"),
    (20, "Prov", "Proverbs", "Prov", "OT", 31, "PRO"),
    (21, "Eccl", "Ecclesiastes", "Eccl", "OT", 12, "ECC"),
    (22, "Song", "Song of Solomon", "Song", "OT", 8, "SNG"),
    (23, "Isa", "Isaiah", "Isa", "OT", 66, "ISA"),
    (24, "Jer", "Jeremiah", "Jer", "OT", 52, "JER"),
    (25, "Lam", "Lamentations", "Lam", "OT", 5, "LAM"),
    (26, "Ezek", "Ezekiel", "Ezek", "OT", 48, "EZK"),
    (27, "Dan", "Daniel", "Dan", "OT", 12, "DAN"),
    (28, "Hos", "Hosea", "Hos", "OT", 14, "HOS"),
    (29, "Joel", "Joel", "Joel", "OT", 3, "JOL"),
    (30, "Amos", "Amos", "Amos", "OT", 9, "AMO"),
    (31, "Obad", "Obadiah", "Obad", "OT", 1, "OBA"),
    (32, "Jonah", "Jonah", "Jonah", "OT", 4, "JON"),
    (33, "Mic", "Micah", "Mic", "OT", 7, "MIC"),
    (34, "Nah", "Nahum", "Nah", "OT", 3, "NAM"),
    (35, "Hab", "Habakkuk", "Hab", "OT", 3, "HAB"),
    (36, "Zeph", "Zephaniah", "Zeph", "OT", 3, "ZEP"),
    (37, "Hag", "Haggai", "Hag", "OT", 2, "HAG"),
    (38, "Zech", "Zechariah", "Zech", "OT", 14, "ZEC"),
    (39, "Mal", "Malachi", "Mal", "OT", 4, "MAL"),
    (40, "Matt", "Matthew", "Matt", "NT", 28, "MAT"),
    (41, "Mark", "Mark", "Mark", "NT", 16, "MRK"),
    (42, "Luke", "Luke", "Luke", "NT", 24, "LUK"),
    (43, "John", "John", "John", "NT", 21, "JHN"),
    (44, "Acts", "Acts", "Acts", "NT", 28, "ACT"),
    (45, "Rom", "Romans", "Rom", "NT", 16, "ROM"),
    (46, "1Cor", "1 Corinthians", "1 Cor", "NT", 16, "1CO"),
    (47, "2Cor", "2 Corinthians", "2 Cor", "NT", 13, "2CO"),
    (48, "Gal", "Galatians", "Gal", "NT", 6, "GAL"),
    (49, "Eph", "Ephesians", "Eph", "NT", 6, "EPH"),
    (50, "Phil", "Philippians", "Phil", "NT", 4, "PHP"),
    (51, "Col", "Colossians", "Col", "NT", 4, "COL"),
    (52, "1Thess", "1 Thessalonians", "1 Thess", "NT", 5, "1TH"),
    (53, "2Thess", "2 Thessalonians", "2 Thess", "NT", 3, "2TH"),
    (54, "1Tim", "1 Timothy", "1 Tim", "NT", 6, "1TI"),
    (55, "2Tim", "2 Timothy", "2 Tim", "NT", 4, "2TI"),
    (56, "Titus", "Titus", "Titus", "NT", 3, "TIT"),
    (57, "Phlm", "Philemon", "Phlm", "NT", 1, "PHM"),
    (58, "Heb", "Hebrews", "Heb", "NT", 13, "HEB"),
    (59, "Jas", "James", "Jas", "NT", 5, "JAS"),
    (60, "1Pet", "1 Peter", "1 Pet", "NT", 5, "1PE"),
    (61, "2Pet", "2 Peter", "2 Pet", "NT", 3, "2PE"),
    (62, "1John", "1 John", "1 John", "NT", 5, "1JN"),
    (63, "2John", "2 John", "2 John", "NT", 1, "2JN"),
    (64, "3John", "3 John", "3 John", "NT", 1, "3JN"),
    (65, "Jude", "Jude", "Jude", "NT", 1, "JUD"),
    (66, "Rev", "Revelation", "Rev", "NT", 22, "REV"),
]

USFM_TO_ID = {b[6]: b[0] for b in BOOKS}
OSIS_TO_ID = {b[1]: b[0] for b in BOOKS}
# OSHB uses a few longer OSIS book codes.
OSIS_TO_ID.update({
    "Exod": 2, "Deut": 5, "Josh": 6, "Judg": 7, "1Sam": 9, "2Sam": 10,
    "1Kgs": 11, "2Kgs": 12, "1Chr": 13, "2Chr": 14, "Ezra": 15, "Neh": 16,
    "Esth": 17, "Ps": 19, "Prov": 20, "Eccl": 21, "Song": 22, "Ezek": 26,
    "Joel": 29, "Obad": 31, "Jonah": 32, "Micah": 33, "Nah": 34, "Hab": 35,
    "Zeph": 36, "Hag": 37, "Zech": 38, "Mal": 39,
})

SBL_TO_ID = {
    "Matt": 40, "Mark": 41, "Luke": 42, "John": 43, "Acts": 44, "Rom": 45,
    "1Cor": 46, "2Cor": 47, "Gal": 48, "Eph": 49, "Phil": 50, "Col": 51,
    "1Thess": 52, "2Thess": 53, "1Tim": 54, "2Tim": 55, "Titus": 56, "Phlm": 57,
    "Heb": 58, "Jas": 59, "1Pet": 60, "2Pet": 61, "1John": 62, "2John": 63,
    "3John": 64, "Jude": 65, "Rev": 66,
}

# Eliran Wong LXX-Swete-1930 book codes -> protestant book id.
# Dat is Theodotion's Daniel, which is the Greek Daniel this transcription
# aligns to the 12-chapter English book. The Old Greek "Dan" is skipped.
LXX_TO_ID = {
    "Gen": 1, "Exo": 2, "Lev": 3, "Num": 4, "Deu": 5, "Jos": 6, "Jdg": 7,
    "Rut": 8, "1Sa": 9, "2Sa": 10, "1Ki": 11, "2Ki": 12, "1Ch": 13, "2Ch": 14,
    "Ezr": 15, "Neh": 16, "Est": 17, "Job": 18, "Psa": 19, "Pro": 20, "Ecc": 21,
    "Sol": 22, "Isa": 23, "Jer": 24, "Lam": 25, "Eze": 26, "Dat": 27, "Hos": 28,
    "Joe": 29, "Amo": 30, "Oba": 31, "Jon": 32, "Mic": 33, "Nah": 34, "Hab": 35,
    "Zep": 36, "Hag": 37, "Zec": 38, "Mal": 39,
}

MARKER = re.compile(r"\\(\+?)([A-Za-z0-9]+)(\*)?")
HEADING = {
    "id", "ide", "h", "toc1", "toc2", "toc3", "mt", "mt1", "mt2", "mt3",
    "ms", "ms1", "ms2", "s", "s1", "s2", "s3", "r", "sr", "sp", "d", "cl",
    "qa", "rem", "sts", "restore", "periph", "fig", "cat", "ndx", "lit", "ili",
}
PARA = {"p", "m", "mi", "nb", "b", "q", "q1", "q2", "q3", "qr", "qc", "qm",
        "qm1", "qm2", "pi", "pi1", "pi2", "li", "li1", "pc", "pr", "pm", "po",
        "cls"}
CHAR_OPEN = {"add", "wj", "nd", "bd", "it", "em", "sc", "qt", "bk", "pn", "ord", "tl", "sig", "w"}
SKIP_OPEN = {"f", "fe", "x", "ref", "note"}
CANTILLATION = re.compile("[\u0591-\u05AF\u05C0\u05C4\u05C5]")
# SBL critical signs, plus the white brackets sometimes left around the longer ending.
SIGLA = re.compile("[\u2E00-\u2E0D\u27E6\u27E7]")
VERSE_START = re.compile(r"\s*(\d+)(?:\s*[-–—]\s*(\d+))?(.*)", re.S)


def local(tag: str) -> str:
    return tag.rsplit("}", 1)[-1]


def strip_marks(text: str) -> str:
    nfd = unicodedata.normalize("NFD", text)
    return "".join(ch for ch in nfd if not unicodedata.combining(ch))


def clean_english(text: str) -> str:
    text = text.replace("\u00a0", " ").replace("~", " ")
    text = text.replace("\u200b", "")
    # eBible WEB/KJV USFM hangs Strong's numbers on \w words: word|strong="G1234"
    text = re.sub(r'\|[A-Za-z0-9-]+="[^"]*"', "", text)
    text = re.sub(r"[ \t]+", " ", text)
    text = re.sub(r" *\n *", "\n", text)
    text = re.sub(r"\n{2,}", "\n", text)
    text = re.sub(r"\s+([,.;:?!])", r"\1", text)
    text = re.sub(r"\(\s+", "(", text)
    text = re.sub(r"\s+\)", ")", text)
    return text.strip()


def parse_usfm(text: str) -> dict[tuple[int, int], str]:
    text = text.lstrip("\ufeff").replace("\r\n", "\n").replace("\r", "\n")
    marks = list(MARKER.finditer(text))
    verses: dict[tuple[int, int], str] = {}
    book: str | None = None
    chapter = 0
    verse: int | None = None
    verse_end: int | None = None
    buf: list[str] = []
    skip: str | None = None

    def flush() -> None:
        nonlocal verse, verse_end, buf
        if book and chapter and verse:
            cleaned = clean_english("".join(buf))
            if cleaned:
                book_id = USFM_TO_ID.get(book)
                if book_id:
                    last = verse_end or verse
                    for n in range(verse, last + 1):
                        prev = verses.get((chapter, n))
                        verses[(chapter, n)] = (prev + " " + cleaned) if prev else cleaned
        verse = None
        verse_end = None
        buf = []

    for i, mark in enumerate(marks):
        name = mark.group(2).lower()
        star = mark.group(3)
        end = marks[i + 1].start() if i + 1 < len(marks) else len(text)
        content = text[mark.end():end]
        if skip:
            if star and name == skip:
                skip = None
            continue
        if not star and name in SKIP_OPEN:
            skip = name
            continue
        if name == "id" and not star:
            flush()
            parts = content.split()
            book = parts[0].upper() if parts else None
            chapter = 0
            continue
        if name == "c" and not star:
            flush()
            tok = content.split()
            chapter = int(tok[0]) if tok and tok[0].isdigit() else 0
            continue
        if name == "v" and not star:
            flush()
            m = VERSE_START.match(content)
            if not m:
                continue
            verse = int(m.group(1))
            verse_end = int(m.group(2)) if m.group(2) else None
            buf = [m.group(3) or ""]
            continue
        if name in HEADING:
            continue
        if verse is None:
            continue
        if name in PARA:
            buf.append("\n" if name.startswith("q") else " ")
            if content.strip():
                buf.append(content)
            continue
        # Character styles and unknown markers: keep the words.
        if content:
            buf.append(content)
    flush()
    return verses


def load_english(folder: Path) -> dict[int, dict[tuple[int, int], str]]:
    books: dict[int, dict[tuple[int, int], str]] = {}
    for path in sorted(folder.glob("*.usfm")):
        text = path.read_text(encoding="utf-8")
        id_match = re.search(r"\\id\s+([A-Z0-9]+)", text)
        if not id_match:
            continue
        code = id_match.group(1).upper()
        book_id = USFM_TO_ID.get(code)
        if not book_id:
            continue
        books[book_id] = parse_usfm(text)
    return books


def clean_greek_reading(text: str) -> str:
    text = SIGLA.sub("", text)
    text = unicodedata.normalize("NFC", text)
    text = re.sub(r"[ \t]+", " ", text)
    return text.strip()


def load_sblgnt() -> tuple[dict[tuple[int, int, int], str], dict[tuple[int, int, int], str]]:
    text_dir = SRC / "SBLGNT" / "data" / "sblgnt" / "text"
    app_dir = SRC / "SBLGNT" / "data" / "sblgntapp" / "text"
    greek: dict[tuple[int, int, int], str] = {}
    ref_re = re.compile(r"^(\S+)\s+(\d+):(\d+)\t(.*)$")
    for path in text_dir.glob("*.txt"):
        for line in path.read_text(encoding="utf-8").splitlines():
            m = ref_re.match(line)
            if not m:
                continue
            book_id = SBL_TO_ID.get(m.group(1))
            if not book_id:
                continue
            greek[(book_id, int(m.group(2)), int(m.group(3)))] = clean_greek_reading(m.group(4))

    apparatus: dict[tuple[int, int, int], str] = {}
    head_re = re.compile(r"^(\S+)\s+(\d+):(\d+)(?:\s*[–—-]\s*(\d+))?\s*$")
    for path in app_dir.glob("*.txt"):
        current: tuple[int, int, int, int] | None = None
        buf: list[str] = []

        def flush() -> None:
            nonlocal current, buf
            if current and buf:
                book_id, ch, start, end = current
                body = "\n".join(buf).strip()
                for verse in range(start, end + 1):
                    prev = apparatus.get((book_id, ch, verse))
                    apparatus[(book_id, ch, verse)] = (prev + "\n" + body) if prev else body
            current = None
            buf = []

        for line in path.read_text(encoding="utf-8").splitlines():
            m = head_re.match(line.strip())
            if m and m.group(1) in SBL_TO_ID:
                flush()
                book_id = SBL_TO_ID[m.group(1)]
                start = int(m.group(3))
                end = int(m.group(4)) if m.group(4) else start
                current = (book_id, int(m.group(2)), start, end)
                buf = []
            elif current is not None and line.strip():
                buf.append(line.strip())
        flush()
    return greek, apparatus


def clean_hebrew_word(text: str) -> str:
    text = text.replace("/", "").replace("\u200d", "").replace("\u200c", "")
    text = CANTILLATION.sub("", text)
    return text


def load_hebrew() -> dict[tuple[int, int, int], tuple[str, str | None]]:
    wlc = SRC / "morphhb" / "wlc"
    raw: dict[tuple[str, int, int], tuple[str, str | None]] = {}
    for path in sorted(wlc.glob("*.xml")):
        if path.name == "VerseMap.xml":
            continue
        root = ET.parse(path).getroot()
        cur: tuple[str, int, int] | None = None
        pieces: list[str] = []
        ketivs: list[str] = []
        join_next = False

        def flush() -> None:
            nonlocal cur, pieces, ketivs, join_next
            if cur and pieces:
                text = " ".join(pieces)
                text = re.sub(r" +", " ", text).strip()
                note = None
                if ketivs:
                    note = "Ketiv: " + "; ".join(ketivs) + ". The reading above is the qere."
                raw[cur] = (text, note)
            cur = None
            pieces = []
            ketivs = []
            join_next = False

        for el in root.iter():
            tag = local(el.tag)
            if tag == "verse" and el.attrib.get("osisID") and "eID" not in el.attrib:
                flush()
                osis = el.attrib["osisID"].split()[0]
                parsed = parse_osis(osis)
                if parsed:
                    cur = parsed
                continue
            if cur is None:
                continue
            if tag == "seg" and el.attrib.get("type") == "x-maqqef":
                if pieces:
                    pieces[-1] = pieces[-1] + "־"
                join_next = True
                continue
            if tag != "w":
                continue
            word = clean_hebrew_word(el.text or "")
            if not word:
                continue
            if el.attrib.get("type") == "x-ketiv":
                ketivs.append(word)
                continue
            if join_next and pieces:
                pieces[-1] = pieces[-1] + word
                join_next = False
            else:
                pieces.append(word)
        flush()

    verse_map = load_verse_map()
    english: dict[tuple[int, int, int], tuple[str, str | None]] = {}
    consumed: set[tuple[str, int, int]] = set()
    for wlc_ref, targets in verse_map.items():
        payload = raw.get(wlc_ref)
        if not payload:
            continue
        consumed.add(wlc_ref)
        book_name = wlc_ref[0]
        for eng in targets:
            key = (book_name, eng[0], eng[1])
            # eng here is chapter, verse with the same OSIS book
            book_id = OSIS_TO_ID.get(book_name)
            if not book_id:
                continue
            dest = (book_id, eng[0], eng[1])
            prev = english.get(dest)
            if prev:
                english[dest] = ((prev[0] + " " + payload[0]).strip(), prev[1] or payload[1])
            else:
                english[dest] = payload
    for ref, payload in raw.items():
        if ref in consumed:
            continue
        book_id = OSIS_TO_ID.get(ref[0])
        if not book_id:
            print("skip unknown Hebrew book", ref[0])
            continue
        english[(book_id, ref[1], ref[2])] = payload
    return english


def parse_osis(value: str) -> tuple[str, int, int] | None:
    value = value.split("!")[0].strip()
    parts = value.split(".")
    if len(parts) < 3:
        return None
    try:
        verse = int(parts[-1])
        chapter = int(parts[-2])
    except ValueError:
        return None
    book = ".".join(parts[:-2])
    return book, chapter, verse


def load_verse_map() -> dict[tuple[str, int, int], list[tuple[int, int]]]:
    path = SRC / "morphhb" / "wlc" / "VerseMap.xml"
    mapping: dict[tuple[str, int, int], list[tuple[int, int]]] = {}
    root = ET.parse(path).getroot()
    for el in root.iter():
        if local(el.tag) != "verse":
            continue
        wlc = parse_osis(el.attrib.get("wlc", ""))
        kjv = parse_osis(el.attrib.get("kjv", ""))
        if not wlc or not kjv:
            continue
        # VerseMap only records differences. Keep the WLC book; the KJV side
        # is the English chapter and verse.
        mapping.setdefault(wlc, []).append((kjv[1], kjv[2]))
    return mapping


def map_lxx_psalm(lxx_ch: int, lxx_vs: int) -> list[tuple[int, int]]:
    """Map Swete/LXX psalm numbers onto the English psalm numbers."""
    if 1 <= lxx_ch <= 8:
        return [(lxx_ch, lxx_vs)]
    if lxx_ch == 9:
        if lxx_vs <= 21:
            return [(9, lxx_vs)]
        return [(10, lxx_vs - 21)]
    if 10 <= lxx_ch <= 112:
        return [(lxx_ch + 1, lxx_vs)]
    if lxx_ch == 113:
        if lxx_vs <= 8:
            return [(114, lxx_vs)]
        return [(115, lxx_vs - 8)]
    if lxx_ch == 114:
        return [(116, lxx_vs)]
    if lxx_ch == 115:
        return [(116, lxx_vs + 9)]
    if 116 <= lxx_ch <= 145:
        return [(lxx_ch + 1, lxx_vs)]
    if lxx_ch == 146:
        return [(147, lxx_vs)]
    if lxx_ch == 147:
        return [(147, lxx_vs + 11)]
    if 148 <= lxx_ch <= 150:
        return [(lxx_ch, lxx_vs)]
    return []


def join_greek_words(words: list[str]) -> str:
    parts: list[str] = []
    for word in words:
        token = unicodedata.normalize("NFC", word.strip())
        if not token:
            continue
        if parts and all(not ch.isalnum() for ch in token):
            parts[-1] += token
        else:
            parts.append(token)
    return " ".join(parts)


def load_lxx() -> dict[tuple[int, int, int], str]:
    verse_rows = []
    for line in (SRC / "swete-verses.csv").read_text(encoding="utf-8").splitlines():
        idx, ref = line.split("\t")
        verse_rows.append((int(idx), ref))
    words: dict[int, str] = {}
    for line in (SRC / "swete-words.csv").read_text(encoding="utf-8").splitlines():
        idx, word = line.split("\t", 1)
        words[int(idx)] = word
    out: dict[tuple[int, int, int], str] = {}
    for i, (start, ref) in enumerate(verse_rows):
        end = verse_rows[i + 1][0] if i + 1 < len(verse_rows) else (max(words) + 1)
        book_code, cv = ref.split(".", 1)
        book_id = LXX_TO_ID.get(book_code)
        if not book_id:
            continue
        chapter_s, verse_s = cv.split(":")
        chapter, verse = int(chapter_s), int(verse_s)
        tokens = [words[n] for n in range(start, end) if n in words]
        text = join_greek_words(tokens)
        if not text:
            continue
        targets = [(chapter, verse)]
        if book_id == 19:
            targets = map_lxx_psalm(chapter, verse)
        for ch, vs in targets:
            if vs < 1 or ch < 1:
                continue
            key = (book_id, ch, vs)
            prev = out.get(key)
            out[key] = (prev + " " + text) if prev else text
    return out


def create_db(path: Path) -> sqlite3.Connection:
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists():
        path.unlink()
    conn = sqlite3.connect(path)
    conn.executescript(
        """
        PRAGMA user_version = 1;
        PRAGMA journal_mode = OFF;
        PRAGMA synchronous = OFF;
        CREATE TABLE books (
          id INTEGER PRIMARY KEY,
          osis TEXT NOT NULL,
          name TEXT NOT NULL,
          abbrev TEXT NOT NULL,
          testament TEXT NOT NULL,
          chapters INTEGER NOT NULL
        );
        CREATE TABLE translations (
          id TEXT PRIMARY KEY,
          name TEXT NOT NULL,
          abbr TEXT NOT NULL,
          sort_order INTEGER NOT NULL
        );
        CREATE TABLE verses (
          id INTEGER PRIMARY KEY,
          translation TEXT NOT NULL,
          book INTEGER NOT NULL,
          chapter INTEGER NOT NULL,
          verse INTEGER NOT NULL,
          text TEXT NOT NULL,
          UNIQUE (translation, book, chapter, verse)
        );
        -- Contentless index: folded words only, joined back by rowid.
        -- The display text is stored once, in verses.
        CREATE VIRTUAL TABLE verses_fts USING fts5(
          search_text,
          content='',
          tokenize="unicode61"
        );
        CREATE TABLE originals (
          id INTEGER PRIMARY KEY,
          lang TEXT NOT NULL,
          book INTEGER NOT NULL,
          chapter INTEGER NOT NULL,
          verse INTEGER NOT NULL,
          text TEXT NOT NULL,
          apparatus TEXT,
          UNIQUE (lang, book, chapter, verse)
        );
        CREATE VIRTUAL TABLE originals_fts USING fts5(
          search_text,
          content='',
          tokenize="unicode61"
        );
        """
    )
    return conn


def main() -> None:
    print("Parsing BSB...")
    bsb = load_english(SRC / "bsb")
    print("Parsing WEB...")
    web = load_english(SRC / "web")
    print("Parsing KJV...")
    kjv = load_english(SRC / "kjv")
    print("Parsing SBLGNT...")
    greek, apparatus = load_sblgnt()
    print("Parsing Hebrew...")
    hebrew = load_hebrew()
    print("Parsing Septuagint...")
    lxx = load_lxx()

    conn = create_db(OUT)
    conn.executemany(
        "INSERT INTO books (id, osis, name, abbrev, testament, chapters) VALUES (?,?,?,?,?,?)",
        [(b[0], b[1], b[2], b[3], b[4], b[5]) for b in BOOKS],
    )
    conn.executemany(
        "INSERT INTO translations (id, name, abbr, sort_order) VALUES (?,?,?,?)",
        [
            ("bsb", "Berean Standard Bible", "BSB", 1),
            ("web", "World English Bible", "WEB", 2),
            ("kjv", "King James Version", "KJV", 3),
        ],
    )
    verse_rows = []
    verse_fts = []
    for translation, books in (("bsb", bsb), ("web", web), ("kjv", kjv)):
        for book_id, verses in books.items():
            for (chapter, verse), text in verses.items():
                verse_rows.append((translation, book_id, chapter, verse, text))
    conn.executemany(
        "INSERT INTO verses (translation, book, chapter, verse, text) VALUES (?,?,?,?,?)",
        verse_rows,
    )
    for row in conn.execute("SELECT id, text FROM verses"):
        verse_fts.append((row[0], strip_marks(row[1]).lower()))
    conn.executemany("INSERT INTO verses_fts (rowid, search_text) VALUES (?, ?)", verse_fts)
    original_rows = []
    for key, text in greek.items():
        app = apparatus.get(key)
        original_rows.append(("grc", key[0], key[1], key[2], text, app))
    for key, (text, note) in hebrew.items():
        original_rows.append(("heb", key[0], key[1], key[2], text, note))
    for key, text in lxx.items():
        original_rows.append(("lxx", key[0], key[1], key[2], text, None))
    conn.executemany(
        "INSERT INTO originals (lang, book, chapter, verse, text, apparatus) VALUES (?,?,?,?,?,?)",
        original_rows,
    )
    original_fts = [
        (row[0], strip_marks(row[1]).lower())
        for row in conn.execute("SELECT id, text FROM originals")
    ]
    conn.executemany("INSERT INTO originals_fts (rowid, search_text) VALUES (?, ?)", original_fts)
    print("Building full-text indexes...")
    conn.commit()

    def verse(translation: str, book: int, chapter: int, verse_n: int) -> str | None:
        row = conn.execute(
            "SELECT text FROM verses WHERE translation=? AND book=? AND chapter=? AND verse=?",
            (translation, book, chapter, verse_n),
        ).fetchone()
        return row[0] if row else None

    def original(lang: str, book: int, chapter: int, verse_n: int) -> tuple[str, str | None] | None:
        row = conn.execute(
            "SELECT text, apparatus FROM originals WHERE lang=? AND book=? AND chapter=? AND verse=?",
            (lang, book, chapter, verse_n),
        ).fetchone()
        return (row[0], row[1]) if row else None

    luke = verse("bsb", 42, 1, 37)
    print("BSB Luke 1:37:", luke)
    print("WEB Luke 1:37:", verse("web", 42, 1, 37))
    print("KJV Luke 1:37:", verse("kjv", 42, 1, 37))
    g = original("grc", 42, 1, 37)
    print("SBLGNT Luke 1:37:", g[0] if g else None)
    print("Apparatus:", (g[1] if g else None))
    h = original("heb", 1, 1, 1)
    print("Hebrew Gen 1:1:", h[0] if h else None)
    lx = original("lxx", 1, 18, 14)
    print("LXX Gen 18:14:", lx[0] if lx else None)
    ps = original("lxx", 19, 23, 1)
    print("LXX Psalm 23:1:", ps[0] if ps else None)

    assert luke == "For no word from God will ever fail.", luke
    assert "impossible" in (verse("kjv", 42, 1, 37) or "").lower()
    assert verse("web", 42, 1, 37)
    assert g is not None and g[0] == "ὅτι οὐκ ἀδυνατήσει παρὰ τοῦ θεοῦ πᾶν ῥῆμα."
    assert g[1] and "τῷ θεῷ" in g[1] and "τοῦ θεοῦ" in g[1]
    assert h and "בראשית" in strip_marks(h[0]) and "אלהים" in strip_marks(h[0])
    assert "/" not in (h[0] or "")
    assert lx and "αδυνατει" in strip_marks(lx[0]).lower() and "ρημα" in strip_marks(lx[0]).lower()
    assert ps and "ποιμαιν" in strip_marks(ps[0]).lower()

    bsb_n = conn.execute("SELECT COUNT(*) FROM verses WHERE translation='bsb'").fetchone()[0]
    web_n = conn.execute("SELECT COUNT(*) FROM verses WHERE translation='web'").fetchone()[0]
    kjv_n = conn.execute("SELECT COUNT(*) FROM verses WHERE translation='kjv'").fetchone()[0]
    grc_n = conn.execute("SELECT COUNT(*) FROM originals WHERE lang='grc'").fetchone()[0]
    heb_n = conn.execute("SELECT COUNT(*) FROM originals WHERE lang='heb'").fetchone()[0]
    lxx_n = conn.execute("SELECT COUNT(*) FROM originals WHERE lang='lxx'").fetchone()[0]
    books_n = conn.execute("SELECT COUNT(DISTINCT book) FROM verses WHERE translation='bsb'").fetchone()[0]
    print(f"counts bsb={bsb_n} web={web_n} kjv={kjv_n} greek={grc_n} hebrew={heb_n} lxx={lxx_n} books={books_n}")
    assert books_n == 66
    assert 30000 < bsb_n < 32000
    assert web_n > 30000 and kjv_n > 30000
    assert grc_n > 7500
    assert heb_n > 20000
    assert lxx_n > 20000

    assert "strong=" not in (verse("web", 42, 1, 37) or "")
    assert "strong=" not in (verse("kjv", 42, 1, 37) or "")
    assert verse("kjv", 42, 1, 37) == "For with God nothing shall be impossible."
    dirty = conn.execute(
        "SELECT translation, book, chapter, verse FROM verses WHERE text LIKE '%|strong=%' OR text LIKE '%\\\\%' LIMIT 5"
    ).fetchall()
    assert not dirty, dirty
    print("John 8:11 greek", original("grc", 43, 8, 11))
    print("BSB Psalm 23:1", verse("bsb", 19, 23, 1))
    hit = conn.execute(
        """
        SELECT v.book, v.chapter, v.verse FROM verses_fts
        JOIN verses v ON v.id = verses_fts.rowid
        WHERE verses_fts MATCH ? AND v.translation = 'kjv' AND v.book = 42
        LIMIT 8
        """,
        ('"impossible"',),
    ).fetchall()
    assert any(row[2] == 37 for row in hit), hit
    heb_hit = conn.execute(
        """
        SELECT o.book, o.chapter, o.verse FROM originals_fts
        JOIN originals o ON o.id = originals_fts.rowid
        WHERE originals_fts MATCH ? AND o.lang = 'heb'
        LIMIT 3
        """,
        ('"בראשית"',),
    ).fetchall()
    assert heb_hit and heb_hit[0][:3] == (1, 1, 1), heb_hit
    gr_hit = conn.execute(
        """
        SELECT o.chapter, o.verse FROM originals_fts
        JOIN originals o ON o.id = originals_fts.rowid
        WHERE originals_fts MATCH ? AND o.lang = 'grc' AND o.book = 42
        LIMIT 5
        """,
        ('"αδυνατησει"',),
    ).fetchall()
    assert (1, 37) in [(r[0], r[1]) for r in gr_hit], gr_hit

    conn.execute("VACUUM")
    conn.close()
    print("Wrote", OUT, "size", OUT.stat().st_size)


if __name__ == "__main__":
    main()
