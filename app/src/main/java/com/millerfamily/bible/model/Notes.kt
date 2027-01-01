package com.millerfamily.bible.model

enum class ImportMode { MERGE, REPLACE }

enum class NoteField {
    ACCEPTED_GREEK,
    ENGLISH,
    VARIANTS,
    SYNOPTIC,
    NARRATIVE,
    FREEFORM,
    CROSS_REFS,
}

data class ParsedNote(
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val endVerse: Int? = null,
    val acceptedGreek: String = "",
    val englishTranslation: String = "",
    val notableVariants: String = "",
    val synoptic: String = "",
    val narrative: String = "",
    val freeform: String = "",
    val crossRefs: List<String> = emptyList(),
) {
    fun referenceLabel(): String = Books.byId(bookId).cite(chapter, verse, endVerse)

    fun sections(): List<Pair<String, String>> = buildList {
        if (acceptedGreek.isNotBlank()) add("Original-language text" to acceptedGreek)
        if (englishTranslation.isNotBlank()) add("English translation" to englishTranslation)
        if (notableVariants.isNotBlank()) add("Notable textual variants" to notableVariants)
        if (synoptic.isNotBlank()) add("Parallels" to synoptic)
        if (narrative.isNotBlank()) add("Original narrative / historical sense" to narrative)
        if (freeform.isNotBlank()) add("Notes" to freeform)
        if (crossRefs.isNotEmpty()) add("Cross-references" to crossRefs.joinToString("\n"))
    }
}

data class NoteRecord(
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val acceptedGreek: String = "",
    val englishTranslation: String = "",
    val notableVariants: String = "",
    val synoptic: String = "",
    val narrative: String = "",
    val freeform: String = "",
    val crossRefs: List<String> = emptyList(),
    val updatedAt: Long = 0L,
) {
    fun referenceLabel(): String = Books.byId(bookId).cite(chapter, verse)

    fun hasContent(): Boolean =
        acceptedGreek.isNotBlank() || englishTranslation.isNotBlank() ||
            notableVariants.isNotBlank() || synoptic.isNotBlank() ||
            narrative.isNotBlank() || freeform.isNotBlank() || crossRefs.isNotEmpty()
}

data class ParseResult(
    val notes: List<ParsedNote>,
    val warnings: List<String>,
)

object NoteMerger {
    fun apply(existing: NoteRecord?, incoming: ParsedNote, mode: ImportMode, now: Long): NoteRecord {
        val base = NoteRecord(
            bookId = incoming.bookId,
            chapter = incoming.chapter,
            verse = incoming.verse,
            acceptedGreek = incoming.acceptedGreek.trim(),
            englishTranslation = incoming.englishTranslation.trim(),
            notableVariants = incoming.notableVariants.trim(),
            synoptic = incoming.synoptic.trim(),
            narrative = incoming.narrative.trim(),
            freeform = incoming.freeform.trim(),
            crossRefs = incoming.crossRefs.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            updatedAt = now,
        )
        if (mode == ImportMode.REPLACE || existing == null) return base
        return existing.copy(
            acceptedGreek = base.acceptedGreek.ifBlank { existing.acceptedGreek },
            englishTranslation = base.englishTranslation.ifBlank { existing.englishTranslation },
            notableVariants = base.notableVariants.ifBlank { existing.notableVariants },
            synoptic = base.synoptic.ifBlank { existing.synoptic },
            narrative = base.narrative.ifBlank { existing.narrative },
            freeform = base.freeform.ifBlank { existing.freeform },
            crossRefs = (existing.crossRefs + base.crossRefs).map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            updatedAt = now,
        )
    }
}

private const val SEPARATOR_CHARS = "─━┄┅┈┉═╌╍\u2500\u2501—–-_=*•·"
private val TRAILING_REFERENCE_PUNCT = charArrayOf(':', '-', '–', '—', '.', ')', ']', '"', '\'')

object NotePasteParser {
    private val chrome = setOf(
        "copy", "share", "regenerate", "try again", "edit", "sources", "more",
        "good response", "bad response", "was this helpful", "was this response helpful",
        "thumbs up", "thumbs down", "listen", "read aloud", "rewrite", "continue",
        "regenerate response",
    )

    private data class Phrase(
        val text: String,
        val field: NoteField,
        val colonOrLine: Boolean,
        val lineStart: Boolean = false,
    )

