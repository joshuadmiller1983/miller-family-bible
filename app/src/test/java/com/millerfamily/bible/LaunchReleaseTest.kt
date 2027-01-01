package com.millerfamily.bible

import com.millerfamily.bible.model.LaunchCopy
import com.millerfamily.bible.model.PlanShare
import com.millerfamily.bible.model.SpeechChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LaunchReleaseTest {
    @Test
    fun googleEngineIsPreferredAndMaleOfflineVoiceWins() {
        assertEquals(
            listOf(SpeechChoice.GOOGLE, SpeechChoice.SAMSUNG),
            SpeechChoice.engineOrder(listOf(SpeechChoice.SAMSUNG, SpeechChoice.GOOGLE)),
        )
        val voices = listOf(
            SpeechChoice.VoiceOption("he-female", "he", true, "female"),
            SpeechChoice.VoiceOption("he-male", "iw", true, "male"),
            SpeechChoice.VoiceOption("he-net", "he", false, "male"),
        )
        assertEquals("he-male", SpeechChoice.pickVoice(voices, "he", "male")?.name)
        assertEquals("he-female", SpeechChoice.pickVoice(voices, "he", "female")?.name)
        assertEquals("Hebrew", SpeechChoice.languageName(SpeechChoice.languageCode(true, "OT")))
        assertEquals("Greek", SpeechChoice.languageName(SpeechChoice.languageCode(true, "NT")))
    }

    @Test
    fun planFileRoundTrips() {
        val pack = PlanShare.Pack("Advent", "Rev. Miller", listOf(PlanShare.Day("Session 1", listOf("Luke 1:37-38"))))
        val parsed = PlanShare.parse(PlanShare.toJson(pack))!!
        assertEquals("Advent", parsed.name)
        assertEquals("Rev. Miller", parsed.creator)
        assertEquals("Luke 1:37-38", parsed.days.single().passages.single())
    }

    @Test
    fun launchCopyAndManifestMatchTheRelease() {
        val about = File("src/main/java/com/millerfamily/bible/ui/StudyScreens.kt").readText()
        assertTrue(about.contains("LaunchCopy.FULL"))
        assertTrue(LaunchCopy.FULL.contains("Launch supported by Sarah's Smile of Illinois."))
        assertEquals("Read. Study. Discover.", LaunchCopy.SHORT)
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.intent.action.TTS_SERVICE"))
        assertTrue(manifest.contains("com.google.android.tts"))
        assertTrue(manifest.contains("com.samsung.SMT"))
        assertFalse(manifest.contains("android.permission.INTERNET"))
        val home = File("src/main/java/com/millerfamily/bible/ui/HomeScreens.kt").readText()
        val more = File("src/main/java/com/millerfamily/bible/ui/StudyScreens.kt").readText()
        assertFalse(home.contains("Morning verse of the day"))
        assertFalse(more.contains("Morning verse of the day"))
        assertTrue(home.contains("Settings") || more.contains("Settings"))
        assertTrue(more.contains("Shared Notes"))
        val reader = File("src/main/java/com/millerfamily/bible/ui/ReadScreens.kt").readText()
        assertFalse(reader.contains("Has family notes"))
        assertTrue(reader.contains("Jump to a reference"))
        val sheet = File("src/main/java/com/millerfamily/bible/ui/VerseSheet.kt").readText()
        assertTrue(sheet.contains("Compare two texts"))
        assertTrue(sheet.contains("Text(\"Highlight\")"))
        assertTrue(sheet.contains("Text(\"Play\")"))
    }
}
