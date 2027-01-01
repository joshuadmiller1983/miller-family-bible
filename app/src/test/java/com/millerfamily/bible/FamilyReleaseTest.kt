package com.millerfamily.bible

import com.millerfamily.bible.model.ExportPack
import com.millerfamily.bible.model.FamilyExperience
import com.millerfamily.bible.model.MillerText
import com.millerfamily.bible.model.NoteRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyReleaseTest {
    @Test
    fun developerModeHidesImportTools() {
        assertFalse(FamilyExperience.showsImportTools(false))
        if (BuildConfig.USER_EDITION) {
            assertFalse(FamilyExperience.showsImportTools(true))
        } else {
            assertTrue(FamilyExperience.showsImportTools(true))
        }
        assertTrue(FamilyExperience.UNLOCK_TAPS == 7)
        listOf(
            "Paste notes from clipboard",
            "Paste text here",
            "Merge",
            "Replace",
            "Help and the study prompt",
            "Import a text version",
        ).forEach { label ->
            assertTrue(label, label in FamilyExperience.importControls)
        }
        assertTrue(FamilyExperience.importControls.none { FamilyExperience.showsImportTools(false) })
    }

    @Test
    fun millerTranslationFallsBackToThePublicDomainText() {
        val own = MillerText.resolve("For no word from God will ever fail.", "For with God nothing shall be impossible.")
        assertEquals("For no word from God will ever fail.", own?.text)
        assertFalse(own!!.fallback)
        val blank = MillerText.resolve("   ", "In the beginning God created the heavens and the earth.")
        assertTrue(blank!!.fallback)
        assertEquals("In the beginning God created the heavens and the earth.", blank.text)
        assertNull(MillerText.resolve(null, " "))
        assertEquals(MillerText.FALLBACK, "bsb")
    }

    @Test
    fun exportSchemaRoundTrips() {
        val note = NoteRecord(
            bookId = 42,
            chapter = 1,
            verse = 37,
            acceptedGreek = "ὅτι οὐκ ἀδυνατήσει",
            englishTranslation = "For no word from God will ever fail.",
            notableVariants = "τοῦ θεοῦ \"from God\"",
            synoptic = "Genesis 18:14 LXX",
            narrative = "A line\nand another",
            updatedAt = 1_700_000_000_000,
        )
        val books = ExportPack.fromNotes(listOf(note), "Joshua Miller")
        val json = ExportPack.jsonBook(books.single())
        val parsed = ExportPack.parseBook(json)
        val verse = parsed.verses.single()
        assertEquals("Luke", parsed.book)
        assertEquals(42, parsed.bookId)
        assertEquals("Luke", verse.book)
        assertEquals(1, verse.chapter)
        assertEquals(37, verse.verse)
        assertEquals(note.acceptedGreek, verse.original)
        assertEquals(note.englishTranslation, verse.english)
        assertEquals(note.notableVariants, verse.variants)
        assertEquals(note.synoptic, verse.parallels)
        assertEquals("A line\nand another", verse.historicalSense)
        assertEquals("Joshua Miller", verse.author)
        assertEquals(note.updatedAt, verse.updatedAt)
        val files = ExportPack.files(books)
        assertTrue(files["README.md"]!!.contains("historicalSense"))
        assertTrue(files["LICENSE"]!!.contains("CC0 1.0"))
        assertTrue(files["CREDITS.md"]!!.contains("OpenBible.info"))
        assertTrue(files["CREDITS.md"]!!.contains("MorphGNT"))
        assertTrue(files.values.first { it.contains("\\id LUK") }.contains(note.englishTranslation))
        assertTrue(files["osis/MillerFamilyTranslation.xml"]!!.contains("Luke.1.37"))
        val unzipped = ExportPack.unzip(ExportPack.zip(files))
        val again = ExportPack.parseBook(unzipped.entries.first { it.key.endsWith(".json") }.value)
        assertEquals(verse, again.verses.single())
    }
}
