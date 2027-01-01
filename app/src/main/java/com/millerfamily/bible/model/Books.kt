package com.millerfamily.bible.model

data class BookInfo(
    val id: Int,
    val osis: String,
    val name: String,
    val abbrev: String,
    val testament: String,
    val chapters: Int,
    val aliases: List<String>,
) {
    fun cite(chapter: Int, verse: Int, endVerse: Int? = null, lxx: Boolean = false): String {
        val end = endVerse?.takeIf { it != verse }
        val body = when {
            chapters == 1 && chapter == 1 && end != null -> "$name $verse-$end"
            chapters == 1 && chapter == 1 -> "$name $verse"
            end != null -> "$name $chapter:$verse-$end"
            else -> "$name $chapter:$verse"
        }
        val named = if (lxx) "$body LXX" else body
        return named
    }
}

object Books {
    val all: List<BookInfo> = listOf(
        book(1, "Gen", "Genesis", "Gen", "OT", 50, "gen, ge, gn"),
        book(2, "Exod", "Exodus", "Exod", "OT", 40, "exod, exo, ex"),
        book(3, "Lev", "Leviticus", "Lev", "OT", 27, "lev, le"),
        book(4, "Num", "Numbers", "Num", "OT", 36, "num, nu, nm"),
        book(5, "Deut", "Deuteronomy", "Deut", "OT", 34, "deut, dt, de"),
        book(6, "Josh", "Joshua", "Josh", "OT", 24, "josh"),
        book(7, "Judg", "Judges", "Judg", "OT", 21, "judg, jdg, jgs"),
        book(8, "Ruth", "Ruth", "Ruth", "OT", 4, "ru"),
        book(9, "1Sam", "1 Samuel", "1 Sam", "OT", 31, "1 samuel, 1 sam, 1samuel, 1sam, i samuel, i sam"),
        book(10, "2Sam", "2 Samuel", "2 Sam", "OT", 24, "2 samuel, 2 sam, 2samuel, 2sam, ii samuel, ii sam"),
        book(11, "1Kgs", "1 Kings", "1 Kgs", "OT", 22, "1 kings, 1 kgs, 1kings, 1kgs, i kings, i kgs"),
        book(12, "2Kgs", "2 Kings", "2 Kgs", "OT", 25, "2 kings, 2 kgs, 2kings, 2kgs, ii kings, ii kgs"),
        book(13, "1Chr", "1 Chronicles", "1 Chr", "OT", 29, "1 chronicles, 1 chron, 1 chr, 1chr, i chronicles, i chr"),
        book(14, "2Chr", "2 Chronicles", "2 Chr", "OT", 36, "2 chronicles, 2 chron, 2 chr, 2chr, ii chronicles, ii chr"),
        book(15, "Ezra", "Ezra", "Ezra", "OT", 10, "ezr"),
        book(16, "Neh", "Nehemiah", "Neh", "OT", 13, "neh, ne"),
        book(17, "Esth", "Esther", "Esth", "OT", 10, "esth, est"),
        book(18, "Job", "Job", "Job", "OT", 42, "jb"),
        book(19, "Ps", "Psalms", "Ps", "OT", 150, "psalms, psalm, ps, psa, psm"),
        book(20, "Prov", "Proverbs", "Prov", "OT", 31, "prov, pro, prv"),
        book(21, "Eccl", "Ecclesiastes", "Eccl", "OT", 12, "ecclesiastes, eccl, ecc"),
        book(22, "Song", "Song of Solomon", "Song", "OT", 8, "song of solomon, song of songs, canticles, canticle, song, sos"),
        book(23, "Isa", "Isaiah", "Isa", "OT", 66, "isa"),
        book(24, "Jer", "Jeremiah", "Jer", "OT", 52, "jer"),
        book(25, "Lam", "Lamentations", "Lam", "OT", 5, "lam"),
        book(26, "Ezek", "Ezekiel", "Ezek", "OT", 48, "ezek, ezk, eze"),
        book(27, "Dan", "Daniel", "Dan", "OT", 12, "dan, dn"),
        book(28, "Hos", "Hosea", "Hos", "OT", 14, "hos"),
        book(29, "Joel", "Joel", "Joel", "OT", 3, "joe, jl"),
        book(30, "Amos", "Amos", "Amos", "OT", 9, "amos"),
        book(31, "Obad", "Obadiah", "Obad", "OT", 1, "obad, oba"),
        book(32, "Jonah", "Jonah", "Jonah", "OT", 4, "jonah, jon, jnh"),
        book(33, "Mic", "Micah", "Mic", "OT", 7, "mic"),
        book(34, "Nah", "Nahum", "Nah", "OT", 3, "nah"),
        book(35, "Hab", "Habakkuk", "Hab", "OT", 3, "hab"),
        book(36, "Zeph", "Zephaniah", "Zeph", "OT", 3, "zeph, zep"),
        book(37, "Hag", "Haggai", "Hag", "OT", 2, "hag"),
        book(38, "Zech", "Zechariah", "Zech", "OT", 14, "zech, zec"),
        book(39, "Mal", "Malachi", "Mal", "OT", 4, "mal"),
        book(40, "Matt", "Matthew", "Matt", "NT", 28, "matthew, matt, mt"),
        book(41, "Mark", "Mark", "Mark", "NT", 16, "mk, mrk"),
        book(42, "Luke", "Luke", "Luke", "NT", 24, "lk, lu"),
        book(43, "John", "John", "John", "NT", 21, "jn, joh"),
        book(44, "Acts", "Acts", "Acts", "NT", 28, "ac"),
        book(45, "Rom", "Romans", "Rom", "NT", 16, "rom, ro"),
        book(46, "1Cor", "1 Corinthians", "1 Cor", "NT", 16, "1 corinthians, 1 cor, 1cor, i corinthians, i cor"),
        book(47, "2Cor", "2 Corinthians", "2 Cor", "NT", 13, "2 corinthians, 2 cor, 2cor, ii corinthians, ii cor"),
        book(48, "Gal", "Galatians", "Gal", "NT", 6, "gal"),
        book(49, "Eph", "Ephesians", "Eph", "NT", 6, "eph"),
        book(50, "Phil", "Philippians", "Phil", "NT", 4, "phil, php"),
        book(51, "Col", "Colossians", "Col", "NT", 4, "col"),
        book(52, "1Thess", "1 Thessalonians", "1 Thess", "NT", 5, "1 thessalonians, 1 thess, 1 thes, 1th, i thessalonians, i thess"),
        book(53, "2Thess", "2 Thessalonians", "2 Thess", "NT", 3, "2 thessalonians, 2 thess, 2 thes, 2th, ii thessalonians, ii thess"),
        book(54, "1Tim", "1 Timothy", "1 Tim", "NT", 6, "1 timothy, 1 tim, 1tim, i timothy, i tim"),
        book(55, "2Tim", "2 Timothy", "2 Tim", "NT", 4, "2 timothy, 2 tim, 2tim, ii timothy, ii tim"),
        book(56, "Titus", "Titus", "Titus", "NT", 3, "tit"),
        book(57, "Phlm", "Philemon", "Phlm", "NT", 1, "philemon, phlm, phm, philem"),
        book(58, "Heb", "Hebrews", "Heb", "NT", 13, "heb"),
        book(59, "Jas", "James", "Jas", "NT", 5, "jas, jm"),
        book(60, "1Pet", "1 Peter", "1 Pet", "NT", 5, "1 peter, 1 pet, 1pet, i peter, i pet"),
        book(61, "2Pet", "2 Peter", "2 Pet", "NT", 3, "2 peter, 2 pet, 2pet, ii peter, ii pet"),
        book(62, "1John", "1 John", "1 John", "NT", 5, "1 john, 1 jn, 1jn, i john, i jn"),
        book(63, "2John", "2 John", "2 John", "NT", 1, "2 john, 2 jn, 2jn, ii john, ii jn"),
        book(64, "3John", "3 John", "3 John", "NT", 1, "3 john, 3 jn, 3jn, iii john, iii jn"),
        book(65, "Jude", "Jude", "Jude", "NT", 1, "jud"),
        book(66, "Rev", "Revelation", "Rev", "NT", 22, "rev, revelation, apocalypse"),
    )

