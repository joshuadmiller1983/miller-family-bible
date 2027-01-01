package com.millerfamily.bible.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object VerseKey {
    fun pack(book: Int, chapter: Int, verse: Int): Int = book * 65536 + chapter * 256 + verse

    fun book(key: Int): Int = key / 65536

    fun chapter(key: Int): Int = (key / 256) % 256

    fun verse(key: Int): Int = key % 256
}

data class ReadingSlice(val bookId: Int, val chapter: Int)

data class ReadingDay(val index: Int, val slices: List<ReadingSlice>) {
    fun label(): String = slices.joinToString("; ") { slice ->
        val book = Books.byId(slice.bookId)
        "${book.name} ${slice.chapter}"
    }
}

object ReadingPlans {
    fun bibleYear(): List<ReadingDay> = spread(chapters(1, 66), 365)

    fun nt90(): List<ReadingDay> = spread(chapters(40, 66), 90)

    fun gospels30(): List<ReadingDay> = spread(chapters(40, 43), 30)

    fun psalmsProverbs(): List<ReadingDay> = (0 until 150).map { index ->
        ReadingDay(
            index,
            listOf(
                ReadingSlice(19, index + 1),
                ReadingSlice(20, (index % 31) + 1),
            ),
        )
    }

    fun custom(firstBook: Int, lastBook: Int, days: Int): List<ReadingDay> =
        spread(chapters(firstBook, lastBook), days.coerceAtLeast(1))

    fun chapters(firstBook: Int, lastBook: Int): List<ReadingSlice> {
        val start = minOf(firstBook, lastBook)
        val end = maxOf(firstBook, lastBook)
        return Books.all.filter { it.id in start..end }.flatMap { book ->
            (1..book.chapters).map { ReadingSlice(book.id, it) }
        }
    }

    fun spread(slices: List<ReadingSlice>, days: Int): List<ReadingDay> {
        if (slices.isEmpty()) return emptyList()
        val count = days.coerceAtLeast(1)
        val base = slices.size / count
        val extra = slices.size % count
        var cursor = 0
        return (0 until count).map { index ->
            val take = base + if (index < extra) 1 else 0
            val part = if (take == 0) emptyList() else slices.subList(cursor, cursor + take)
            cursor += take
            ReadingDay(index, part)
        }
    }

    /** Consecutive completed calendar days, ending today or yesterday. */
    fun streak(completedDates: Set<Int>, today: Int): Int {
        var cursor = if (today in completedDates) today else Dates.previous(today)
        var count = 0
        while (cursor in completedDates) {
            count++
            cursor = Dates.previous(cursor)
        }
        return count
    }
}

object Dates {
    fun ymd(date: LocalDate): Int = date.year * 10000 + date.monthValue * 100 + date.dayOfMonth

    fun previous(ymd: Int): Int = ymd(local(ymd).minusDays(1))

    fun plusDays(ymd: Int, days: Int): Int = ymd(local(ymd).plusDays(days.toLong()))

    fun nextAlarm(nowMillis: Long, minuteOfDay: Int, zone: ZoneId = ZoneId.systemDefault()): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val minute = minuteOfDay.coerceIn(0, 23 * 60 + 59)
        var target = now.toLocalDate().atTime(minute / 60, minute % 60).atZone(zone)
        if (!target.toInstant().isAfter(now.toInstant())) target = target.plusDays(1)
        return target.toInstant().toEpochMilli()
    }

    private fun local(ymd: Int) = LocalDate.of(ymd / 10000, (ymd / 100) % 100, ymd % 100)
}

data class CardState(
    val ease: Int = 250,
    val interval: Int = 0,
    val reps: Int = 0,
    val due: Int = 0,
)

