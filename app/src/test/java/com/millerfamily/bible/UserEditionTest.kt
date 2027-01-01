package com.millerfamily.bible

import com.millerfamily.bible.model.ChapterWords
import com.millerfamily.bible.model.SharedNotesFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

class UserEditionTest {
    @Test
    fun chapterListWritesEveryChapterThroughPsalms() {
        assertEquals("Chapter One", ChapterWords.chapter(1))
        assertEquals("Chapter Two", ChapterWords.chapter(2))
        assertEquals("Chapter Twenty One", ChapterWords.chapter(21))
        assertEquals("Chapter One Hundred Fifty", ChapterWords.chapter(150))
        assertEquals("Verse One", ChapterWords.verse(1))
        assertEquals("Verse One Hundred Seventy Six", ChapterWords.verse(176))
    }

    @Test
    fun sharedNotesRoundTripAndStaySeparateFromBuiltInFields() {
        val json = SharedNotesFile.toJson(
            "Ruth",
            listOf(SharedNotesFile.Entry(1, 1, 1, "A note from Ruth.")),
        )
        val pack = SharedNotesFile.parse(json)!!
        assertEquals("Ruth", pack.author)
        assertEquals("A note from Ruth.", pack.notes.single().body)
        assertEquals(1, pack.notes.single().verse)
        assertFalse(json.contains("acceptedGreek"))
        assertFalse(json.contains("historicalSense"))
    }

    @Test
    fun bundledCollectionHasEveryVerseAndNoBlankStudyField() {
        val file = File("src/user/assets/builtin-notes.json.gz")
        assertTrue(file.isFile)
        val text = GZIPInputStream(file.inputStream()).bufferedReader().use { it.readText() }
        val verses = Regex(""""b":""").findAll(text).count()
        assertEquals(31102, verses)
        assertFalse(text.contains(""""o":"""""))
        assertFalse(text.contains(""""e":"""""))
        assertFalse(text.contains(""""a":"""""))
        assertFalse(text.contains(""""p":"""""))
        assertFalse(text.contains(""""h":"""""))
    }

    @Test
    fun builtInNotesHaveNoEditOrDeletePath() {
        val source = File("src/main/java/com/millerfamily/bible/data/BuiltinNotes.kt").readText()
        assertTrue(source.contains("Read-only"))
        assertFalse(source.contains("fun save"))
        assertFalse(source.contains("fun delete"))
        val sheet = File("src/main/java/com/millerfamily/bible/ui/VerseSheet.kt").readText()
        assertTrue(sheet.contains("Delete Your Notes and Shared Notes"))
        assertTrue(sheet.contains("Tap to add a note"))
        assertTrue(sheet.contains("Tap to edit"))
        assertFalse(sheet.contains("Add a note\""))
        assertFalse(sheet.contains("Edit your note"))
        assertTrue(sheet.contains("built-in study notes stay"))
        val release = File("src/main/java/com/millerfamily/bible/model/FamilyRelease.kt").readText()
        assertTrue(release.contains("!com.millerfamily.bible.BuildConfig.USER_EDITION && developerMode"))
    }
}