    private val byIdMap = all.associateBy { it.id }
    private val byAlias: Map<String, BookInfo>
    private val pattern: Regex

    init {
        val pairs = all.flatMap { info -> info.aliases.map { it to info } }
            .distinctBy { it.first }
            .sortedByDescending { it.first.length }
        byAlias = pairs.toMap()
        val alternation = pairs.joinToString("|") { Regex.escape(it.first) }
        pattern = Regex(
            "(?i)(?<![A-Za-z])($alternation)" +
                """(?:\.\s*|\s+)(\d{1,3})(?:\s*[-–—]\s*(\d{1,3}))?""" +
                """(?:\s*[:.]\s*(\d{1,3})(?:\s*[-–—]\s*(\d{1,3}))?)?""" +
                """(?:\s+(LXX|Septuagint)\b)?""",
        )
    }

    fun byId(id: Int): BookInfo = byIdMap[id] ?: error("Unknown book $id")

    fun parseJump(raw: String): JumpTarget? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val links = scanLinks(text)
        if (links.isNotEmpty() && links.first().start == 0 && linksCover(text, links)) {
            return JumpTarget.Verse(links.first().ref)
        }
        val hits = findAll(text)
        val hit = hits.singleOrNull() ?: return null
        if (hit.start != 0 || hit.end < text.length) return null
        return if (hit.verse == null) {
            JumpTarget.Chapter(hit.bookId, hit.chapter)
        } else {
            JumpTarget.Verse(hit.toRef())
        }
    }

    /**
     * Every scripture reference in [text], including comma lists
     * (`Matt 1:20, 24`), ranges (`Luke 1:26-38` or an en dash), and a version
     * suffix (`LXX`, `Hebrew Masoretic`, `KJV`, or a name in [versionNames]).
     * The link opens at the first verse. [ScriptureRef.endVerse] is the range.
     */
    fun scanLinks(text: String, versionNames: Collection<String> = emptyList()): List<ScriptureLink> {
        val names = versionNames.map { it.trim() }.filter { it.length >= 2 }
        val links = mutableListOf<ScriptureLink>()
        var consumedUntil = 0
        for (hit in findAll(text)) {
            val verse = hit.verse ?: continue
            if (hit.start < consumedUntil) continue
            var end = hit.end
            var version = if (hit.lxx) "LXX" else null
            if (version == null) {
                readSuffix(text, end, names)?.let { suffix ->
                    end = suffix.end
                    version = suffix.name
                }
            }
            links += ScriptureLink(hit.start, end, hit.toRef(versionName = version))
            var chapter = hit.chapter
            while (true) {
                val more = readContinuation(text, end, hit.bookId, chapter) ?: break
                var contEnd = more.end
                var contVersion: String? = null
                readSuffix(text, contEnd, names)?.let { suffix ->
                    contEnd = suffix.end
                    contVersion = suffix.name
                }
                links += ScriptureLink(
                    more.start,
                    contEnd,
                    ScriptureRef(
                        bookId = hit.bookId,
                        chapter = more.chapter,
                        verse = more.verse,
                        endVerse = more.endVerse,
                        lxx = contVersion.equals("LXX", true) || contVersion.equals("Septuagint", true),
                        versionName = contVersion,
                    ),
                )
                chapter = more.chapter
                end = contEnd
            }
            consumedUntil = end
        }
        return links
    }

    private fun linksCover(text: String, links: List<ScriptureLink>): Boolean {
        if (links.first().start != 0 || links.last().end != text.length) return false
        for (i in text.indices) {
            val inside = links.any { i >= it.start && i < it.end }
            if (inside) continue
            val ch = text[i]
            if (ch.isWhitespace() || ch == ',') continue
            return false
        }
        return true
    }

    private data class Suffix(val end: Int, val name: String)

    private fun readSuffix(text: String, at: Int, versionNames: List<String>): Suffix? {
        if (at >= text.length) return null
        val tail = text.substring(at)
        val tokens = linkedSetOf(
            "Hebrew Masoretic",
            "Masoretic Text",
            "Septuagint",
            "Masoretic",
            "LXX",
            "KJV",
            "WEB",
            "BSB",
            "MT",
        )
        versionNames.sortedByDescending { it.length }.forEach { tokens += it }
        val ordered = tokens.sortedByDescending { it.length }
        for (token in ordered) {
            val match = Regex("(?i)^\\s+${Regex.escape(token)}\\b").find(tail) ?: continue
            val end = at + match.range.last + 1
            val rest = text.substring(end)
            if (Regex("""^\s+\d""").containsMatchIn(rest)) continue
            val canonical = when (token.lowercase()) {
                "lxx", "septuagint" -> "LXX"
                "hebrew masoretic", "masoretic text", "masoretic", "mt" -> "Hebrew"
                "kjv" -> "KJV"
                "web" -> "WEB"
                "bsb" -> "BSB"
                else -> versionNames.firstOrNull { it.equals(token, true) } ?: token
            }
            return Suffix(end, canonical)
        }
        return null
    }

    private data class Cont(val start: Int, val end: Int, val chapter: Int, val verse: Int, val endVerse: Int?)

    private fun readContinuation(text: String, at: Int, bookId: Int, chapter: Int): Cont? {
        if (at >= text.length) return null
        val match = Regex(
            """^\s*,\s*(\d{1,3})(?:\s*[:.]\s*(\d{1,3}))?(?:\s*[-–—]\s*(\d{1,3}))?""",
        ).find(text.substring(at)) ?: return null
        val first = match.groupValues[1].toIntOrNull() ?: return null
        val afterColon = match.groupValues[2].toIntOrNull()
        val range = match.groupValues[3].toIntOrNull()
        val group = match.groups[1] ?: return null
        val start = at + group.range.first
        val end = at + match.range.last + 1
        return if (afterColon != null) {
            if (first <= 0 || afterColon <= 0) return null
            Cont(start, end, first, afterColon, range?.takeIf { it > afterColon })
        } else {
            if (first <= 0) return null
            Cont(start, end, chapter, first, range?.takeIf { it > first })
        }.also { if (bookId <= 0) return null }
    }

    fun findAll(text: String): List<RefHit> {
        return pattern.findAll(text).mapNotNull { match ->
            val alias = match.groupValues[1].lowercase()
            val info = byAlias[alias] ?: return@mapNotNull null
            val first = match.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            val firstEnd = match.groupValues[3].toIntOrNull()
            val verseNum = match.groupValues[4].toIntOrNull()
            val verseEnd = match.groupValues[5].toIntOrNull()
            val lxx = match.groupValues[6].isNotEmpty()
            val (chapter, verse, endVerse) = if (verseNum != null) {
                Triple(first, verseNum, verseEnd)
            } else if (info.chapters == 1) {
                Triple(1, first, firstEnd)
            } else {
                Triple(first, null, null)
            }
            if (chapter <= 0 || (verse != null && verse <= 0)) return@mapNotNull null
            RefHit(
                start = match.range.first,
                end = match.range.last + 1,
                bookId = info.id,
                chapter = chapter,
                verse = verse,
                endVerse = endVerse,
                lxx = lxx,
            )
        }.toList()
    }
}