object MemoryReview {
    /** grade 0 again, 1 good, 2 easy. Ease is stored in hundredths (250 = 2.50). */
    fun review(card: CardState, grade: Int, today: Int): CardState {
        if (grade <= 0) {
            return card.copy(
                ease = (card.ease - 20).coerceAtLeast(130),
                interval = 1,
                reps = 0,
                due = Dates.plusDays(today, 1),
            )
        }
        val reps = card.reps + 1
        var interval = when {
            card.reps <= 0 -> 1
            card.reps == 1 -> 3
            else -> (card.interval * card.ease / 100).coerceAtLeast(1)
        }
        var ease = card.ease
        if (grade >= 2) {
            interval = (interval * 13 / 10).coerceAtLeast(interval + 1)
            ease = (ease + 15).coerceAtMost(400)
        }
        return CardState(ease, interval, reps, Dates.plusDays(today, interval))
    }
}

object Morphology {
    fun explain(code: String): String {
        val parts = code.trim().split(Regex("\\s+"), limit = 2)
        if (parts.isEmpty()) return code
        val pos = parts[0]
        val parse = parts.getOrNull(1).orEmpty()
        return if (pos.startsWith("H") || code.startsWith("H")) hebrew(code) else greek(pos, parse)
    }

    private fun greek(pos: String, parse: String): String {
        val kind = when (pos) {
            "N-" -> "noun"
            "V-" -> "verb"
            "A-" -> "adjective"
            "D-" -> "adverb"
            "C-" -> "conjunction"
            "P-" -> "preposition"
            "RA" -> "article"
            "RD" -> "demonstrative"
            "RI" -> "indefinite pronoun"
            "RP" -> "personal pronoun"
            "RR" -> "relative pronoun"
            "I-" -> "interjection"
            "X-" -> "particle"
            else -> pos
        }
        if (parse.length < 8) return kind
        val bits = listOf(
            person(parse[0]), tense(parse[1]), voice(parse[2]), mood(parse[3]),
            case(parse[4]), number(parse[5]), gender(parse[6]), degree(parse[7]),
        ).filter { it.isNotEmpty() }
        return (listOf(kind) + bits).joinToString(", ")
    }

    private fun hebrew(code: String): String = code.split("/").joinToString("; ") { piece ->
        val body = piece.removePrefix("H")
        when {
            body.startsWith("V") && body.length >= 6 -> {
                val stem = when (body[1]) {
                    'q' -> "qal"; 'N', 'n' -> "niphal"; 'p' -> "piel"; 'P' -> "pual"
                    'h' -> "hiphil"; 'H' -> "hophal"; 't' -> "hithpael"; else -> body[1].toString()
                }
                val form = when (body[2]) {
                    'p' -> "perfect"; 'q' -> "sequential perfect"; 'i' -> "imperfect"
                    'w' -> "sequential imperfect"; 'h' -> "cohortative"; 'j' -> "jussive"
                    'v' -> "imperative"; 'r' -> "participle"; 's' -> "passive participle"
                    'a' -> "infinitive absolute"; 'c' -> "infinitive construct"; else -> body[2].toString()
                }
                "verb, $stem, $form, ${body.drop(3)}"
            }
            body.startsWith("N") -> "noun ${body.drop(1)}"
            body.startsWith("A") -> "adjective ${body.drop(1)}"
            body.startsWith("R") -> "preposition"
            body.startsWith("C") -> "conjunction"
            body.startsWith("T") -> "particle ${body.drop(1)}"
            body.startsWith("P") -> "pronoun ${body.drop(1)}"
            else -> body
        }
    }

