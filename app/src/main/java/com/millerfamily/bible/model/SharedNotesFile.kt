package com.millerfamily.bible.model

/** Offline file for one person's notes. Receiving it never writes built-in notes or Your Notes. */
object SharedNotesFile {
    const val FORMAT = "miller-family-bible-shared-notes"

    data class Entry(val bookId: Int, val chapter: Int, val verse: Int, val body: String)

    data class Pack(val author: String, val notes: List<Entry>)

    fun toJson(author: String, notes: List<Entry>): String {
        val items = notes.joinToString(",\n") { note ->
            """    {"bookId":${note.bookId},"chapter":${note.chapter},"verse":${note.verse},"body":${quote(note.body)}}"""
        }
        return "{\n  \"format\": \"$FORMAT\",\n  \"version\": 1,\n  \"author\": ${quote(author)},\n  \"notes\": [\n$items\n  ]\n}\n"
    }

    fun parse(text: String): Pack? {
        val trimmed = text.trim().removePrefix("\uFEFF")
        if (!trimmed.contains("\"$FORMAT\"")) return null
        val author = stringField(trimmed, "author").ifBlank { "Someone" }
        val notes = mutableListOf<Entry>()
        val marker = "\"notes\""
        val start = trimmed.indexOf(marker)
        if (start < 0) return Pack(author, emptyList())
        var i = trimmed.indexOf('[', start)
        if (i < 0) return Pack(author, emptyList())
        i++
        while (i < trimmed.length) {
            val open = trimmed.indexOf('{', i)
            if (open < 0) break
            val close = trimmed.indexOf('}', open)
            if (close < 0) break
            val obj = trimmed.substring(open, close + 1)
            val bookId = intField(obj, "bookId")
            val chapter = intField(obj, "chapter")
            val verse = intField(obj, "verse")
            val body = stringField(obj, "body")
            if (bookId in 1..66 && chapter > 0 && verse > 0 && body.isNotBlank()) {
                notes += Entry(bookId, chapter, verse, body)
            }
            i = close + 1
            if (trimmed.indexOf(']', i).let { it >= 0 && (trimmed.indexOf('{', i) < 0 || it < trimmed.indexOf('{', i)) }) break
        }
        return Pack(author, notes)
    }

    private fun quote(value: String): String = buildString {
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
        if (i >= obj.length || obj[i] != '"') return ""
        val out = StringBuilder()
        i++
        while (i < obj.length) {
            val ch = obj[i]
            if (ch == '\\') {
                val next = obj.getOrNull(i + 1) ?: break
                out.append(
                    when (next) {
                        'n' -> '\n'
                        'r' -> '\r'
                        't' -> '\t'
                        else -> next
                    },
                )
                i += 2
                continue
            }
            if (ch == '"') return out.toString()
            out.append(ch)
            i++
        }
        return out.toString()
    }

    private fun intField(obj: String, field: String): Int {
        val key = "\"$field\""
        val at = obj.indexOf(key)
        if (at < 0) return 0
        var i = at + key.length
        while (i < obj.length && (obj[i].isWhitespace() || obj[i] == ':')) i++
        val start = i
        while (i < obj.length && obj[i].isDigit()) i++
        return obj.substring(start, i).toIntOrNull() ?: 0
    }
}
