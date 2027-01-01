package com.millerfamily.bible

import com.millerfamily.bible.data.NotesSchema
import com.millerfamily.bible.model.Connections
import com.millerfamily.bible.model.ScriptureRef
import com.millerfamily.bible.model.SermonOrder
import com.millerfamily.bible.model.SermonPassage
import com.millerfamily.bible.model.SermonSection
import com.millerfamily.bible.model.SermonText
import com.millerfamily.bible.model.SharedNote
import com.millerfamily.bible.model.SleepTimer
import com.millerfamily.bible.model.StudyCodec
import com.millerfamily.bible.model.StudyMerge
import com.millerfamily.bible.model.StudyPackage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.DriverManager

class FamilyFeatureTest {
    @Test
    fun sleepTimerFadesThenStops() {
        val start = 1_000_000L
        val ends = SleepTimer.endsAt(start, 10)
        assertEquals(start + 600_000L, ends)
        assertEquals(1f, SleepTimer.volume(SleepTimer.remaining(start, ends)))
        assertEquals(0.5f, SleepTimer.volume(15_000L), 0.001f)
        assertEquals(0f, SleepTimer.volume(0L))
        assertFalse(SleepTimer.finished(ends - 1, ends))
        assertTrue(SleepTimer.finished(ends, ends))
        assertFalse(SleepTimer.finished(ends + 5_000, 0L))
    }

    @Test
    fun studyMergeKeepsYourNotesAndPrefersNewerTimestamps() {
        val mine = listOf(note(1, updated = 10, text = "mine"))
        val incomingMine = listOf(note(1, updated = 99, text = "replaced"))
        assertEquals(mine, StudyMerge.mergeNotes(mine, incomingMine, "local", "local"))

        val older = listOf(note(1, updated = 5, text = "old"))
        val newer = listOf(note(1, updated = 8, text = "new"))
        val merged = StudyMerge.mergeNotes(older, newer, "local", "friend")
        assertEquals("new", merged.single().freeform)

        val kept = StudyMerge.mergeNotes(newer, older, "local", "friend")
        assertEquals("new", kept.single().freeform)

        val tied = StudyMerge.mergeNotes(newer, listOf(note(1, updated = 8, text = "same time")), "local", "friend")
        assertEquals("new", tied.single().freeform)

        val added = StudyMerge.mergeNotes(newer, listOf(note(2, updated = 1, text = "extra")), "local", "friend")
        assertEquals(listOf(1, 2), added.map { it.verse })
    }

    @Test
    fun studyFileRoundTrip() {
        val pkg = StudyPackage(
            studyId = "study-1",
            studyName = "Luke",
            passage = "Luke 1",
            authorId = "friend",
            authorName = "Anna",
            exportedAt = 20,
            notes = listOf(note(37, updated = 20, text = "a \"quote\"\nand more")),
        )
        val parsed = StudyCodec.parse(StudyCodec.toJson(pkg))
        assertEquals(pkg.studyId, parsed.studyId)
        assertEquals(pkg.authorName, parsed.authorName)
        assertEquals("a \"quote\"\nand more", parsed.notes.single().freeform)
        assertEquals(37, parsed.notes.single().verse)
    }

    @Test
    fun sermonOrderAndConnections() {
        val passages = listOf(
            SermonPassage(42, 1, 37, heading = "First"),
            SermonPassage(42, 1, 38, heading = "Second"),
        )
        val moved = SermonOrder.move(passages, 1, -1)
        assertEquals("Second", moved.first().heading)
        assertEquals(passages, SermonOrder.move(passages, 0, -1))
        val links = Connections.forVerse(40, 1, 23, listOf(ScriptureRef(1, 18, 14, lxx = true)))
        assertTrue(links.any { it.kind == "quotes" && it.bookId == 23 && it.chapter == 7 })
        assertTrue(links.any { it.kind == "parallels" && it.label.contains("Genesis 18:14") })
        val markdown = SermonText.markdown(
            "The word",
            "Advent",
            "1. Promise",
            listOf(
                SermonSection(
                    heading = "Promise",
                    reference = "Matthew 1:23",
                    readings = listOf("BSB" to "The virgin will conceive."),
                    notes = "Joshua’s note",
                    connections = links,
                ),
            ),
        )
        assertTrue(markdown.contains("quotes:"))
        assertTrue(markdown.contains("parallels:"))
        assertTrue(markdown.contains("Joshua’s note"))
    }

    @Test
    fun migratingFromVersion2KeepsExistingNotes() {
        Class.forName("org.sqlite.JDBC")
        val connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        val exec = { sql: String -> connection.createStatement().execute(sql); Unit }
        exec(
            """
            CREATE TABLE notes (
              book INTEGER NOT NULL,
              chapter INTEGER NOT NULL,
              verse INTEGER NOT NULL,
              accepted_greek TEXT NOT NULL DEFAULT '',
              english_translation TEXT NOT NULL DEFAULT '',
              notable_variants TEXT NOT NULL DEFAULT '',
              synoptic TEXT NOT NULL DEFAULT '',
              narrative TEXT NOT NULL DEFAULT '',
              freeform TEXT NOT NULL DEFAULT '',
              cross_refs TEXT NOT NULL DEFAULT '',
              updated_at INTEGER NOT NULL,
              PRIMARY KEY (book, chapter, verse)
            )
            """.trimIndent(),
        )
        exec("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        exec(
            """
            CREATE TABLE user_versions (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              name TEXT NOT NULL COLLATE NOCASE UNIQUE,
              created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        connection.createStatement().executeUpdate(
            "INSERT INTO notes VALUES (42, 1, 37, 'ὅτι', 'For no word from God will ever fail.', '', '', '', '', '', 4)",
        )
        connection.createStatement().executeUpdate("INSERT INTO user_versions (name, created_at) VALUES ('LXX', 4)")
        NotesSchema.upgrade(exec, 2)
        val note = connection.createStatement().executeQuery("SELECT english_translation FROM notes WHERE book=42 AND verse=37")
        assertTrue(note.next())
        assertEquals("For no word from God will ever fail.", note.getString(1))
        val tables = connection.createStatement().executeQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name IN ('marks','studies','study_notes','sermons','sermon_passages','user_versions')",
        )
        val names = mutableSetOf<String>()
        while (tables.next()) names += tables.getString(1)
        assertEquals(setOf("marks", "studies", "study_notes", "sermons", "sermon_passages", "user_versions"), names)
        val version = connection.createStatement().executeQuery("SELECT name FROM user_versions")
        assertTrue(version.next())
        assertEquals("LXX", version.getString(1))
    }

    private fun note(verse: Int, updated: Long, text: String) = SharedNote(
        bookId = 42,
        chapter = 1,
        verse = verse,
        freeform = text,
        updatedAt = updated,
    )
}