    private fun person(ch: Char) = when (ch) { '1' -> "1st person"; '2' -> "2nd person"; '3' -> "3rd person"; else -> "" }
    private fun tense(ch: Char) = when (ch) {
        'P' -> "present"; 'I' -> "imperfect"; 'F' -> "future"; 'A' -> "aorist"; 'X' -> "perfect"; 'Y' -> "pluperfect"; else -> ""
    }
    private fun voice(ch: Char) = when (ch) { 'A' -> "active"; 'M' -> "middle"; 'P' -> "passive"; else -> "" }
    private fun mood(ch: Char) = when (ch) {
        'I' -> "indicative"; 'D' -> "imperative"; 'S' -> "subjunctive"; 'O' -> "optative"; 'N' -> "infinitive"; 'P' -> "participle"; else -> ""
    }
    private fun case(ch: Char) = when (ch) { 'N' -> "nominative"; 'G' -> "genitive"; 'D' -> "dative"; 'A' -> "accusative"; else -> "" }
    private fun number(ch: Char) = when (ch) { 'S' -> "singular"; 'P' -> "plural"; else -> "" }
    private fun gender(ch: Char) = when (ch) { 'M' -> "masculine"; 'F' -> "feminine"; 'N' -> "neuter"; else -> "" }
    private fun degree(ch: Char) = when (ch) { 'C' -> "comparative"; 'S' -> "superlative"; else -> "" }
}

object VerseOfTheDay {
    val verses: List<Triple<Int, Int, Int>> = listOf(
        Triple(43, 3, 16), Triple(1, 1, 1), Triple(19, 23, 1), Triple(43, 1, 1),
        Triple(45, 8, 28), Triple(50, 4, 13), Triple(24, 29, 11), Triple(23, 41, 10),
        Triple(40, 11, 28), Triple(20, 3, 5), Triple(6, 1, 9), Triple(19, 46, 1),
        Triple(45, 12, 2), Triple(55, 3, 16), Triple(58, 11, 1), Triple(43, 14, 6),
        Triple(40, 28, 19), Triple(19, 119, 105), Triple(23, 40, 31), Triple(46, 13, 4),
        Triple(48, 5, 22), Triple(49, 2, 8), Triple(45, 3, 23), Triple(45, 6, 23),
        Triple(43, 11, 25), Triple(42, 1, 37), Triple(1, 18, 14), Triple(19, 19, 1),
        Triple(51, 3, 16), Triple(62, 4, 8), Triple(66, 21, 4), Triple(19, 34, 8),
        Triple(23, 9, 6), Triple(42, 2, 11), Triple(43, 8, 32), Triple(45, 5, 8),
        Triple(49, 2, 10), Triple(50, 4, 6), Triple(19, 51, 10), Triple(19, 139, 14),
        Triple(20, 16, 3), Triple(40, 22, 37), Triple(43, 15, 5), Triple(44, 1, 8),
        Triple(45, 8, 1), Triple(47, 5, 17), Triple(48, 2, 20), Triple(49, 6, 10),
        Triple(50, 1, 6), Triple(51, 1, 15), Triple(52, 5, 16), Triple(58, 4, 12),
        Triple(59, 1, 5), Triple(60, 5, 7), Triple(62, 1, 9), Triple(66, 3, 20),
        Triple(1, 1, 27), Triple(2, 14, 14), Triple(5, 6, 4), Triple(6, 24, 15),
        Triple(9, 16, 7), Triple(19, 27, 1), Triple(19, 37, 4), Triple(19, 100, 4),
        Triple(19, 121, 1), Triple(20, 4, 23), Triple(21, 3, 1), Triple(23, 26, 3),
        Triple(23, 53, 5), Triple(24, 33, 3), Triple(25, 3, 22), Triple(33, 6, 8),
        Triple(35, 2, 14), Triple(38, 4, 6), Triple(40, 5, 3), Triple(40, 6, 9),
        Triple(40, 7, 7), Triple(42, 6, 31), Triple(43, 6, 35), Triple(43, 10, 10),
        Triple(43, 14, 27), Triple(45, 10, 9), Triple(46, 10, 13), Triple(47, 12, 9),
        Triple(49, 3, 20), Triple(50, 4, 8), Triple(51, 3, 23), Triple(55, 1, 7),
        Triple(56, 3, 5), Triple(58, 12, 1), Triple(59, 1, 17), Triple(60, 1, 3),
        Triple(62, 4, 19), Triple(65, 1, 24), Triple(66, 22, 20),
    )

    fun reference(dayOfYear: Int): Triple<Int, Int, Int> = verses[Math.floorMod(dayOfYear - 1, verses.size)]
}