private fun book(
    id: Int,
    osis: String,
    name: String,
    abbrev: String,
    testament: String,
    chapters: Int,
    extra: String,
): BookInfo {
    val aliases = (listOf(name, abbrev) + extra.split(","))
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }
        .distinct()
    return BookInfo(id, osis, name, abbrev, testament, chapters, aliases)
}

data class ScriptureRef(
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val endVerse: Int? = null,
    val lxx: Boolean = false,
    val versionName: String? = null,
) {
    fun label(): String {
        val base = Books.byId(bookId).cite(chapter, verse, endVerse, lxx)
        val extra = versionName?.takeIf { it.isNotBlank() && !lxx && !base.endsWith(it, ignoreCase = true) }
        return if (extra == null) base else "$base $extra"
    }

    fun asksForHebrew(): Boolean = versionName.equals("Hebrew", true)

    fun asksForLxx(): Boolean = lxx || versionName.equals("LXX", true) || versionName.equals("Septuagint", true)

    fun englishTranslationId(): String? = when (versionName?.uppercase()) {
        "KJV" -> "kjv"
        "WEB" -> "web"
        "BSB" -> "bsb"
        else -> null
    }
}

data class ScriptureLink(val start: Int, val end: Int, val ref: ScriptureRef)

data class RefHit(
    val start: Int,
    val end: Int,
    val bookId: Int,
    val chapter: Int,
    val verse: Int?,
    val endVerse: Int?,
    val lxx: Boolean,
) {
    fun toRef(versionName: String? = null): ScriptureRef {
        val name = versionName ?: if (lxx) "LXX" else null
        return ScriptureRef(
            bookId = bookId,
            chapter = chapter,
            verse = verse ?: 1,
            endVerse = endVerse,
            lxx = lxx || name.equals("LXX", true),
            versionName = name,
        )
    }
}

sealed class JumpTarget {
    data class Chapter(val bookId: Int, val chapter: Int) : JumpTarget()
    data class Verse(val ref: ScriptureRef) : JumpTarget()
}
