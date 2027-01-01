package com.millerfamily.bible

import com.millerfamily.bible.model.PlaybackStop
import com.millerfamily.bible.model.VerseDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerseDisplayTest {
    @Test
    fun sermonAndStudyScreensUseMillerEnglishWhenTheTranslationIsMiller() {
        assertEquals(
            "God brings the heavens and the earth into existence.",
            VerseDisplay.text("mft", "God brings the heavens and the earth into existence.", "In the beginning God created."),
        )
        assertEquals(
            "In the beginning God created.",
            VerseDisplay.text("mft", "", "In the beginning God created."),
        )
        assertEquals("King James wording.", VerseDisplay.text("kjv", "Miller wording.", "King James wording."))
        assertTrue(VerseDisplay.sermonChoices("mft").containsAll(listOf("bsb", "web", "kjv")))
        assertTrue(VerseDisplay.sermonChoices("bsb").contains("mft"))
        assertTrue("mft" !in VerseDisplay.sermonChoices("mft"))
    }

    @Test
    fun stopStaysReachableWhileAnythingIsBeingReadAloud() {
        assertTrue(PlaybackStop.visible(reading = true, originalSpeaking = false))
        assertTrue(PlaybackStop.visible(reading = false, originalSpeaking = true))
        assertFalse(PlaybackStop.visible(reading = false, originalSpeaking = false))
    }
}
