package com.millerfamily.bible

import com.millerfamily.bible.model.ChapterLines
import com.millerfamily.bible.model.ChapterTurn
import com.millerfamily.bible.model.CleanImport
import com.millerfamily.bible.model.ExportPack
import com.millerfamily.bible.model.ExportVerse
import com.millerfamily.bible.model.NoteDelete
import com.millerfamily.bible.model.NoteRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyFlowTest {
    @Test
    fun swipesAndButtonsStayInsideTheBook() {
        assertEquals(2, ChapterTurn.next(1, 50))
        assertNull(ChapterTurn.next(50, 50))
        assertNull(ChapterTurn.previous(1))
        assertEquals(49, ChapterTurn.previous(50))
        assertEquals(2, ChapterTurn.afterSwipe(1, 50, drag = -120f))
        assertEquals(1, ChapterTurn.afterSwipe(1, 50, drag = 120f))
        assertEquals(4, ChapterTurn.afterSwipe(4, 50, drag = 10f))
        assertEquals(50, ChapterTurn.afterSwipe(50, 50, drag = -200f))
    }

    @Test
    fun cleanedImportCountsChangesAndKeepsOtherNoteFields() {
        val current = NoteRecord(
            bookId = 1,
            chapter = 1,
            verse = 1,
            englishTranslation = "Old wording with a parallel stuffed in.",
            synoptic = "John 1:1",
            freeform = "Keep this family note",
            crossRefs = listOf("Psalm 33:6"),
            updatedAt = 5,
        )
        val exported = ExportPack.fromNotes(
            listOf(current.copy(englishTranslation = "In the beginning God created the heavens and the earth.", synoptic = "John 1:1")),
            "Joshua Miller",
        )
        val files = ExportPack.files(exported)
        val readBack = CleanImport.booksFromExport(files)
        val preview = CleanImport.preview(listOf(current), readBack)
        assertEquals(1, preview.changed)
        assertEquals(0, preview.added)
        val merged = CleanImport.merge(current, 1, readBack.single().verses.single())
        assertEquals("In the beginning God created the heavens and the earth.", merged.englishTranslation)
        assertEquals("Keep this family note", merged.freeform)
        assertEquals(listOf("Psalm 33:6"), merged.crossRefs)
        val fresh = CleanImport.preview(emptyList(), readBack)
        assertEquals(1, fresh.added)
        assertEquals(0, fresh.changed)
    }

    @Test
    fun deletingNotesKeepsFreeformOnARealVerseAndRemovesAStrayVerse() {
        val real = NoteRecord(
            bookId = 2,
            chapter = 13,
            verse = 1,
            englishTranslation = "Imported English.",
            synoptic = "A parallel.",
            freeform = "Keep this.",
            updatedAt = 9,
        )
        val realPlan = NoteDelete.plan(real, inKjv = true)
        assertFalse(realPlan.removeRow)
        assertFalse(realPlan.clearMarks)
        assertEquals("", realPlan.kept?.englishTranslation)
        assertEquals("", realPlan.kept?.synoptic)
        assertEquals("Keep this.", realPlan.kept?.freeform)
        val onlyImported = real.copy(freeform = "")
        val emptyPlan = NoteDelete.plan(onlyImported, inKjv = true)
        assertTrue(emptyPlan.removeRow)
        assertFalse(emptyPlan.clearMarks)
        val stray = NoteRecord(bookId = 2, chapter = 13, verse = 23, englishTranslation = "Not a verse.", freeform = "Also stray.")
        val strayPlan = NoteDelete.plan(stray, inKjv = false)
        assertTrue(strayPlan.removeRow)
        assertTrue(strayPlan.clearMarks)
        assertNull(strayPlan.kept)
    }

    @Test
    fun strayNotesAppearBeyondTheKjvVerseList() {
        val lines = ChapterLines.assemble(
            scripture = listOf(1 to "The KJV verse."),
            kjvVerses = setOf(1),
            notes = listOf(
                NoteRecord(bookId = 2, chapter = 13, verse = 1, englishTranslation = "Miller wording."),
                NoteRecord(bookId = 2, chapter = 13, verse = 23, englishTranslation = "There is no verse 23."),
            ),
            miller = true,
        )
        assertEquals(listOf(1, 23), lines.map { it.verse })
        assertEquals("Miller wording.", lines[0].text)
        assertFalse(lines[0].beyondKjv)
        assertEquals("There is no verse 23.", lines[1].text)
        assertTrue(lines[1].beyondKjv)
    }

    @Test
    fun cleanedImportCountsDeletionsSeparately() {
        val existing = listOf(
            NoteRecord(bookId = 2, chapter = 13, verse = 23, englishTranslation = "Stray."),
            NoteRecord(bookId = 2, chapter = 21, verse = 1, englishTranslation = "Old."),
        )
        val book = com.millerfamily.bible.model.ExportBook(
            "Exodus",
            2,
            listOf(
                ExportVerse("Exodus", 13, 23, "", "", "", "", "", "Joshua Miller", 1, delete = true),
                ExportVerse("Exodus", 21, 1, "", "New.", "", "", "", "Joshua Miller", 2),
            ),
        )
        val preview = CleanImport.preview(existing, listOf(book))
        assertEquals(1, preview.deleted)
        assertEquals(1, preview.changed)
        assertEquals(0, preview.added)
        assertEquals("Will update 1 verses, delete 1", preview.summary())
        val parsed = ExportPack.parseBook(
            """
            {"format":"miller-family-bible-export","version":1,"book":"Exodus","bookId":2,"verses":[
              {"book":"Exodus","chapter":13,"verse":23,"original":"x","english":"y","variants":"","parallels":"","historicalSense":"","author":"Joshua Miller","updatedAt":4,"delete":true}
            ]}
            """.trimIndent(),
        )
        assertTrue(parsed.verses.single().delete)
        assertEquals(23, parsed.verses.single().verse)
    }
}