    private val phrases = listOf(
        Phrase("accepted original-language text", NoteField.ACCEPTED_GREEK, false, lineStart = true),
        Phrase("accepted original language text", NoteField.ACCEPTED_GREEK, false, lineStart = true),
        Phrase("original narrative / historical sense", NoteField.NARRATIVE, false, lineStart = true),
        Phrase("comparison with matthew and mark", NoteField.SYNOPTIC, false),
        Phrase("comparison with matthew, mark", NoteField.SYNOPTIC, false),
        Phrase("original-language text", NoteField.ACCEPTED_GREEK, false, lineStart = true),
        Phrase("original language text", NoteField.ACCEPTED_GREEK, false, lineStart = true),
        Phrase("first-century narrative sense", NoteField.NARRATIVE, false),
        Phrase("first century narrative sense", NoteField.NARRATIVE, false),
        Phrase("original narrative sense", NoteField.NARRATIVE, false, lineStart = true),
        Phrase("notable textual variants", NoteField.VARIANTS, false, lineStart = true),
        Phrase("accepted hebrew text", NoteField.ACCEPTED_GREEK, false, lineStart = true),
        Phrase("parallel passages", NoteField.SYNOPTIC, false, lineStart = true),
        Phrase("synoptic parallels", NoteField.SYNOPTIC, false),
        Phrase("synoptic parallel", NoteField.SYNOPTIC, false),
        Phrase("notable variants", NoteField.VARIANTS, false),
        Phrase("notable variant", NoteField.VARIANTS, false),
        Phrase("accepted greek text", NoteField.ACCEPTED_GREEK, false),
        Phrase("historical sense", NoteField.NARRATIVE, false, lineStart = true),
        Phrase("english translation", NoteField.ENGLISH, false),
        Phrase("free-form notes", NoteField.FREEFORM, false),
        Phrase("freeform notes", NoteField.FREEFORM, false),
        Phrase("hebrew text", NoteField.ACCEPTED_GREEK, false, lineStart = true),
        Phrase("cross-references", NoteField.CROSS_REFS, false),
        Phrase("cross-reference", NoteField.CROSS_REFS, false),
        Phrase("cross references", NoteField.CROSS_REFS, false),
        Phrase("cross reference", NoteField.CROSS_REFS, false),
        Phrase("greek text", NoteField.ACCEPTED_GREEK, false),
        Phrase("parallels", NoteField.SYNOPTIC, false, lineStart = true),
        Phrase("greek", NoteField.ACCEPTED_GREEK, true),
        Phrase("english", NoteField.ENGLISH, true),
        Phrase("hebrew", NoteField.ACCEPTED_GREEK, true, lineStart = true),
        Phrase("notes", NoteField.FREEFORM, true),
    ).sortedByDescending { it.text.length }

    fun parse(raw: String): ParseResult {
        val warnings = mutableListOf<String>()
        val (withoutChrome, removed) = stripChrome(normalize(raw))
        if (removed > 0) warnings += "Ignored $removed line(s) of chat buttons such as Copy or Regenerate."
        val text = withoutChrome.trim()
        if (text.isEmpty()) {
            return ParseResult(
                emptyList(),
                warnings + "Nothing was read. The clipboard may be empty, or Android did not allow this app to read it.",
            )
        }
        val hits = Books.findAll(text)
        val headers = hits.filter { isVerseHeader(text, it) }
        if (headers.isEmpty()) {
            warnings += "No verse heading was found. Start each verse with a reference such as Luke 1:37, then the section names."
            return ParseResult(emptyList(), warnings)
        }
        if (headers.first().start > 40) {
            warnings += "Text before the first verse heading was left out."
        }
        val notes = headers.mapIndexed { index, hit ->
            val chunkEnd = if (index + 1 < headers.size) headers[index + 1].start else text.length
            val chunk = text.substring(hit.end, chunkEnd)
            parseChunk(hit, chunk)
        }
        return ParseResult(notes, warnings)
    }

    private fun parseChunk(hit: RefHit, chunk: String): ParsedNote {
        val verse = hit.verse ?: 1
        val (body, explores) = extractExplores(chunk)
        val sections = splitSections(body)
        val cross = linkedSetOf<String>()
        explores.forEach { cross += it.label() }
        val crossBody = sections[NoteField.CROSS_REFS].orEmpty()
        if (crossBody.isNotBlank()) {
            Books.findAll(crossBody).forEach { found ->
                val v = found.verse ?: return@forEach
                cross += ScriptureRef(found.bookId, found.chapter, v, found.endVerse, found.lxx).label()
            }
        }
        val freeform = buildString {
            val lead = sections[null].orEmpty().trim()
            if (lead.isNotEmpty()) append(lead)
            val notes = sections[NoteField.FREEFORM].orEmpty().trim()
            if (notes.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append(notes)
            }
        }.trim()
        return ParsedNote(
            bookId = hit.bookId,
            chapter = hit.chapter,
            verse = verse,
            endVerse = hit.endVerse,
            acceptedGreek = flattenField(sections[NoteField.ACCEPTED_GREEK].orEmpty()),
            englishTranslation = flattenField(sections[NoteField.ENGLISH].orEmpty()),
            notableVariants = flattenField(sections[NoteField.VARIANTS].orEmpty()),
            synoptic = flattenField(sections[NoteField.SYNOPTIC].orEmpty()),
            narrative = flattenField(sections[NoteField.NARRATIVE].orEmpty()),
            freeform = flattenField(freeform),
            crossRefs = cross.toList(),
        )
    }

