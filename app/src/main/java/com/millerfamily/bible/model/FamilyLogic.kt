package com.millerfamily.bible.model

/** Sleep-timer math, study-file merge, and sermon passage order. No Android dependencies. */

object SleepTimer {
    const val FADE_MS = 30_000L

    fun endsAt(nowMs: Long, minutes: Int): Long = nowMs + minutes * 60_000L

    fun remaining(nowMs: Long, endsAtMs: Long): Long =
        if (endsAtMs <= 0L) Long.MAX_VALUE else (endsAtMs - nowMs).coerceAtLeast(0L)

    /** 1 until the last [fadeMs], then a straight fade to 0. */
    fun volume(remainingMs: Long, fadeMs: Long = FADE_MS): Float {
        if (remainingMs == Long.MAX_VALUE) return 1f
        if (remainingMs <= 0L) return 0f
        if (remainingMs >= fadeMs) return 1f
        return remainingMs.toFloat() / fadeMs.toFloat()
    }

    fun finished(nowMs: Long, endsAtMs: Long): Boolean = endsAtMs > 0L && nowMs >= endsAtMs
}

data class SharedNote(
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val acceptedGreek: String = "",
    val englishTranslation: String = "",
    val notableVariants: String = "",
    val synoptic: String = "",
    val narrative: String = "",
    val freeform: String = "",
    val updatedAt: Long = 0L,
)

data class SharedHighlight(
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val color: String,
    val updatedAt: Long = 0L,
)

data class StudyPackage(
    val studyId: String,
    val studyName: String,
    val passage: String = "",
    val authorId: String,
    val authorName: String,
    val exportedAt: Long = 0L,
    val notes: List<SharedNote> = emptyList(),
    val highlights: List<SharedHighlight> = emptyList(),
)

object StudyMerge {
    /**
     * Notes from the person using the phone are never replaced by an import.
     * For anyone else, the newer timestamp wins per verse. An equal timestamp keeps the copy already stored.
     */
    fun mergeNotes(
        existing: List<SharedNote>,
        incoming: List<SharedNote>,
        localAuthorId: String,
        incomingAuthorId: String,
    ): List<SharedNote> {
        if (incomingAuthorId == localAuthorId) return existing
        val map = existing.associateBy { key(it) }.toMutableMap()
        incoming.forEach { note ->
            val id = key(note)
            val prior = map[id]
            if (prior == null || note.updatedAt > prior.updatedAt) map[id] = note
        }
        return map.values.sortedWith(compareBy({ it.bookId }, { it.chapter }, { it.verse }))
    }

    private fun key(note: SharedNote) = Triple(note.bookId, note.chapter, note.verse)
}

data class SermonPassage(
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val endVerse: Int = verse,
    val heading: String = "",
)

data class Connection(
    val kind: String,
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val label: String,
    val anchorBook: Int = bookId,
    val anchorChapter: Int = chapter,
    val anchorVerse: Int = verse,
)

data class SermonSection(
    val heading: String,
    val reference: String,
    val readings: List<Pair<String, String>>,
    val notes: String,
    val connections: List<Connection>,
)

object SermonText {
    fun markdown(title: String, series: String, outline: String, sections: List<SermonSection>): String = buildString {
        append("# ").append(title.ifBlank { "Sermon" }).append('\n')
        if (series.isNotBlank()) append("*").append(series).append("*\n")
        append('\n')
        if (outline.isNotBlank()) {
            append("## Outline\n\n").append(outline.trim()).append("\n\n")
        }
        sections.forEach { section ->
            append("## ").append(section.heading.ifBlank { section.reference }).append('\n')
            if (section.heading.isNotBlank()) append(section.reference).append("\n\n") else append('\n')
            section.readings.forEach { (label, text) ->
                append("**").append(label).append(".** ").append(text.trim()).append("\n\n")
            }
            if (section.notes.isNotBlank()) append(section.notes.trim()).append("\n\n")
            if (section.connections.isNotEmpty()) {
                append("### Connections\n\n")
                section.connections.forEach { link ->
                    append("- ").append(link.kind).append(": ").append(link.label).append('\n')
                }
                append('\n')
            }
        }
    }
}

object SermonOrder {
    fun move(passages: List<SermonPassage>, index: Int, delta: Int): List<SermonPassage> {
        val target = index + delta
        if (index !in passages.indices || target !in passages.indices) return passages
        val copy = passages.toMutableList()
        val item = copy.removeAt(index)
        copy.add(target, item)
        return copy
    }
}

