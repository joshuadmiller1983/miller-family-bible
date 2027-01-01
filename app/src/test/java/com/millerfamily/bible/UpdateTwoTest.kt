package com.millerfamily.bible

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

class UpdateTwoTest {
    @Test
    fun bundledNotesAreTheUpdatedCorpus() {
        val file = File("src/user/assets/builtin-notes.json.gz")
        if (!file.isFile) return
        val text = GZIPInputStream(file.inputStream()).bufferedReader().use { it.readText() }
        assertEquals(31102, Regex(""""b":""").findAll(text).count())
        assertTrue(text.contains("YHWH"))
        assertFalse(text.contains("LORD"))
        assertTrue(text.contains("Sheol") || text.contains("Gehenna"))
    }

    @Test
    fun referencesAndGuidedStudiesAreBundled() {
        val references = listOf(
            "words-of-christ.json",
            "spiritual-beings.json",
            "spiritual-realms.json",
            "festivals.json",
            "gospel-timeline.json",
            "words-of-christ-timeline-links.json",
        )
        references.forEach { name ->
            assertTrue(name, File("src/main/assets/references/$name").isFile)
        }
        val studies = File("src/main/assets/studies/guided-studies.json").readText()
        assertTrue(studies.contains("The God Who Comes Looking"))
        assertTrue(studies.contains("The Gift We Keep Trying to Own"))
        assertTrue(studies.contains("God and the Nations"))
        assertTrue(studies.contains("dynamic-reference"))
        val credits = File("src/main/java/com/millerfamily/bible/model/FamilyRelease.kt").readText()
        assertTrue(credits.contains("fresh translation in their own native language"))
        assertTrue(credits.contains("Verified contributions will be added to the app"))
    }

    @Test
    fun referencePagesCollapseSectionsAndMoreOpensReference() {
        val reference = File("src/main/java/com/millerfamily/bible/ui/ReferenceScreens.kt").readText()
        assertTrue(reference.contains("sectionsOpen"))
        assertTrue(reference.contains("Modifier.weight(1f)"))
        assertFalse(reference.contains("sections.forEach { title ->\n                FilterChip(selected = section == title, onClick = {\n                    section = title\n                    scope.launch { listState.animateScrollToItem"))
        val more = File("src/main/java/com/millerfamily/bible/ui/StudyScreens.kt").readText()
        val header = more.indexOf("ScreenHeader(\"Settings\")")
        val referenceButton = more.indexOf("nav.navigate(\"reference\")")
        val reading = more.indexOf("Text(\"Reading\"")
        assertTrue(header >= 0 && referenceButton > header && referenceButton < reading)
        assertTrue(more.contains("Text(\"Reference\", style = MaterialTheme.typography.titleLarge)"))
    }
}
