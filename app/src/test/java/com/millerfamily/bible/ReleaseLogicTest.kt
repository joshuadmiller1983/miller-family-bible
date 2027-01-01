package com.millerfamily.bible

import com.millerfamily.bible.data.NotesSchema
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.CardState
import com.millerfamily.bible.model.Dates
import com.millerfamily.bible.model.MemoryReview
import com.millerfamily.bible.model.Morphology
import com.millerfamily.bible.model.ReadingPlans
import com.millerfamily.bible.model.ReadingSlice
import com.millerfamily.bible.model.VerseKey
import com.millerfamily.bible.ui.firstLetters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.DriverManager
import java.time.ZoneId
import java.time.ZonedDateTime

class ReleaseLogicTest {
    @Test
    fun verseKeysRoundTripLongChapters() {
        val key = VerseKey.pack(19, 119, 176)
        assertEquals(19, VerseKey.book(key))
        assertEquals(119, VerseKey.chapter(key))
        assertEquals(176, VerseKey.verse(key))
    }

    @Test
    fun plansCoverEachChapterOnce() {
        val year = ReadingPlans.bibleYear()
        assertEquals(365, year.size)
        val slices = year.flatMap { it.slices }
        assertEquals(Books.all.sumOf { it.chapters }, slices.size)
        assertEquals(slices.toSet(), slices.toSet())
        assertEquals(slices.size, slices.distinct().size)
        val gospels = ReadingPlans.gospels30().flatMap { it.slices }
        assertEquals(setOf(40, 41, 42, 43), gospels.map { it.bookId }.toSet())
        assertTrue(ReadingPlans.nt90().all { day -> day.slices.all { it.bookId >= 40 } })
        val psalm = ReadingPlans.psalmsProverbs()[31]
        assertEquals(ReadingSlice(19, 32), psalm.slices[0])
        assertEquals(ReadingSlice(20, 1), psalm.slices[1])
    }

    @Test
    fun streakStopsAtAGapAndReviewMovesTheCard() {
        val today = 20260110
        assertEquals(2, ReadingPlans.streak(setOf(20260110, 20260109), today))
        assertEquals(1, ReadingPlans.streak(setOf(20260109, 20260107), today))
        assertEquals(0, ReadingPlans.streak(emptySet(), today))
        val again = MemoryReview.review(CardState(), 0, today)
        assertEquals(0, again.reps)
        assertEquals(Dates.plusDays(today, 1), again.due)
        val good = MemoryReview.review(CardState(reps = 1, interval = 1), 1, today)
        assertEquals(3, good.interval)
        val easy = MemoryReview.review(CardState(reps = 2, interval = 3, ease = 250), 2, today)
        assertTrue(easy.interval > 3)
        assertEquals("F n", firstLetters("For no"))
        assertTrue(Morphology.explain("N- ----NSF-").contains("singular"))
    }

    @Test
    fun alarmsLandOnTheNextChosenMinute() {
        val zone = ZoneId.of("UTC")
        val morning = ZonedDateTime.of(2026, 1, 1, 6, 0, 0, 0, zone).toInstant().toEpochMilli()
        val later = ZonedDateTime.of(2026, 1, 1, 8, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(ZonedDateTime.of(2026, 1, 1, 7, 0, 0, 0, zone).toInstant().toEpochMilli(), Dates.nextAlarm(morning, 7 * 60, zone))
        assertEquals(ZonedDateTime.of(2026, 1, 2, 7, 0, 0, 0, zone).toInstant().toEpochMilli(), Dates.nextAlarm(later, 7 * 60, zone))
    }

    @Test
    fun version3DatabaseGainsPlansAndKeepsTheNote() {
        Class.forName("org.sqlite.JDBC")
        val connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        val exec = { sql: String -> connection.createStatement().execute(sql); Unit }
        exec(
            """
            CREATE TABLE notes (
              book INTEGER NOT NULL, chapter INTEGER NOT NULL, verse INTEGER NOT NULL,
              accepted_greek TEXT NOT NULL DEFAULT '', english_translation TEXT NOT NULL DEFAULT '',
              notable_variants TEXT NOT NULL DEFAULT '', synoptic TEXT NOT NULL DEFAULT '',
              narrative TEXT NOT NULL DEFAULT '', freeform TEXT NOT NULL DEFAULT '',
              cross_refs TEXT NOT NULL DEFAULT '', updated_at INTEGER NOT NULL,
              PRIMARY KEY (book, chapter, verse)
            )
            """.trimIndent(),
        )
        connection.createStatement().executeUpdate(
            "INSERT INTO notes (book, chapter, verse, english_translation, updated_at) VALUES (42, 1, 37, 'For no word from God will ever fail.', 4)",
        )
        NotesSchema.upgrade(exec, 3)
        val note = connection.createStatement().executeQuery("SELECT english_translation FROM notes WHERE verse=37")
        assertTrue(note.next())
        assertEquals("For no word from God will ever fail.", note.getString(1))
        val tables = connection.createStatement().executeQuery(
            "SELECT name FROM sqlite_master WHERE name IN ('plan_days','memory_cards')",
        )
        val names = mutableSetOf<String>()
        while (tables.next()) names += tables.getString(1)
        assertEquals(setOf("plan_days", "memory_cards"), names)
    }
}