object Connections {
    /** A small starter set of well-known quotations. Not the full OpenBible list. */
    private val quotes: List<Connection> = listOf(
        link("quotes", 40, 1, 23, 23, 7, 14, "Isaiah 7:14"),
        link("quoted by", 23, 7, 14, 40, 1, 23, "Matthew 1:23"),
        link("quotes", 40, 2, 6, 33, 5, 2, "Micah 5:2"),
        link("quoted by", 33, 5, 2, 40, 2, 6, "Matthew 2:6"),
        link("quotes", 40, 2, 15, 28, 11, 1, "Hosea 11:1"),
        link("quoted by", 28, 11, 1, 40, 2, 15, "Matthew 2:15"),
        link("quotes", 40, 3, 3, 23, 40, 3, "Isaiah 40:3"),
        link("quoted by", 23, 40, 3, 40, 3, 3, "Matthew 3:3"),
        link("quotes", 40, 4, 4, 5, 8, 3, "Deuteronomy 8:3"),
        link("quoted by", 5, 8, 3, 40, 4, 4, "Matthew 4:4"),
        link("quotes", 42, 4, 18, 23, 61, 1, "Isaiah 61:1"),
        link("quoted by", 23, 61, 1, 42, 4, 18, "Luke 4:18"),
        link("quotes", 43, 19, 24, 19, 22, 18, "Psalm 22:18"),
        link("quoted by", 19, 22, 18, 43, 19, 24, "John 19:24"),
        link("quotes", 43, 19, 36, 2, 12, 46, "Exodus 12:46"),
        link("quoted by", 2, 12, 46, 43, 19, 36, "John 19:36"),
        link("quotes", 44, 2, 17, 29, 2, 28, "Joel 2:28"),
        link("quoted by", 29, 2, 28, 44, 2, 17, "Acts 2:17"),
        link("parallels", 1, 1, 1, 43, 1, 1, "John 1:1"),
        link("parallels", 43, 1, 1, 1, 1, 1, "Genesis 1:1"),
        link("parallels", 1, 1, 3, 47, 4, 6, "2 Corinthians 4:6"),
        link("parallels", 1, 1, 4, 43, 1, 5, "John 1:5"),
        link("quotes", 40, 27, 46, 19, 22, 1, "Psalm 22:1"),
        link("quoted by", 19, 22, 1, 40, 27, 46, "Matthew 27:46"),
    )

    fun forVerse(bookId: Int, chapter: Int, verse: Int, fromNotes: List<ScriptureRef> = emptyList()): List<Connection> {
        val bundled = quotes.filter { it.anchorBook == bookId && it.anchorChapter == chapter && it.anchorVerse == verse }
        val noted = fromNotes.map {
            Connection("parallels", it.bookId, it.chapter, it.verse, it.label())
        }
        return (bundled + noted).distinctBy { "${it.kind}:${it.bookId}:${it.chapter}:${it.verse}" }
    }

    private fun link(
        kind: String,
        anchorBook: Int,
        anchorChapter: Int,
        anchorVerse: Int,
        targetBook: Int,
        targetChapter: Int,
        targetVerse: Int,
        label: String,
    ) = Connection(kind, targetBook, targetChapter, targetVerse, label, anchorBook, anchorChapter, anchorVerse)
}

object StudyCodec {
    fun toJson(pkg: StudyPackage): String {
        val notes = pkg.notes.joinToString(",\n") { note ->
            """      {"book":${note.bookId},"chapter":${note.chapter},"verse":${note.verse},"acceptedGreek":${json(note.acceptedGreek)},"englishTranslation":${json(note.englishTranslation)},"notableVariants":${json(note.notableVariants)},"synoptic":${json(note.synoptic)},"narrative":${json(note.narrative)},"freeform":${json(note.freeform)},"updatedAt":${note.updatedAt}}"""
        }
        val highlights = pkg.highlights.joinToString(",\n") { mark ->
            """      {"book":${mark.bookId},"chapter":${mark.chapter},"verse":${mark.verse},"color":${json(mark.color)},"updatedAt":${mark.updatedAt}}"""
        }
        return """
            {
              "format": "miller-family-bible-study",
              "version": 1,
              "studyId": ${json(pkg.studyId)},
              "studyName": ${json(pkg.studyName)},
              "passage": ${json(pkg.passage)},
              "authorId": ${json(pkg.authorId)},
              "authorName": ${json(pkg.authorName)},
              "exportedAt": ${pkg.exportedAt},
              "notes": [
            $notes
              ],
              "highlights": [
            $highlights
              ]
            }
        """.trimIndent() + "\n"
    }

    fun parse(text: String): StudyPackage {
        fun str(field: String) = stringField(text, field)
        val notes = extractArray(text, "notes").map { obj ->
            SharedNote(
                bookId = intField(obj, "book"),
                chapter = intField(obj, "chapter"),
                verse = intField(obj, "verse"),
                acceptedGreek = stringField(obj, "acceptedGreek"),
                englishTranslation = stringField(obj, "englishTranslation"),
                notableVariants = stringField(obj, "notableVariants"),
                synoptic = stringField(obj, "synoptic"),
                narrative = stringField(obj, "narrative"),
                freeform = stringField(obj, "freeform"),
                updatedAt = longField(obj, "updatedAt"),
            )
        }
        val highlights = extractArray(text, "highlights").map { obj ->
            SharedHighlight(
                bookId = intField(obj, "book"),
                chapter = intField(obj, "chapter"),
                verse = intField(obj, "verse"),
                color = stringField(obj, "color"),
                updatedAt = longField(obj, "updatedAt"),
            )
        }
        return StudyPackage(
            studyId = str("studyId"),
            studyName = str("studyName"),
            passage = str("passage"),
            authorId = str("authorId"),
            authorName = str("authorName"),
            exportedAt = longField(text, "exportedAt"),
            notes = notes,
            highlights = highlights,
        )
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

    private fun stringField(obj: String, field: String): String {
        val key = "\"$field\""
        val at = obj.indexOf(key)
        if (at < 0) return ""
        var i = at + key.length
        while (i < obj.length && obj[i].isWhitespace()) i++
        if (i >= obj.length || obj[i] != ':') return ""
        i++
        while (i < obj.length && obj[i].isWhitespace()) i++
        if (i >= obj.length) return ""
        if (obj[i] != '"') return ""
        return readString(obj, i).first
    }

    private fun intField(obj: String, field: String): Int = longField(obj, field).toInt()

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
        val key = "\"$field\""
        val startKey = json.indexOf(key)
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
}