    private fun splitSections(body: String): Map<NoteField?, String> {
        data class Found(val start: Int, val contentStart: Int, val field: NoteField)
        val found = mutableListOf<Found>()
        var i = 0
        while (i < body.length) {
            val header = matchHeaderAt(body, i)
            if (header != null) {
                found += Found(i, skipSeparator(body, header.end), header.field)
                i = header.end
            } else {
                i++
            }
        }
        if (found.isEmpty()) return mapOf(null to body.trim())
        val out = mutableMapOf<NoteField?, String>()
        val lead = body.substring(0, found.first().start).trim()
        if (lead.isNotEmpty()) out[null] = lead
        found.forEachIndexed { index, header ->
            val end = if (index + 1 < found.size) found[index + 1].start else body.length
            val piece = body.substring(header.contentStart, end).trim()
            val prev = out[header.field]
            out[header.field] = if (prev.isNullOrBlank()) piece else "$prev\n\n$piece"
        }
        return out
    }

    private data class HeaderMatch(val end: Int, val field: NoteField)

    private fun matchHeaderAt(text: String, index: Int): HeaderMatch? {
        for (phrase in phrases) {
            if (index + phrase.text.length > text.length) continue
            if (!text.regionMatches(index, phrase.text, 0, phrase.text.length, ignoreCase = true)) continue
            val end = index + phrase.text.length
            val next = text.getOrNull(end)
            if (next != null && next in 'a'..'z') continue
            val atStart = atLineStart(text, index)
            // Chat copy often glues the label to the previous sentence, then breaks the line:
            // Aaron.Notable textual variants\n
            val gluedToEndOfLine = !atStart && headingEndsTheLine(text, end)
            if (phrase.lineStart && !atStart && !gluedToEndOfLine) continue
            if (!gluedToEndOfLine && index > 0 && text[index - 1].isLetter()) continue
            if (phrase.colonOrLine) {
                // Short labels such as "notes" or "english" only count on their own line or with a colon.
                if (gluedToEndOfLine) continue
                val colon = next == ':'
                val wholeLine = atStart && (next == null || next == '\n' || next == ':')
                if (!colon && !wholeLine) continue
            }
            return HeaderMatch(end, phrase.field)
        }
        return null
    }

    private fun headingEndsTheLine(text: String, end: Int): Boolean {
        var i = end
        while (i < text.length && (text[i] == ' ' || text[i] == '\t' || text[i] == ':')) i++
        return i >= text.length || text[i] == '\n'
    }

    private fun flattenField(value: String): String {
        return value
            .replace(Regex("[ \\t]*\\n+[ \\t]*"), " ")
            .trim()
    }

    private fun atLineStart(text: String, index: Int): Boolean {
        var i = index - 1
        while (i >= 0 && (text[i] == ' ' || text[i] == '\t')) i--
        return i < 0 || text[i] == '\n'
    }

    private fun skipSeparator(text: String, end: Int): Int {
        var i = end
        while (i < text.length && (text[i] == ' ' || text[i] == '\t')) i++
        if (i < text.length && text[i] == ':') i++
        while (i < text.length && text[i].isWhitespace()) i++
        return i
    }

    private fun isVerseHeader(text: String, hit: RefHit): Boolean {
        if (hit.verse == null) return false
        // A reference starts a verse when a section label follows it, even if the
        // chat app glued it to the previous sentence: "speech.Genesis 1:12".
        if (followedBySection(text, hit.end)) return true
        val lineStart = text.lastIndexOf('\n', (hit.start - 1).coerceAtLeast(0)).let { if (hit.start == 0) 0 else it + 1 }
        val prefix = text.substring(lineStart, hit.start)
        if (prefix.any { it.isLetter() }) return false
        val lineEnd = text.indexOf('\n', hit.end).let { if (it < 0) text.length else it }
        val rest = text.substring(hit.end, lineEnd).trim().trim(*TRAILING_REFERENCE_PUNCT)
        if (rest.isNotEmpty()) return false
        val marker = prefix.trim()
        if (marker == "-" || marker == "*" || marker == "•" || marker == "–") return false
        return true
    }

