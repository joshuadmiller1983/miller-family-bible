package com.millerfamily.bible.data

import android.content.Context
import com.millerfamily.bible.model.NoteRecord
import org.json.JSONArray

/**
 * Read-only study notes bundled with the user edition.
 * There is no save or delete path.
 */
class BuiltinNotes(private val context: Context) {
    private var byVerse: Map<Long, NoteRecord> = emptyMap()
    var count: Int = 0
        private set

    fun open() {
        if (count > 0) return
        val text = context.assets.open("builtin-notes.json").bufferedReader().use { it.readText() }
        val array = JSONArray(text)
        val loaded = HashMap<Long, NoteRecord>(array.length())
        for (i in 0 until array.length()) {
            val row = array.getJSONObject(i)
            val note = NoteRecord(
                bookId = row.getInt("b"),
                chapter = row.getInt("c"),
                verse = row.getInt("v"),
                acceptedGreek = row.getString("o"),
                englishTranslation = row.getString("e"),
                notableVariants = row.getString("a"),
                synoptic = row.getString("p"),
                narrative = row.getString("h"),
            )
            loaded[key(note.bookId, note.chapter, note.verse)] = note
        }
        byVerse = loaded
        count = loaded.size
    }

    fun get(bookId: Int, chapter: Int, verse: Int): NoteRecord? = byVerse[key(bookId, chapter, verse)]

    fun chapter(bookId: Int, chapter: Int): List<NoteRecord> =
        byVerse.values.filter { it.bookId == bookId && it.chapter == chapter }.sortedBy { it.verse }

    fun englishForChapter(bookId: Int, chapter: Int): Map<Int, String> =
        chapter(bookId, chapter).filter { it.englishTranslation.isNotBlank() }.associate { it.verse to it.englishTranslation }

    fun versesWithNotes(bookId: Int, chapter: Int): Set<Int> =
        chapter(bookId, chapter).filter { it.hasContent() }.map { it.verse }.toSet()

    fun searchEnglish(query: String, limit: Int = 30): List<NoteRecord> {
        if (query.isBlank()) return emptyList()
        return byVerse.values.asSequence()
            .filter { it.englishTranslation.contains(query, ignoreCase = true) }
            .sortedWith(compareBy({ it.bookId }, { it.chapter }, { it.verse }))
            .take(limit)
            .toList()
    }

    private fun key(bookId: Int, chapter: Int, verse: Int): Long =
        bookId.toLong() * 1_000_000L + chapter.toLong() * 1_000L + verse.toLong()
}
