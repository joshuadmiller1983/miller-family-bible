package com.millerfamily.bible.model

import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** What the ordinary family screen shows. Import tools stay available only in Developer mode. */
object FamilyExperience {
    const val UNLOCK_TAPS = 7

    fun showsImportTools(developerMode: Boolean): Boolean =
        !com.millerfamily.bible.BuildConfig.USER_EDITION && developerMode

    val importControls: Set<String> = setOf(
        "Paste notes from clipboard",
        "Paste text here",
        "Import a file",
        "Restore from a file",
        "Help and the study prompt",
        "Import a text version",
        "Merge",
        "Replace",
        "Add notes",
        "Share a backup",
        "Save a backup file",
        "Share JSON",
    )
}

data class ResolvedVerse(val text: String, val fallback: Boolean)

object MillerText {
    const val ID = "mft"
    const val FALLBACK = "bsb"

    /** Joshua's English note wins. A blank note uses the bundled public-domain text and is marked fallback. */
    fun resolve(noteEnglish: String?, fallback: String?): ResolvedVerse? {
        val own = noteEnglish?.trim().orEmpty()
        if (own.isNotEmpty()) return ResolvedVerse(own, fallback = false)
        val other = fallback?.trim().orEmpty()
        if (other.isNotEmpty()) return ResolvedVerse(other, fallback = true)
        return null
    }
}

/** Verse text for screens that are not the chapter reader. Miller uses the note English, then the public-domain fallback. */
object VerseDisplay {
    fun text(translation: String, noteEnglish: String?, bundled: String?): String? {
        if (translation == MillerText.ID) return MillerText.resolve(noteEnglish, bundled)?.text
        return bundled?.takeIf { it.isNotBlank() }
    }

    fun sermonChoices(primary: String): List<String> =
        listOf(MillerText.ID, "bsb", "web", "kjv").filter { it != primary }
}

/** A Stop control stays on screen for as long as any read-aloud is running. */
object PlaybackStop {
    fun visible(reading: Boolean, originalSpeaking: Boolean): Boolean = reading || originalSpeaking
}

data class ExportVerse(
    val book: String,
    val chapter: Int,
    val verse: Int,
    val original: String,
    val english: String,
    val variants: String,
    val parallels: String,
    val historicalSense: String,
    val author: String,
    val updatedAt: Long,
    val delete: Boolean = false,
)

data class ExportBook(val book: String, val bookId: Int, val verses: List<ExportVerse>)

object ExportPack {
    const val FORMAT = "miller-family-bible-export"

    fun fromNotes(notes: List<NoteRecord>, author: String): List<ExportBook> {
        val name = author.ifBlank { "Joshua Miller" }
        return notes.filter { it.hasContent() }
            .groupBy { it.bookId }
            .toSortedMap()
            .map { (bookId, rows) ->
                val book = Books.byId(bookId)
                ExportBook(
                    book.name,
                    bookId,
                    rows.sortedWith(compareBy({ it.chapter }, { it.verse })).map { note ->
                        ExportVerse(
                            book = book.name,
                            chapter = note.chapter,
                            verse = note.verse,
                            original = note.acceptedGreek,
                            english = note.englishTranslation,
                            variants = note.notableVariants,
                            parallels = note.synoptic,
                            historicalSense = note.narrative,
                            author = name,
                            updatedAt = note.updatedAt,
                        )
                    },
                )
            }
    }

    fun jsonBook(book: ExportBook): String = buildString {
        append("{\n")
        append("  \"format\": \"$FORMAT\",\n")
        append("  \"version\": 1,\n")
        append("  \"book\": ${json(book.book)},\n")
        append("  \"bookId\": ${book.bookId},\n")
        append("  \"verses\": [\n")
        book.verses.forEachIndexed { index, verse ->
            append("    {\n")
            append("      \"book\": ${json(verse.book)},\n")
            append("      \"chapter\": ${verse.chapter},\n")
            append("      \"verse\": ${verse.verse},\n")
            append("      \"original\": ${json(verse.original)},\n")
            append("      \"english\": ${json(verse.english)},\n")
            append("      \"variants\": ${json(verse.variants)},\n")
            append("      \"parallels\": ${json(verse.parallels)},\n")
            append("      \"historicalSense\": ${json(verse.historicalSense)},\n")
            append("      \"author\": ${json(verse.author)},\n")
            append("      \"updatedAt\": ${verse.updatedAt}\n")
            append("    }")
            if (index < book.verses.lastIndex) append(",")
            append("\n")
        }
        append("  ]\n}\n")
    }