    private fun skipNoise(text: String, index: Int): Int {
        var i = index
        while (i < text.length) {
            if (text[i].isWhitespace() || text[i] in " \t#*") {
                i++
                continue
            }
            val lineEnd = text.indexOf('\n', i).let { if (it < 0) text.length else it }
            if (isSeparatorLine(text.substring(i, lineEnd))) {
                i = (lineEnd + 1).coerceAtMost(text.length)
                continue
            }
            return i
        }
        return i
    }

    private fun followedBySection(text: String, index: Int): Boolean {
        return matchHeaderAt(text, skipNoise(text, index)) != null
    }

    private fun extractExplores(text: String): Pair<String, List<ScriptureRef>> {
        val refs = mutableListOf<ScriptureRef>()
        val out = StringBuilder()
        var i = 0
        val lower = text.lowercase()
        while (i < text.length) {
            val at = lower.indexOf("explore", i)
            if (at < 0) {
                out.append(text.substring(i))
                break
            }
            val boundary = at == 0 || !text[at - 1].isLetter()
            val tailStart = at + "explore".length
            val tail = text.substring(tailStart)
            val hit = if (boundary) Books.findAll(tail).firstOrNull() else null
            if (hit != null && hit.verse != null && hit.start <= 3) {
                refs += ScriptureRef(hit.bookId, hit.chapter, hit.verse, hit.endVerse, hit.lxx)
                out.append(text.substring(i, at))
                i = tailStart + hit.end
                continue
            }
            out.append(text.substring(i, at + 1))
            i = at + 1
        }
        return out.toString() to refs
    }

    private fun normalize(raw: String): String {
        var text = raw
            .replace("\uFEFF", "")
            .replace('\u200B', ' ')
            .replace("\u200C", "")
            .replace("\u200D", "")
            .replace("\u2060", "")
            .replace("\u00AD", "")
            .replace('\u00A0', ' ')
            .replace('\u202F', ' ')
            .replace('\u2007', ' ')
            .replace('\u2009', ' ')
            .replace('\u200A', ' ')
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace('“', '"')
            .replace('”', '"')
            .replace('‘', '\'')
            .replace('’', '\'')
        text = text.replace("**", "").replace("__", "")
        text = text.replace(Regex("(?i)<\\s*br\\s*/?>"), "\n")
        text = text.replace(Regex("(?i)</\\s*p\\s*>"), "\n")
        text = text.replace(Regex("<[^>\\n]+>"), "")
        text = text.replace(Regex("(?m)^[ \\t]*#{1,6}[ \\t]*"), "")
        text = text.lineSequence().filterNot { isSeparatorLine(it) }.joinToString("\n")
        return text
    }

    private fun isSeparatorLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.length < 2) return false
        return trimmed.all { it in SEPARATOR_CHARS }
    }

    private fun stripChrome(text: String): Pair<String, Int> {
        var removed = 0
        val kept = text.split('\n').filter { line ->
            val drop = isChromeLine(line)
            if (drop) removed++
            !drop
        }
        return kept.joinToString("\n") to removed
    }

    private fun isChromeLine(line: String): Boolean {
        val token = line.trim().trimEnd('.', '!', '?', ':').lowercase()
        if (token in chrome) return true
        if (token.startsWith("let me know")) return true
        if (token.startsWith("want me to") || token.startsWith("shall i") || token.startsWith("i can continue")) return true
        if (Regex("(?i)^here are\\b.*\\d+\\s*[:.\\u2013\\u2014-]\\s*\\d+").containsMatchIn(line.trim()) && line.trim().length < 140) {
            return true
        }
        return false
    }
}

object NoteCodec {
    fun parseBackup(text: String): ParseResult {
        val trimmed = text.trim().removePrefix("\uFEFF")
        if (trimmed.startsWith("{")) {
            return try {
                parseJson(trimmed)
            } catch (error: Exception) {
                ParseResult(emptyList(), listOf("This looked like JSON but could not be read (${error.message})."))
            }
        }
        return NotePasteParser.parse(text)
    }

