package com.millerfamily.bible

import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.ImportMode
import com.millerfamily.bible.model.JumpTarget
import com.millerfamily.bible.model.NoteCodec
import com.millerfamily.bible.model.NoteMerger
import com.millerfamily.bible.model.NotePasteParser
import com.millerfamily.bible.model.NoteRecord
import com.millerfamily.bible.model.UserTextParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NotePasteParserTest {
    @Test
    fun chatPasteDetectsLuke37And38() {
        val parsed = NotePasteParser.parse(fixture("sample-luke-1-37-38-chat-paste.txt"))
        assertEquals(listOf(37, 38), parsed.notes.map { it.verse })
        assertTrue(parsed.notes.all { it.bookId == 42 && it.chapter == 1 })
        val v37 = parsed.notes[0]
        assertEquals("ὅτι οὐκ ἀδυνατήσει παρὰ τοῦ θεοῦ πᾶν ῥῆμα.", v37.acceptedGreek)
        assertEquals("\"For no word from God will be impossible.\"", v37.englishTranslation)
        assertTrue(v37.notableVariants.startsWith("the critical text has the genitive τοῦ θεοῦ"))
        assertTrue(v37.notableVariants.contains("א*"))
        assertTrue(v37.notableVariants.contains("τῷ θεῷ"))
        assertTrue(v37.synoptic.contains("unique to Luke"))
        assertTrue(v37.narrative.contains("Elizabeth"))
        assertTrue(v37.narrative.contains("Genesis 18:14"))
        assertEquals(listOf("Genesis 18:14 LXX"), v37.crossRefs)
        val v38 = parsed.notes[1]
        assertTrue(v38.acceptedGreek.contains("Μαριάμ"))
        assertTrue(v38.acceptedGreek.contains("δούλη"))
        assertTrue(v38.synoptic.contains("Joseph"))
        assertEquals(listOf("Luke 1:37"), v38.crossRefs)
        assertFalse(parsed.notes.any { it.bookId == 1 })
    }

    @Test
    fun markdownRoundTripKeepsEverySection() {
        val original = NotePasteParser.parse(fixture("sample-luke-1.md")).notes
        assertEquals(2, original.size)
        val records = original.map {
            NoteRecord(
                bookId = it.bookId,
                chapter = it.chapter,
                verse = it.verse,
                acceptedGreek = it.acceptedGreek,
                englishTranslation = it.englishTranslation,
                notableVariants = it.notableVariants,
                synoptic = it.synoptic,
                narrative = it.narrative,
                freeform = it.freeform,
                crossRefs = it.crossRefs,
            )
        }
        val again = NoteCodec.parseBackup(NoteCodec.toMarkdown(records)).notes
        assertEquals(original.map { it.acceptedGreek }, again.map { it.acceptedGreek })
        assertEquals(original.map { it.notableVariants }, again.map { it.notableVariants })
        assertEquals(original.map { it.crossRefs }, again.map { it.crossRefs })
        val fromJson = NoteCodec.parseBackup(NoteCodec.toJson(records)).notes
        assertEquals(original.map { it.narrative }, fromJson.map { it.narrative })
        assertEquals(original.map { it.englishTranslation }, fromJson.map { it.englishTranslation })
        assertEquals(listOf("Genesis 18:14 LXX"), fromJson[0].crossRefs)
    }

    @Test
    fun boldHeadingsAndInlineReferenceStayInPlace() {
        val text = """
            **Luke 1:37**

            **Notable variants**
            the genitive stands.

            First-century narrative sense
            It echoes Genesis 18:14 LXX about Sarah.
        """.trimIndent()
        val notes = NotePasteParser.parse(text).notes
        assertEquals(1, notes.size)
        assertEquals("the genitive stands.", notes[0].notableVariants)
        assertTrue(notes[0].narrative.contains("Genesis 18:14"))
        assertTrue(notes[0].crossRefs.isEmpty())
        val inline = Books.scanLinks(notes[0].narrative)
        assertEquals(1, inline.size)
        assertEquals(1, inline[0].ref.bookId)
        assertEquals(18, inline[0].ref.chapter)
        assertEquals(14, inline[0].ref.verse)
        assertTrue(inline[0].ref.lxx)
    }

    @Test
    fun genesisProductionPasteImportsTenVerses() {
        val parsed = NotePasteParser.parse(fixture("genesis-1-1-10-chat.txt"))
        assertEquals((1..10).toList(), parsed.notes.map { it.verse })
        assertTrue(parsed.notes.all { it.bookId == 1 && it.chapter == 1 && it.endVerse == null })
        val separators = listOf("───", "---", "\u2500")
        parsed.notes.forEach { note ->
            assertTrue(note.acceptedGreek.any { it in '\u0590'..'\u05FF' })
            assertTrue(note.englishTranslation.isNotBlank())
            assertTrue(note.notableVariants.isNotBlank())
            assertTrue(note.synoptic.isNotBlank())
            assertTrue(note.narrative.isNotBlank())
            val blob = listOf(
                note.acceptedGreek,
                note.englishTranslation,
                note.notableVariants,
                note.synoptic,
                note.narrative,
                note.freeform,
            ).joinToString("\n")
            separators.forEach { mark -> assertFalse(blob.contains(mark)) }
        }
        val first = parsed.notes.first()
        assertTrue(first.acceptedGreek.startsWith("ב"))
        assertTrue(first.englishTranslation.startsWith("In the beginning"))
        assertTrue(first.notableVariants.contains("4QGen^b"))
        assertTrue(first.notableVariants.contains("Masoretic Text"))
        assertTrue(Books.scanLinks(first.notableVariants).isEmpty())
        val links = Books.scanLinks(first.synoptic)
        fun has(book: Int, chapter: Int, verse: Int, end: Int? = null) =
            links.any { it.ref.bookId == book && it.ref.chapter == chapter && it.ref.verse == verse && it.ref.endVerse == end }
        assertTrue(has(43, 1, 1, 3))
        assertTrue(has(58, 11, 3))
        assertTrue(has(51, 1, 16))
        assertTrue(has(47, 4, 6))
        assertTrue(has(62, 1, 5))
        assertTrue(has(61, 3, 5))
        assertEquals(10, parsed.notes.size)
    }

    @Test
    fun gluedGrokCopyImportsGenesis11Through20() {
        val parsed = NotePasteParser.parse(fixture("genesis-1-11-20-glued.txt"))
        assertEquals((11..20).toList(), parsed.notes.map { it.verse })
        assertTrue(parsed.notes.all { it.bookId == 1 && it.chapter == 1 && it.endVerse == null })
        parsed.notes.forEach { note ->
            assertTrue("v${note.verse} hebrew", note.acceptedGreek.any { it in '\u0590'..'\u05FF' })
            assertTrue(note.englishTranslation.isNotBlank())
            assertTrue(note.notableVariants.isNotBlank())
            assertTrue(note.synoptic.isNotBlank())
            assertTrue(note.narrative.isNotBlank())
            assertFalse(note.narrative.contains("Genesis 1:${note.verse + 1}"))
            assertFalse(note.acceptedGreek.contains("Genesis 1:"))
        }
        val first = parsed.notes.first()
        assertTrue(first.narrative.endsWith("divine speech."))
        assertFalse(first.narrative.contains("1:11"))
        assertFalse(first.englishTranslation.contains("1:11–20") || first.narrative.contains("1:11–20"))
        val parallelLinks = Books.scanLinks(first.synoptic)
        assertTrue(parallelLinks.any { it.ref.chapter == 1 && it.ref.verse == 29 && it.ref.endVerse == 30 })
        val dayFour = parsed.notes.first { it.verse == 14 }
        assertTrue(Books.scanLinks(dayFour.synoptic).any { it.ref.verse == 4 && it.ref.chapter == 1 })
        val lights = parsed.notes.first { it.verse == 16 }
        val lightLinks = Books.scanLinks(lights.synoptic)
        assertTrue(lightLinks.any { it.ref.bookId == 19 && it.ref.chapter == 104 && it.ref.verse == 19 })
        assertTrue(lightLinks.any { it.ref.bookId == 40 && it.ref.chapter == 24 && it.ref.verse == 29 })
        assertEquals(10, parsed.notes.size)
    }

    @Test
    fun chatCopyArtifactsStillFindTheVerse() {
        val body = "\nAccepted original-language text: בראשית\nEnglish translation: In the beginning.\nNotable textual variants: Stable.\nParallels: John 1:1–3 (\"In the beginning was the Word...\"). 2 Corinthians 4:6 (\"light\"). 1 John 1:5 (\"God is light\"). 2 Peter 3:5 (\"by the word\").\nOriginal narrative / historical sense: God creates.\n"
        fun versesOf(text: String) = NotePasteParser.parse(text).notes.map { it.verse }
        assertEquals(listOf(11), versesOf("**Genesis 1:11**$body"))
        assertEquals(listOf(11), versesOf("### Genesis 1:11$body"))
        assertEquals(listOf(11), versesOf("Genesis\u00A01:11$body"))
        assertEquals(listOf(11), versesOf("Genesis\u200B1:11$body"))
        assertEquals(listOf(11), versesOf("Genesis 1:11$body".replace("\n", "\r\n")))
        assertEquals(listOf(11), versesOf("Genesis 1:11:$body"))
        assertEquals(listOf(11), versesOf("Genesis 1:11 —$body"))
        assertEquals(listOf(11), versesOf("• Genesis 1:11$body"))
        assertEquals(listOf(11), versesOf("- Genesis 1:11$body"))
        assertEquals(listOf(11), versesOf("“Genesis 1:11”$body"))
        val batch = NotePasteParser.parse(
            "Here are Genesis 1:11–20:\n\nGenesis 1:11$body\n───\n\nGenesis 1:12$body\nLet me know if you want the next ten.\n",
        )
        assertEquals(listOf(11, 12), batch.notes.map { it.verse })
        val last = batch.notes.last()
        val stored = listOf(last.acceptedGreek, last.englishTranslation, last.notableVariants, last.synoptic, last.narrative, last.freeform).joinToString("\n")
        assertFalse(stored.contains("Let me know"))
        assertFalse(stored.contains("Here are"))
        assertFalse(stored.contains("───"))
        val links = Books.scanLinks(batch.notes.first().synoptic)
        assertTrue(links.any { it.ref.bookId == 43 && it.ref.verse == 1 && it.ref.endVerse == 3 })
        assertTrue(links.any { it.ref.bookId == 47 && it.ref.chapter == 4 && it.ref.verse == 6 })
        assertTrue(links.any { it.ref.bookId == 62 && it.ref.verse == 5 })
        assertTrue(links.any { it.ref.bookId == 61 && it.ref.chapter == 3 && it.ref.verse == 5 })
        assertTrue(Books.scanLinks("4QGen^b, 4QGen^g and the Masoretic Text").isEmpty())
        val empty = NotePasteParser.parse("")
        assertTrue(empty.notes.isEmpty())
        assertTrue(empty.warnings.any { it.contains("Nothing was read") })
    }

    @Test
    fun referencesInProseBecomeLinks() {
        val text = "See Matt 1:20, 24 and Mk 1:1. Gen 1:1 LXX. Luke 1:26–38. 1 Cor 13:4. Genesis 18:14 Hebrew Masoretic."
        val links = Books.scanLinks(text)
        val matt20 = links.first { it.ref.bookId == 40 && it.ref.verse == 20 }
        val matt24 = links.first { it.ref.bookId == 40 && it.ref.verse == 24 && it.ref.endVerse == null }
        assertEquals(1, matt20.ref.chapter)
        assertEquals(1, matt24.ref.chapter)
        assertTrue(text.substring(matt24.start, matt24.end).contains("24"))
        val mark = links.first { it.ref.bookId == 41 }
        assertEquals(1, mark.ref.verse)
        val gen = links.first { it.ref.bookId == 1 && it.ref.verse == 1 }
        assertTrue(gen.ref.asksForLxx())
        assertEquals("LXX", gen.ref.versionName)
        val range = links.first { it.ref.bookId == 42 && it.ref.verse == 26 }
        assertEquals(38, range.ref.endVerse)
        assertTrue(text.substring(range.start, range.end).contains("26"))
        val cor = links.first { it.ref.bookId == 46 }
        assertEquals(13, cor.ref.chapter)
        assertEquals(4, cor.ref.verse)
        val hebrew = links.first { it.ref.bookId == 1 && it.ref.verse == 14 }
        assertTrue(hebrew.ref.asksForHebrew())
        assertEquals("Hebrew", hebrew.ref.versionName)
        val hyphen = Books.scanLinks("Luke 1:26-38").single()
        assertEquals(26, hyphen.ref.verse)
        assertEquals(38, hyphen.ref.endVerse)
        val sweteLine = "Gen 18:14 Swete is useful"
        val named = Books.scanLinks(sweteLine, listOf("Swete")).single()
        assertEquals("Swete", named.ref.versionName)
        assertFalse(sweteLine.substring(named.start, named.end).contains("useful"))
    }

    @Test
    fun userTextImportFormats() {
        val lines = UserTextParser.parse(
            """
            Gen 18:14 μὴ ἀδυνατεῖ παρὰ τῷ θεῷ ῥῆμα
            Luke 1:37 ὅτι οὐκ ἀδυνατήσει παρὰ τοῦ θεοῦ πᾶν ῥῆμα.
            continued on the next line
            """.trimIndent(),
        )
        assertEquals(2, lines.verses.size)
        assertEquals(1, lines.verses[0].bookId)
        assertEquals(18, lines.verses[0].chapter)
        assertEquals(14, lines.verses[0].verse)
        assertTrue(lines.verses[0].text.contains("ἀδυνατεῖ"))
        assertTrue(lines.verses[1].text.contains("continued on the next line"))
        val csv = UserTextParser.parse("reference,text\nGen 18:14,\"μὴ ἀδυνατεῖ\"\n")
        assertEquals("μὴ ἀδυνατεῖ", csv.verses.single().text)
        val json = UserTextParser.parse(
            """{"name":"LXX","verses":[{"reference":"Gen 18:14","text":"μὴ ἀδυνατεῖ"}]}""",
        )
        assertEquals("LXX", json.suggestedName)
        assertEquals(14, json.verses.single().verse)
    }

    @Test
    fun mergeKeepsSectionsThePasteDidNotInclude() {
        val existing = NoteRecord(
            bookId = 42,
            chapter = 1,
            verse = 37,
            notableVariants = "keep this variant note",
            freeform = "handwritten margin",
            crossRefs = listOf("Romans 4:21"),
        )
        val incoming = NotePasteParser.parse(
            """
            ## Luke 1:37

            ### First-century narrative sense
            Gabriel is still speaking.
            """.trimIndent(),
        ).notes.single()
        val merged = NoteMerger.apply(existing, incoming, ImportMode.MERGE, now = 1L)
        assertEquals("keep this variant note", merged.notableVariants)
        assertEquals("handwritten margin", merged.freeform)
        assertEquals("Gabriel is still speaking.", merged.narrative)
        assertEquals(listOf("Romans 4:21"), merged.crossRefs)
        val replaced = NoteMerger.apply(existing, incoming, ImportMode.REPLACE, now = 2L)
        assertEquals("", replaced.notableVariants)
        assertEquals("", replaced.freeform)
        assertEquals("Gabriel is still speaking.", replaced.narrative)
    }

    @Test
    fun gluedChatCopyImportsNumbers20WithoutManualCleanup() {
        val notes = NotePasteParser.parse(fixture("numbers-20-glued-chat.txt")).notes
        assertEquals(listOf(2, 3, 4, 7, 11), notes.map { it.verse })
        assertTrue(notes.all { it.bookId == 4 && it.chapter == 20 })
        val v2 = notes.first { it.verse == 2 }
        assertTrue(v2.acceptedGreek.endsWith("׃"))
        assertFalse(v2.acceptedGreek.contains("English translation"))
        assertEquals(
            "Now there was no water for the congregation. And they assembled themselves together against Moses and against Aaron.",
            v2.englishTranslation,
        )
        assertEquals(
            "Text is stable. No significant early variants affect wording or sense.",
            v2.notableVariants,
        )
        val v7 = notes.first { it.verse == 7 }
        assertEquals("YHWH speaks to Moses concerning the provision of water.", v7.synoptic)
        assertTrue(v7.acceptedGreek.endsWith("׃"))
        assertFalse(v7.acceptedGreek.contains("English"))
        assertTrue(notes.all { it.acceptedGreek.any { ch -> ch in '\u0590'..'\u05FF' } })
        assertTrue(notes.all { it.englishTranslation.isNotBlank() && it.notableVariants.isNotBlank() && it.synoptic.isNotBlank() && it.narrative.isNotBlank() })
    }

    @Test
    fun referencesJump() {
        val luke = Books.parseJump("Luke 1:37") as JumpTarget.Verse
        assertEquals(42, luke.ref.bookId)
        assertEquals(1, luke.ref.chapter)
        assertEquals(37, luke.ref.verse)
        val abbr = Books.parseJump("lk 1:37") as JumpTarget.Verse
        assertEquals(37, abbr.ref.verse)
        val cor = Books.parseJump("1 Cor 13:4") as JumpTarget.Verse
        assertEquals(46, cor.ref.bookId)
        assertEquals(13, cor.ref.chapter)
        assertEquals(4, cor.ref.verse)
        val song = Books.parseJump("Song of Solomon 2:1") as JumpTarget.Verse
        assertEquals(22, song.ref.bookId)
        val psalm = Books.parseJump("Ps 23") as JumpTarget.Chapter
        assertEquals(19, psalm.bookId)
        assertEquals(23, psalm.chapter)
        val jude = Books.parseJump("Jude 5") as JumpTarget.Verse
        assertEquals(65, jude.ref.bookId)
        assertEquals(1, jude.ref.chapter)
        assertEquals(5, jude.ref.verse)
        val lxx = Books.parseJump("Genesis 18:14 LXX") as JumpTarget.Verse
        assertTrue(lxx.ref.lxx)
        assertEquals(18, lxx.ref.chapter)
        assertNull(Books.parseJump("not a reference"))
    }

    private fun fixture(name: String): String {
        val candidates = listOf(
            File("src/test/resources/$name"),
            File("../docs/$name"),
            File("docs/$name"),
        )
        val file = candidates.firstOrNull { it.exists() } ?: error("Missing fixture $name in ${File(".").absolutePath}")
        return file.readText()
    }
}