    fun parseBook(text: String): ExportBook {
        val book = stringField(text, "book")
        val bookId = longField(text, "bookId").toInt()
        val verses = extractArray(text, "verses").map { obj ->
            ExportVerse(
                book = stringField(obj, "book"),
                chapter = longField(obj, "chapter").toInt(),
                verse = longField(obj, "verse").toInt(),
                original = stringField(obj, "original"),
                english = stringField(obj, "english"),
                variants = stringField(obj, "variants"),
                parallels = stringField(obj, "parallels"),
                historicalSense = stringField(obj, "historicalSense"),
                author = stringField(obj, "author"),
                updatedAt = longField(obj, "updatedAt"),
                delete = boolField(obj, "delete"),
            )
        }
        return ExportBook(book, bookId, verses)
    }

    fun parseCleanup(text: String): List<FreeformClear> {
        return extractArray(text, "verses").map { obj ->
            val named = stringField(obj, "book")
            val bookId = longField(obj, "bookId").toInt().takeIf { it in 1..66 }
                ?: Books.all.firstOrNull { it.name.equals(named, ignoreCase = true) }?.id
                ?: error("Unknown book")
            FreeformClear(
                bookId = bookId,
                chapter = longField(obj, "chapter").toInt(),
                verse = longField(obj, "verse").toInt(),
                freeform = stringField(obj, "freeform"),
            )
        }
    }

    fun markdownBook(book: ExportBook): String = buildString {
        append("# ").append(book.book).append("\n\n")
        append("Miller Family Translation and study notes.\n\n")
        book.verses.forEach { verse ->
            append("## ").append(verse.book).append(" ").append(verse.chapter).append(":").append(verse.verse).append("\n\n")
            if (verse.original.isNotBlank()) append("**Original:** ").append(verse.original.trim()).append("\n\n")
            if (verse.english.isNotBlank()) append("**English:** ").append(verse.english.trim()).append("\n\n")
            if (verse.variants.isNotBlank()) append("**Variants:** ").append(verse.variants.trim()).append("\n\n")
            if (verse.parallels.isNotBlank()) append("**Parallels:** ").append(verse.parallels.trim()).append("\n\n")
            if (verse.historicalSense.isNotBlank()) append("**Historical sense:** ").append(verse.historicalSense.trim()).append("\n\n")
            append("_").append(verse.author).append(" · ").append(verse.updatedAt).append("_\n\n")
        }
    }

    fun usfmBook(book: ExportBook): String = buildString {
        val code = USFM[book.bookId] ?: "XX"
        append("\\id ").append(code).append(" Miller Family Translation\n")
        append("\\h ").append(book.book).append("\n")
        append("\\mt ").append(book.book).append("\n")
        var chapter = 0
        book.verses.filter { it.english.isNotBlank() }.forEach { verse ->
            if (verse.chapter != chapter) {
                chapter = verse.chapter
                append("\\c ").append(chapter).append("\n")
            }
            append("\\v ").append(verse.verse).append(" ").append(verse.english.trim()).append("\n")
        }
    }

