package com.millerfamily.bible.model

/** Chapter turns and cleaned-note import. No Android dependencies. */
object ChapterTurn {
    fun next(chapter: Int, chapters: Int): Int? = if (chapter < chapters) chapter + 1 else null

    fun previous(chapter: Int): Int? = if (chapter > 1) chapter - 1 else null

    /** A leftward swipe (negative drag) moves to the next chapter. */
    fun afterSwipe(chapter: Int, chapters: Int, drag: Float, threshold: Float = 80f): Int {
        val target = when {
            drag <= -threshold -> chapter + 1
            drag >= threshold -> chapter - 1
            else -> chapter
        }
        return target.coerceIn(1, chapters.coerceAtLeast(1))
    }
}

data class CleanImportPreview(
    val added: Int,
    val changed: Int,
    val unchanged: Int,
    val deleted: Int = 0,
) {
    val willWrite: Int get() = added + changed

    fun summary(): String = "Will update $willWrite verses, delete $deleted"
}

data class ChapterLine(
    val verse: Int,
    val text: String,
    val fallback: Boolean,
    val beyondKjv: Boolean,
)

data class NoteDeletePlan(
    val removeRow: Boolean,
    val kept: NoteRecord?,
    val clearMarks: Boolean,
)

object ChapterLines {
    fun assemble(
        scripture: List<Pair<Int, String>>,
        kjvVerses: Set<Int>,
        notes: List<NoteRecord>,
        miller: Boolean,
    ): List<ChapterLine> {
        val byVerse = notes.associateBy { it.verse }
        val lines = scripture.map { (verse, text) ->
            val resolved = if (miller) {
                MillerText.resolve(byVerse[verse]?.englishTranslation, text)
            } else {
                ResolvedVerse(text, fallback = false)
            }
            ChapterLine(
                verse = verse,
                text = resolved?.text ?: text,
                fallback = resolved?.fallback == true,
                beyondKjv = verse !in kjvVerses,
            )
        }.toMutableList()
        val seen = lines.map { it.verse }.toSet()
        notes.filter { it.verse !in seen && it.hasContent() }
            .sortedBy { it.verse }
            .forEach { note ->
                val text = note.englishTranslation.ifBlank {
                    note.acceptedGreek.ifBlank { "No English text is stored for this verse." }
                }
                lines += ChapterLine(note.verse, text, fallback = false, beyondKjv = note.verse !in kjvVerses)
            }
        return lines.sortedBy { it.verse }
    }
}

object NoteDelete {
    /**
     * A verse that exists in the KJV keeps freeform notes, highlights, and bookmarks.
     * A stray verse has no Bible text to hang those on, so the whole entry and its marks go.
     */
    fun plan(note: NoteRecord, inKjv: Boolean): NoteDeletePlan {
        if (!inKjv) return NoteDeletePlan(removeRow = true, kept = null, clearMarks = true)
        val kept = note.copy(
            acceptedGreek = "",
            englishTranslation = "",
            notableVariants = "",
            synoptic = "",
            narrative = "",
        )
        return if (kept.hasContent()) {
            NoteDeletePlan(removeRow = false, kept = kept, clearMarks = false)
        } else {
            NoteDeletePlan(removeRow = true, kept = null, clearMarks = false)
        }
    }
}

object CleanImport {
    fun booksFromExport(files: Map<String, String>): List<ExportBook> {
        return files
            .filter { (path, _) -> path.replace('\\', '/').substringAfterLast('/').let { name ->
                name.endsWith(".json") && (path.contains("json/") || path.endsWith(".json"))
            } }
            .toSortedMap()
            .values
            .map { ExportPack.parseBook(it) }
            .filter { it.verses.isNotEmpty() }
    }

    fun preview(existing: List<NoteRecord>, books: List<ExportBook>): CleanImportPreview {
        val have = existing.associateBy { Triple(it.bookId, it.chapter, it.verse) }
        var added = 0
        var changed = 0
        var unchanged = 0
        var deleted = 0
        books.forEach { book ->
            book.verses.forEach { verse ->
                val prior = have[Triple(book.bookId, verse.chapter, verse.verse)]
                when {
                    verse.delete -> if (prior != null) deleted++ else unchanged++
                    prior == null -> added++
                    sameFields(prior, verse) -> unchanged++
                    else -> changed++
                }
            }
        }
        return CleanImportPreview(added, changed, unchanged, deleted)
    }

    /** Writes the cleaned fields and keeps freeform notes and cross-reference lines already stored. */
    fun merge(existing: NoteRecord?, bookId: Int, verse: ExportVerse): NoteRecord {
        return NoteRecord(
            bookId = bookId,
            chapter = verse.chapter,
            verse = verse.verse,
            acceptedGreek = verse.original,
            englishTranslation = verse.english,
            notableVariants = verse.variants,
            synoptic = verse.parallels,
            narrative = verse.historicalSense,
            freeform = existing?.freeform.orEmpty(),
            crossRefs = existing?.crossRefs.orEmpty(),
            updatedAt = verse.updatedAt.takeIf { it > 0 } ?: (existing?.updatedAt ?: 0L),
        )
    }

    private fun sameFields(note: NoteRecord, verse: ExportVerse): Boolean {
        return note.acceptedGreek.trim() == verse.original.trim() &&
            note.englishTranslation.trim() == verse.english.trim() &&
            note.notableVariants.trim() == verse.variants.trim() &&
            note.synoptic.trim() == verse.parallels.trim() &&
            note.narrative.trim() == verse.historicalSense.trim()
    }
}

data class FreeformClear(
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val freeform: String,
)

data class FreeformCleanupPreview(
    val willClear: Int,
    val skippedEdited: Int,
    val missing: Int,
) {
    fun summary(): String =
        "Will clear $willClear freeform notes. $skippedEdited skipped because the text changed. $missing listed verses were not found."
}

/** Clears only leftover freeform text that still matches the cleanup file. */
object FreeformCleanup {
    const val FORMAT = "miller-family-bible-freeform-cleanup"

    fun parse(text: String): List<FreeformClear>? {
        val trimmed = text.trim().removePrefix("\uFEFF")
        if (!trimmed.startsWith("{") || !trimmed.contains("\"$FORMAT\"")) return null
        return ExportPack.parseCleanup(trimmed)
    }

    fun preview(existing: List<NoteRecord>, items: List<FreeformClear>): FreeformCleanupPreview {
        val have = existing.associateBy { Triple(it.bookId, it.chapter, it.verse) }
        var willClear = 0
        var skipped = 0
        var missing = 0
        items.forEach { item ->
            val note = have[Triple(item.bookId, item.chapter, item.verse)]
            when {
                note == null -> missing++
                note.freeform == item.freeform -> willClear++
                else -> skipped++
            }
        }
        return FreeformCleanupPreview(willClear, skipped, missing)
    }

    fun cleared(note: NoteRecord): NoteRecord = note.copy(freeform = "")
}
