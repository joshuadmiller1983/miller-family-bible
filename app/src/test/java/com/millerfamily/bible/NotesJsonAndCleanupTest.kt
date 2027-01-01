package com.millerfamily.bible

import com.millerfamily.bible.model.ExportPack
import com.millerfamily.bible.model.FreeformCleanup
import com.millerfamily.bible.model.NoteCodec
import com.millerfamily.bible.model.NoteRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NotesJsonAndCleanupTest {
    @Test
    fun singleFileExportUsesClearNamesAndNumericReferences() {
        val notes = listOf(
            NoteRecord(
                bookId = 1,
                chapter = 1,
                verse = 1,
                acceptedGreek = "בְּרֵאשִׁית",
                englishTranslation = "In the beginning.",
                notableVariants = "Stable.",
                synoptic = "None.",
                narrative = "Creation.",
                freeform = "A family note.",
                crossRefs = listOf("John 1:1"),
            ),
            NoteRecord(
                bookId = 65,
                chapter = 1,
                verse = 8,
                acceptedGreek = "ὅμως",
                englishTranslation = "Yet in the same way.",
                freeform = "Jude note.",
            ),
        )
        val json = NoteCodec.toJson(notes)
        assertTrue(json.contains("\"format\": \"miller-family-bible-notes\""))
        assertTrue(json.contains("\"original\""))
        assertTrue(json.contains("\"english\""))
        assertTrue(json.contains("\"variants\""))
        assertTrue(json.contains("\"parallels\""))
        assertTrue(json.contains("\"historicalSense\""))
        assertTrue(json.contains("\"freeform\""))
        assertFalse(json.contains("acceptedGreek"))
        assertFalse(json.contains("englishTranslation"))
        assertTrue(json.contains("\"book\": \"Jude\""))
        assertTrue(json.contains("\"chapter\": 1"))
        assertTrue(json.contains("\"verse\": 8"))
        val restored = NoteCodec.parseBackup(json).notes
        assertEquals(notes.map { it.acceptedGreek }, restored.map { it.acceptedGreek })
        assertEquals(notes.map { it.englishTranslation }, restored.map { it.englishTranslation })
        assertEquals(notes.map { it.freeform }, restored.map { it.freeform })
        assertEquals(listOf("John 1:1"), restored[0].crossRefs)
        assertEquals(65, restored[1].bookId)
        assertEquals(1, restored[1].chapter)
        assertEquals(8, restored[1].verse)
    }

    @Test
    fun oldVersionOneBackupStillRestoresIncludingJudeAndUndoFields() {
        val old = """
            {
              "format": "miller-family-bible-notes",
              "version": 1,
              "notes": [
                {
                  "reference": "Jude 8",
                  "acceptedGreek": "ὅμως",
                  "englishTranslation": "Yet.",
                  "notableVariants": "A variant.",
                  "synoptic": "A parallel.",
                  "narrative": "A sense.",
                  "notes": "Keep this freeform.",
                  "crossReferences": ["2 Peter 2:10"]
                }
              ]
            }
        """.trimIndent()
        val note = NoteCodec.parseBackup(old).notes.single()
        assertEquals(65, note.bookId)
        assertEquals(1, note.chapter)
        assertEquals(8, note.verse)
        assertEquals("ὅμως", note.acceptedGreek)
        assertEquals("Yet.", note.englishTranslation)
        assertEquals("A variant.", note.notableVariants)
        assertEquals("A parallel.", note.synoptic)
        assertEquals("A sense.", note.narrative)
        assertEquals("Keep this freeform.", note.freeform)
        assertEquals(listOf("2 Peter 2:10"), note.crossRefs)
    }

    @Test
    fun exportAllBookJsonKeepsItsOwnFieldNames() {
        val book = ExportPack.parseBook(
            """
            {"format":"miller-family-bible-export","version":1,"book":"Jude","bookId":65,"verses":[
              {"book":"Jude","chapter":1,"verse":8,"original":"ὅμως","english":"Yet.","variants":"","parallels":"","historicalSense":"","author":"Joshua Miller","updatedAt":1}
            ]}
            """.trimIndent(),
        )
        val json = ExportPack.jsonBook(book)
        assertTrue(json.contains("\"original\""))
        assertTrue(json.contains("\"historicalSense\""))
        assertFalse(json.contains("acceptedGreek"))
        assertFalse(json.contains("miller-family-bible-notes"))
        assertEquals(1, book.verses.single().chapter)
        assertEquals(8, book.verses.single().verse)
    }

    @Test
    fun cleanupClearsOnlyMatchingFreeformAndSkipsEditedText() {
        val file = """
            {
              "format": "miller-family-bible-freeform-cleanup",
              "version": 1,
              "verses": [
                {"book":"Exodus","bookId":2,"chapter":1,"verse":1,"freeform":"."},
                {"book":"Exodus","bookId":2,"chapter":2,"verse":22,"freeform":"old paste"},
                {"book":"Jude","bookId":65,"chapter":1,"verse":8,"freeform":"stray"}
              ]
            }
        """.trimIndent()
        val items = FreeformCleanup.parse(file)!!
        assertEquals(3, items.size)
        val existing = listOf(
            NoteRecord(2, 1, 1, acceptedGreek = "Hebrew stays", englishTranslation = "English stays", freeform = ".", crossRefs = listOf("Genesis 1:1")),
            NoteRecord(2, 2, 22, englishTranslation = "Still here", freeform = "Joshua edited this"),
            NoteRecord(65, 1, 8, freeform = "stray"),
        )
        val preview = FreeformCleanup.preview(existing, items)
        assertEquals(2, preview.willClear)
        assertEquals(1, preview.skippedEdited)
        assertEquals(0, preview.missing)
        val cleared = FreeformCleanup.cleared(existing[0])
        assertEquals("", cleared.freeform)
        assertEquals("Hebrew stays", cleared.acceptedGreek)
        assertEquals("English stays", cleared.englishTranslation)
        assertEquals(listOf("Genesis 1:1"), cleared.crossRefs)
        assertEquals("Joshua edited this", existing[1].freeform)
    }

    @Test
    fun cleanupFileFromTheApprovedListRoundTripsWhenPresent() {
        val path = System.getenv("MILLER_CLEANUP") ?: return
        val text = File(path).readText()
        val items = FreeformCleanup.parse(text)!!
        assertEquals(1948, items.size)
        val notes = items.map { item ->
            NoteRecord(
                bookId = item.bookId,
                chapter = item.chapter,
                verse = item.verse,
                englishTranslation = "Kept.",
                freeform = item.freeform,
            )
        }
        val preview = FreeformCleanup.preview(notes, items)
        assertEquals(1948, preview.willClear)
        assertEquals(0, preview.skippedEdited)
        val edited = notes.mapIndexed { index, note -> if (index == 0) note.copy(freeform = note.freeform + " edited") else note }
        val afterEdit = FreeformCleanup.preview(edited, items)
        assertEquals(1947, afterEdit.willClear)
        assertEquals(1, afterEdit.skippedEdited)
        val exported = NoteCodec.toJson(notes)
        val restored = NoteCodec.parseBackup(exported).notes
        assertEquals(notes.map { it.freeform }, restored.map { it.freeform })
        assertEquals(notes.map { Triple(it.bookId, it.chapter, it.verse) }, restored.map { Triple(it.bookId, it.chapter, it.verse) })
    }
}