    fun osis(books: List<ExportBook>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<osis xmlns=\"http://www.bibletechnologies.net/2003/OSIS/namespace\">\n")
        append("  <osisText osisIDWork=\"MFT\" xml:lang=\"en\">\n")
        append("    <header><work osisWork=\"MFT\"><title>Miller Family Translation</title></work></header>\n")
        books.forEach { book ->
            val osisId = Books.byId(book.bookId).osis
            append("    <div type=\"book\" osisID=\"").append(xml(osisId)).append("\">\n")
            book.verses.filter { it.english.isNotBlank() }.groupBy { it.chapter }.toSortedMap().forEach { (chapter, verses) ->
                append("      <chapter osisID=\"").append(xml("$osisId.$chapter")).append("\">\n")
                verses.forEach { verse ->
                    append("        <verse osisID=\"")
                    append(xml("$osisId.$chapter.${verse.verse}"))
                    append("\">")
                    append(xml(verse.english.trim()))
                    append("</verse>\n")
                }
                append("      </chapter>\n")
            }
            append("    </div>\n")
        }
        append("  </osisText>\n</osis>\n")
    }

    fun readme(): String = """
        # Miller Family Bible export

        This folder is a snapshot of Joshua Miller's study notes and the Miller Family Translation.
        The translation is the text he wrote in the English translation field of each note.
        Verses he has not translated yet are not filled in from another Bible.

        ## JSON

        One file per book in `json/`. The schema version is 1.

        - `format`: `miller-family-bible-export`
        - `version`: 1
        - `book`: English book name
        - `bookId`: 1–66 in Protestant order
        - `verses`: array of verse objects

        Each verse object has these fields, in this order:

        - `book` (string)
        - `chapter` (number)
        - `verse` (number)
        - `original` (string) — Hebrew or Greek from the note
        - `english` (string) — Miller Family Translation
        - `variants` (string) — notable textual variants
        - `parallels` (string)
        - `historicalSense` (string)
        - `author` (string)
        - `updatedAt` (number) — Unix time in milliseconds

        Empty strings mean that section was not written.

        ## Markdown

        `markdown/` has the same notes, one file per book, for reading and for pasting into a chat.

        ## USFM and OSIS

        `usfm/` and `osis/MillerFamilyTranslation.xml` contain only verses that have a Miller Family Translation.
        They do not include the Berean Standard Bible or any other bundled text.

        ## License

        See `LICENSE`. Joshua's notes and the Miller Family Translation are CC0 1.0.
        Bundled Bibles and study helps that are not in this export keep their own licenses. See `CREDITS.md`.
    """.trimIndent() + "\n"

    fun license(): String = """
        Creative Commons CC0 1.0 Universal

        Joshua Miller dedicates his study notes and the Miller Family Translation to the public domain under the Creative Commons CC0 1.0 Universal Public Domain Dedication.

        To the extent possible under law, Joshua Miller has waived all copyright and related or neighboring rights to his study notes and the Miller Family Translation. You can copy, modify, and share that work, even for commercial purposes, without asking permission.

        https://creativecommons.org/publicdomain/zero/1.0/

        This dedication covers only Joshua Miller's own notes and the English wording he wrote. It does not change the licenses of the Berean Standard Bible, World English Bible, King James Version, SBL Greek New Testament, Westminster Leningrad Codex, Septuagint transcription, OpenBible.info cross-references, MorphGNT, Open Scriptures Hebrew Bible morphology, Strong's dictionaries, or the Cardo font. Those remain under the terms in CREDITS.md.
    """.trimIndent() + "\n"

    fun credits(): String = """
        # Credits

        Miller Family Bible is an offline app. It does not use the network.

        ## Joshua's notes

        The Miller Family Translation and Joshua Miller's study notes are dedicated to the public domain under CC0 1.0. See LICENSE.

        Anyone may use the assembled original-language text in this app to make a fresh translation in their own native language. The underlying Greek, Hebrew, and Septuagint sources keep the licenses listed below. Verified contributions will be added to the app.

        ## Bundled texts and data

        Berean Standard Bible. Public domain, dedicated on April 30, 2023. This copy is USFM release v5.24. https://berean.bible/terms.htm

        World English Bible. Public domain. “World English Bible” is a trademark of eBible.org. This is the 2020 classic edition. https://worldenglish.bible/

        King James Version. Public domain outside the United Kingdom. This is the 1769 text. Letters patent still govern printing the KJV inside the UK.

        SBL Greek New Testament. Edited by Michael W. Holmes. Copyright 2010 Society of Biblical Literature and Logos Bible Software. CC BY 4.0. Faithlife/SBLGNT, commit 1c804c4. https://sblgnt.com

        Westminster Leningrad Codex. Public domain text, Groves Center. Words from the Open Scriptures Hebrew Bible, commit db6c5c9. https://github.com/openscriptures/morphhb

        Open Scriptures Hebrew Bible morphology. CC BY 4.0. https://github.com/openscriptures/morphhb

        MorphGNT: SBLGNT Edition, version 6.12, James K. Tauber, 2017, DOI 10.5281/zenodo.376200. Parsing and lemmatization are CC BY-SA 3.0. https://github.com/morphgnt/sblgnt

        Septuagint (Swete). The print edition is public domain. The digital transcription by Eliran Wong, LXX-Swete-1930 commit 1d3efc3c63, is GPL-3.0.

        OpenBible.info cross-references. CC BY. File dated 2026-11-30. https://www.openbible.info/labs/cross-references/

        Strong's dictionaries. Public domain, 1890. XML from Open Scriptures. https://github.com/openscriptures/strongs

        Cardo, by David J. Perry. SIL Open Font License 1.1.

        The words Holy Bible on the icon are drawn from UnifrakturMaguntia by j. ‘mach’ wust, SIL Open Font License. The font file is not bundled.
    """.trimIndent() + "\n"

    fun files(books: List<ExportBook>): Map<String, String> {
        val out = linkedMapOf(
            "README.md" to readme(),
            "LICENSE" to license(),
            "CREDITS.md" to credits(),
            "osis/MillerFamilyTranslation.xml" to osis(books),
        )
        books.forEach { book ->
            val slug = "%02d-%s".format(book.bookId, book.book.replace(" ", ""))
            out["json/$slug.json"] = jsonBook(book)
            out["markdown/$slug.md"] = markdownBook(book)
            if (book.verses.any { it.english.isNotBlank() }) {
                out["usfm/$slug.usfm"] = usfmBook(book)
            }
        }
        return out
    }

    fun zip(files: Map<String, String>): ByteArray {
        val buffer = java.io.ByteArrayOutputStream()
        ZipOutputStream(buffer).use { zip ->
            files.forEach { (path, text) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return buffer.toByteArray()
    }

    fun unzip(bytes: ByteArray): Map<String, String> {
        val out = linkedMapOf<String, String>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) out[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                entry = zip.nextEntry
            }
        }
        return out
    }

    private fun json(value: String): String = buildString {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
        append('"')
    }

    private fun xml(value: String): String = buildString {
        value.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> append(ch)
            }
        }
    }

    private fun stringField(obj: String, field: String): String {
        val key = "\"$field\""
        val at = obj.indexOf(key)
        if (at < 0) return ""
        var i = at + key.length
        while (i < obj.length && obj[i].isWhitespace()) i++
        if (i >= obj.length || obj[i] != ':') return ""
        i++
        while (i < obj.length && obj[i].isWhitespace()) i++
        if (i >= obj.length || obj[i] != '"') return ""
        return readString(obj, i).first
    }

    private fun boolField(obj: String, field: String): Boolean {
        val key = "\"$field\""
        val at = obj.indexOf(key)
        if (at < 0) return false
        var i = at + key.length
        while (i < obj.length && (obj[i].isWhitespace() || obj[i] == ':')) i++
        return obj.startsWith("true", i)
    }

    private fun longField(obj: String, field: String): Long {
        val key = "\"$field\""
        val at = obj.indexOf(key)
        if (at < 0) return 0L
        var i = at + key.length
        while (i < obj.length && (obj[i].isWhitespace() || obj[i] == ':')) i++
        val start = i
        while (i < obj.length && (obj[i].isDigit() || obj[i] == '-')) i++
        return obj.substring(start, i).toLongOrNull() ?: 0L
    }

    private fun extractArray(json: String, field: String): List<String> {
        val startKey = json.indexOf("\"$field\"")
        if (startKey < 0) return emptyList()
        val bracket = json.indexOf('[', startKey)
        if (bracket < 0) return emptyList()
        val objects = mutableListOf<String>()
        var i = bracket + 1
        while (i < json.length) {
            while (i < json.length && json[i].isWhitespace()) i++
            if (i >= json.length || json[i] == ']') break
            if (json[i] == ',') {
                i++
                continue
            }
            if (json[i] != '{') break
            val end = matchingBrace(json, i)
            objects += json.substring(i, end + 1)
            i = end + 1
        }
        return objects
    }

    private fun matchingBrace(text: String, open: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in open until text.length) {
            val ch = text[i]
            if (inString) {
                if (escaped) escaped = false
                else if (ch == '\\') escaped = true
                else if (ch == '"') inString = false
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        error("Unclosed JSON object")
    }

    private fun readString(text: String, openQuote: Int): Pair<String, Int> {
        val out = StringBuilder()
        var i = openQuote + 1
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\') {
                val next = text.getOrNull(i + 1) ?: break
                out.append(when (next) { 'n' -> '\n'; 'r' -> '\r'; 't' -> '\t'; else -> next })
                i += 2
                continue
            }
            if (ch == '"') return out.toString() to (i + 1)
            out.append(ch)
            i++
        }
        error("Unclosed JSON string")
    }

    private val USFM = mapOf(
        1 to "GEN", 2 to "EXO", 3 to "LEV", 4 to "NUM", 5 to "DEU", 6 to "JOS", 7 to "JDG", 8 to "RUT",
        9 to "1SA", 10 to "2SA", 11 to "1KI", 12 to "2KI", 13 to "1CH", 14 to "2CH", 15 to "EZR", 16 to "NEH",
        17 to "EST", 18 to "JOB", 19 to "PSA", 20 to "PRO", 21 to "ECC", 22 to "SNG", 23 to "ISA", 24 to "JER",
        25 to "LAM", 26 to "EZK", 27 to "DAN", 28 to "HOS", 29 to "JOL", 30 to "AMO", 31 to "OBA", 32 to "JON",
        33 to "MIC", 34 to "NAM", 35 to "HAB", 36 to "ZEP", 37 to "HAG", 38 to "ZEC", 39 to "MAL", 40 to "MAT",
        41 to "MRK", 42 to "LUK", 43 to "JHN", 44 to "ACT", 45 to "ROM", 46 to "1CO", 47 to "2CO", 48 to "GAL",
        49 to "EPH", 50 to "PHP", 51 to "COL", 52 to "1TH", 53 to "2TH", 54 to "1TI", 55 to "2TI", 56 to "TIT",
        57 to "PHM", 58 to "HEB", 59 to "JAS", 60 to "1PE", 61 to "2PE", 62 to "1JN", 63 to "2JN", 64 to "3JN",
        65 to "JUD", 66 to "REV",
    )
}