    fun toMarkdown(notes: List<NoteRecord>): String {
        val body = notes.sortedWith(compareBy({ it.bookId }, { it.chapter }, { it.verse })).joinToString("\n\n") { note ->
            buildString {
                append("## ").append(note.referenceLabel()).append('\n')
                fun section(title: String, value: String) {
                    if (value.isBlank()) return
                    append("\n### ").append(title).append('\n')
                    append(value.trim()).append('\n')
                }
                section("Accepted original-language text", note.acceptedGreek)
                section("English translation", note.englishTranslation)
                section("Notable textual variants", note.notableVariants)
                section("Parallels", note.synoptic)
                section("Original narrative / historical sense", note.narrative)
                section("Notes", note.freeform)
                if (note.crossRefs.isNotEmpty()) {
                    append("\n### Cross-references\n")
                    note.crossRefs.forEach { append("- ").append(it).append('\n') }
                }
            }.trimEnd()
        }
        return "# Miller Family Bible notes\nformat: 1\n\n$body\n"
    }

    fun toJson(notes: List<NoteRecord>): String {
        val items = notes.sortedWith(compareBy({ it.bookId }, { it.chapter }, { it.verse })).joinToString(",\n") { note ->
            val book = Books.byId(note.bookId)
            """    {
      "book": ${json(book.name)},
      "bookId": ${note.bookId},
      "chapter": ${note.chapter},
      "verse": ${note.verse},
      "reference": ${json(note.referenceLabel())},
      "original": ${json(note.acceptedGreek)},
      "english": ${json(note.englishTranslation)},
      "variants": ${json(note.notableVariants)},
      "parallels": ${json(note.synoptic)},
      "historicalSense": ${json(note.narrative)},
      "freeform": ${json(note.freeform)},
      "crossReferences": [${note.crossRefs.joinToString(", ") { json(it) }}]
    }"""
        }
        return "{\n  \"format\": \"miller-family-bible-notes\",\n  \"version\": 1,\n  \"notes\": [\n$items\n  ]\n}\n"
    }

    private fun parseJson(text: String): ParseResult {
        val notesArray = extractArray(text, "notes")
        val notes = notesArray.map { obj ->
            val placed = place(obj)
            ParsedNote(
                bookId = placed.first,
                chapter = placed.second,
                verse = placed.third,
                acceptedGreek = textField(obj, "original", "acceptedGreek", "originalText"),
                englishTranslation = textField(obj, "english", "englishTranslation"),
                notableVariants = textField(obj, "variants", "notableVariants"),
                synoptic = textField(obj, "parallels", "synoptic"),
                narrative = textField(obj, "historicalSense", "narrative"),
                freeform = textField(obj, "freeform", "notes"),
                crossRefs = stringArray(obj, "crossReferences"),
            )
        }
        return ParseResult(notes, emptyList())
    }

    private fun place(obj: String): Triple<Int, Int, Int> {
        val bookId = intField(obj, "bookId")
        val chapter = intField(obj, "chapter")
        val verse = intField(obj, "verse")
        if (bookId in 1..66 && chapter > 0 && verse > 0) return Triple(bookId, chapter, verse)
        val bookName = stringField(obj, "book")
        if (bookName.isNotBlank() && chapter > 0 && verse > 0) {
            val book = Books.all.firstOrNull { it.name.equals(bookName, ignoreCase = true) }
                ?: error("Unknown book")
            return Triple(book.id, chapter, verse)
        }
        val reference = stringField(obj, "reference")
        val hit = Books.findAll(reference).firstOrNull { it.verse != null }
            ?: error("Missing reference")
        return Triple(hit.bookId, hit.chapter, hit.verse ?: 1)
    }

    private fun textField(obj: String, primary: String, vararg legacy: String): String {
        if (hasField(obj, primary)) return stringField(obj, primary)
        legacy.forEach { key -> if (hasField(obj, key)) return stringField(obj, key) }
        return ""
    }

    private fun hasField(obj: String, field: String): Boolean = obj.contains("\"$field\"")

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

    private fun json(value: String): String {
        val escaped = buildString(value.length + 8) {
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
        return escaped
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
        return readJsonString(obj, i).first
    }

    private fun stringArray(obj: String, field: String): List<String> {
        val key = "\"$field\""
        val at = obj.indexOf(key)
        if (at < 0) return emptyList()
        val bracket = obj.indexOf('[', at)
        if (bracket < 0) return emptyList()
        val values = mutableListOf<String>()
        var i = bracket + 1
        while (i < obj.length) {
            while (i < obj.length && (obj[i].isWhitespace() || obj[i] == ',')) i++
            if (i >= obj.length || obj[i] == ']') break
            if (obj[i] != '"') break
            val (value, next) = readJsonString(obj, i)
            values += value
            i = next
        }
        return values
    }

    private fun readJsonString(text: String, openQuote: Int): Pair<String, Int> {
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
