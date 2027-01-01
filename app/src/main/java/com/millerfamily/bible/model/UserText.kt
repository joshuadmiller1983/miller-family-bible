package com.millerfamily.bible.model

data class ParsedUserVerse(
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val text: String,
)

data class UserTextParse(
    val verses: List<ParsedUserVerse>,
    val warnings: List<String>,
    val suggestedName: String?,
)

object UserTextParser {
    fun parse(raw: String): UserTextParse {
        val text = raw.trim().removePrefix("\uFEFF")
        if (text.isEmpty()) return UserTextParse(emptyList(), listOf("Nothing to import."), null)
        if (text.startsWith("{")) return parseJson(text)
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').lines()
        val header = lines.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        if (looksLikeCsv(header)) return parseCsv(lines)
        return parseLines(lines)
    }

    private fun parseLines(lines: List<String>): UserTextParse {
        val verses = mutableListOf<ParsedUserVerse>()
        val warnings = mutableListOf<String>()
        var current: ParsedUserVerse? = null
        lines.forEachIndexed { index, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") && !lineHasReference(line)) {
                if (line.startsWith("#") && !lineHasReference(line)) return@forEachIndexed
                return@forEachIndexed
            }
            val parsed = parseReferenceLine(line.removePrefix("#").removePrefix("#").trim())
            if (parsed != null) {
                current?.let { verses += it }
                current = parsed
            } else if (current != null) {
                current = current!!.copy(text = (current!!.text + "\n" + line).trim())
            } else {
                warnings += "Line ${index + 1} is not a verse: ${line.take(80)}"
            }
        }
        current?.let { verses += it }
        if (verses.isEmpty()) warnings += "No verses were recognized. Start a line with a reference such as Gen 18:14."
        return UserTextParse(mergeDuplicates(verses), warnings, null)
    }

    private fun lineHasReference(line: String): Boolean {
        val body = line.trimStart('#').trim()
        val hit = Books.findAll(body).firstOrNull() ?: return false
        return hit.verse != null && hit.start <= 2
    }

    private fun parseReferenceLine(line: String): ParsedUserVerse? {
        val hit = Books.findAll(line).firstOrNull() ?: return null
        val verse = hit.verse ?: return null
        if (hit.start > 2) return null
        var end = hit.end
        val link = Books.scanLinks(line).firstOrNull()
        if (link != null && link.start == hit.start) end = maxOf(end, link.end)
        val body = line.substring(end).trim().trimStart(':', '|', '-', '–', '—', '>').trim()
        return ParsedUserVerse(hit.bookId, hit.chapter, verse, body)
    }

    private fun looksLikeCsv(header: String): Boolean {
        val lower = header.lowercase()
        if (!lower.contains(",")) return false
        return (lower.contains("text") && (lower.contains("reference") || lower.contains("ref") || lower.contains("verse"))) ||
            (lower.contains("book") && lower.contains("chapter") && lower.contains("verse"))
    }

    private fun parseCsv(lines: List<String>): UserTextParse {
        val rows = lines.map { it.trim() }.filter { it.isNotEmpty() }
        if (rows.isEmpty()) return UserTextParse(emptyList(), listOf("The CSV file was empty."), null)
        val header = splitCsv(rows.first()).map { it.trim().lowercase() }
        val refCol = header.indexOfFirst { it == "reference" || it == "ref" || it == "verse_ref" }
        val textCol = header.indexOfFirst { it == "text" || it == "verse_text" || it == "content" }
        val bookCol = header.indexOfFirst { it == "book" || it == "book_name" }
        val chapterCol = header.indexOfFirst { it == "chapter" }
        val verseCol = header.indexOfFirst { it == "verse" && it != "verse_text" && it != "verse_ref" }
        val verses = mutableListOf<ParsedUserVerse>()
        val warnings = mutableListOf<String>()
        rows.drop(1).forEachIndexed { index, row ->
            val cells = splitCsv(row)
            val parsed = when {
                refCol >= 0 && textCol >= 0 && cells.size > maxOf(refCol, textCol) -> {
                    val hit = Books.findAll(cells[refCol].trim()).firstOrNull()
                    val verse = hit?.verse
                    if (hit == null || verse == null) null
                    else ParsedUserVerse(hit.bookId, hit.chapter, verse, cells[textCol].trim())
                }
                bookCol >= 0 && chapterCol >= 0 && verseCol >= 0 && textCol >= 0 &&
                    cells.size > maxOf(bookCol, chapterCol, verseCol, textCol) -> {
                    val book = Books.findAll("${cells[bookCol].trim()} 1:1").firstOrNull()?.bookId
                        ?: cells[bookCol].trim().toIntOrNull()
                    val chapter = cells[chapterCol].trim().toIntOrNull()
                    val verse = cells[verseCol].trim().toIntOrNull()
                    if (book == null || chapter == null || verse == null) null
                    else ParsedUserVerse(book, chapter, verse, cells[textCol].trim())
                }
                else -> null
            }
            if (parsed == null || parsed.text.isBlank()) warnings += "CSV row ${index + 2} was skipped."
            else verses += parsed
        }
        if (verses.isEmpty()) warnings += "No verses were recognized in the CSV."
        return UserTextParse(mergeDuplicates(verses), warnings, null)
    }

    private fun parseJson(text: String): UserTextParse {
        val name = stringField(text, "name")?.takeIf { it.isNotBlank() }
        val array = extractArray(text, "verses")
        if (array.isEmpty() && name == null && !text.contains("\"verses\"")) {
            return UserTextParse(emptyList(), listOf("This looked like JSON but had no verses."), null)
        }
        val verses = mutableListOf<ParsedUserVerse>()
        val warnings = mutableListOf<String>()
        array.forEachIndexed { index, obj ->
            val body = stringField(obj, "text").orEmpty().ifBlank { stringField(obj, "content").orEmpty() }
            val reference = stringField(obj, "reference").orEmpty().ifBlank { stringField(obj, "ref").orEmpty() }
            val parsed = if (reference.isNotBlank()) {
                val hit = Books.findAll(reference).firstOrNull()
                val verse = hit?.verse
                if (hit == null || verse == null || body.isBlank()) null
                else ParsedUserVerse(hit.bookId, hit.chapter, verse, body.trim())
            } else {
                val bookName = stringField(obj, "book").orEmpty()
                val book = Books.findAll("$bookName 1:1").firstOrNull()?.bookId ?: bookName.toIntOrNull()
                val chapter = stringField(obj, "chapter")?.toIntOrNull()
                val verse = stringField(obj, "verse")?.toIntOrNull()
                if (book == null || chapter == null || verse == null || body.isBlank()) null
                else ParsedUserVerse(book, chapter, verse, body.trim())
            }
            if (parsed == null) warnings += "JSON verse ${index + 1} was skipped."
            else verses += parsed
        }
        if (verses.isEmpty()) warnings += "No verses were recognized in the JSON."
        return UserTextParse(mergeDuplicates(verses), warnings, name)
    }

    private fun mergeDuplicates(verses: List<ParsedUserVerse>): List<ParsedUserVerse> {
        val map = linkedMapOf<Triple<Int, Int, Int>, String>()
        verses.forEach { verse ->
            val key = Triple(verse.bookId, verse.chapter, verse.verse)
            val prev = map[key]
            map[key] = if (prev.isNullOrBlank()) verse.text else verse.text
        }
        return map.filterValues { it.isNotBlank() }.map { (key, text) ->
            ParsedUserVerse(key.first, key.second, key.third, text)
        }
    }

    private fun splitCsv(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var quotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (quotes) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i += 2
                        continue
                    }
                    quotes = false
                } else {
                    cur.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> quotes = true
                    ',' -> {
                        out += cur.toString()
                        cur.clear()
                    }
                    else -> cur.append(ch)
                }
            }
            i++
        }
        out += cur.toString()
        return out
    }

    private fun stringField(obj: String, field: String): String? {
        val key = "\"$field\""
        val at = obj.indexOf(key)
        if (at < 0) return null
        var i = at + key.length
        while (i < obj.length && obj[i].isWhitespace()) i++
        if (i >= obj.length || obj[i] != ':') return null
        i++
        while (i < obj.length && obj[i].isWhitespace()) i++
        if (i >= obj.length || obj[i] != '"') return null
        return readString(obj, i).first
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
            if (ch == '"') return out.toString() to (i + 1)
            out.append(ch)
            i++
        }
        error("Unclosed JSON string")
    }
}
