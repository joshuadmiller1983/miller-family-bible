package com.millerfamily.bible.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.ImportMode
import com.millerfamily.bible.model.NoteCodec
import com.millerfamily.bible.model.NoteMerger
import com.millerfamily.bible.model.NoteRecord
import com.millerfamily.bible.model.ParsedNote
import com.millerfamily.bible.model.ParsedUserVerse
import com.millerfamily.bible.model.SermonPassage
import com.millerfamily.bible.model.SharedNote
import com.millerfamily.bible.model.StudyMerge
import com.millerfamily.bible.model.StudyPackage
import java.io.File
import java.io.FileOutputStream
import java.text.Normalizer

data class VerseText(val verse: Int, val text: String)

data class OriginalText(val lang: String, val text: String, val apparatus: String?)

data class SearchHit(
    val kind: String,
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val text: String,
    val userVersion: String? = null,
)

data class StoredUserVerse(val version: String, val text: String)

data class UserVersionSummary(val name: String, val verses: Int)

class ScriptureRepository(private val context: Context) {
    private val lock = Any()
    private var database: SQLiteDatabase? = null

    fun open() {
        synchronized(lock) {
            if (database?.isOpen == true) return
            val file = context.getDatabasePath("scripture.db")
            val versionFile = File(file.parentFile, "scripture.version")
            val assetVersion = context.assets.open("scripture.version").bufferedReader().use { it.readText().trim() }
            val installed = if (versionFile.exists()) versionFile.readText().trim() else ""
            if (!file.exists() || installed != assetVersion) {
                file.parentFile?.mkdirs()
                context.assets.open("scripture.db").use { input ->
                    FileOutputStream(file).use { output -> input.copyTo(output) }
                }
                versionFile.writeText(assetVersion)
            }
            database = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        }
    }

    private fun db(): SQLiteDatabase {
        open()
        return database ?: error("Scripture database is not open")
    }

    fun chapter(translation: String, bookId: Int, chapter: Int): List<VerseText> {
        val out = mutableListOf<VerseText>()
        db().rawQuery(
            "SELECT verse, text FROM verses WHERE translation=? AND book=? AND chapter=? ORDER BY verse",
            arrayOf(translation, bookId.toString(), chapter.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) out += VerseText(cursor.getInt(0), cursor.getString(1))
        }
        return out
    }

    fun verse(translation: String, bookId: Int, chapter: Int, verse: Int): String? {
        db().rawQuery(
            "SELECT text FROM verses WHERE translation=? AND book=? AND chapter=? AND verse=?",
            arrayOf(translation, bookId.toString(), chapter.toString(), verse.toString()),
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    fun chapterOriginal(lang: String, bookId: Int, chapter: Int): Map<Int, String> {
        val out = linkedMapOf<Int, String>()
        db().rawQuery(
            "SELECT verse, text FROM originals WHERE lang=? AND book=? AND chapter=? ORDER BY verse",
            arrayOf(lang, bookId.toString(), chapter.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) out[cursor.getInt(0)] = cursor.getString(1)
        }
        return out
    }

    fun original(lang: String, bookId: Int, chapter: Int, verse: Int): OriginalText? {
        db().rawQuery(
            "SELECT text, apparatus FROM originals WHERE lang=? AND book=? AND chapter=? AND verse=?",
            arrayOf(lang, bookId.toString(), chapter.toString(), verse.toString()),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            val apparatus = cursor.getString(1)
            return OriginalText(lang, cursor.getString(0), apparatus?.takeIf { it.isNotBlank() })
        }
    }

    fun search(raw: String): List<SearchHit> {
        val match = toFts(raw) ?: return emptyList()
        val hits = mutableListOf<SearchHit>()
        val sqlEnglish = """
            SELECT v.translation, v.book, v.chapter, v.verse, v.text
            FROM verses_fts JOIN verses v ON v.id = verses_fts.rowid
            WHERE verses_fts MATCH ?
            ORDER BY rank
            LIMIT 30
        """.trimIndent()
        val sqlOriginal = """
            SELECT o.lang, o.book, o.chapter, o.verse, o.text
            FROM originals_fts JOIN originals o ON o.id = originals_fts.rowid
            WHERE originals_fts MATCH ?
            ORDER BY rank
            LIMIT 20
        """.trimIndent()
        try {
            db().rawQuery(sqlEnglish, arrayOf(match)).use { cursor ->
                while (cursor.moveToNext()) {
                    hits += SearchHit(
                        cursor.getString(0).uppercase(),
                        cursor.getInt(1),
                        cursor.getInt(2),
                        cursor.getInt(3),
                        cursor.getString(4),
                    )
                }
            }
            db().rawQuery(sqlOriginal, arrayOf(match)).use { cursor ->
                while (cursor.moveToNext()) {
                    val lang = when (cursor.getString(0)) {
                        "grc" -> "Greek"
                        "heb" -> "Hebrew"
                        "lxx" -> "LXX"
                        else -> cursor.getString(0)
                    }
                    hits += SearchHit(lang, cursor.getInt(1), cursor.getInt(2), cursor.getInt(3), cursor.getString(4))
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return hits
    }

    private fun toFts(raw: String): String? {
        val folded = fold(raw)
        val tokens = folded.split(Regex("\\s+"))
            .map { token -> token.filter { it.isLetterOrDigit() } }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        return tokens.mapIndexed { index, token ->
            if (index == tokens.lastIndex) "\"$token\"*" else "\"$token\""
        }.joinToString(" ")
    }

    private fun fold(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return buildString(decomposed.length) {
            decomposed.forEach { ch ->
                val type = Character.getType(ch)
                if (type != Character.NON_SPACING_MARK.toInt() && type != Character.COMBINING_SPACING_MARK.toInt()) {
                    append(ch.lowercaseChar())
                }
            }
        }
    }
}

class NotesRepository(context: Context) {
    private val helper = NotesDbHelper(context.applicationContext)

    fun get(bookId: Int, chapter: Int, verse: Int): NoteRecord? {
        helper.readableDatabase.rawQuery(
            "SELECT accepted_greek, english_translation, notable_variants, synoptic, narrative, freeform, cross_refs, updated_at FROM notes WHERE book=? AND chapter=? AND verse=?",
            arrayOf(bookId.toString(), chapter.toString(), verse.toString()),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return cursor.toNote(bookId, chapter, verse)
        }
    }

    fun chapterRecords(bookId: Int, chapter: Int): List<NoteRecord> {
        val out = mutableListOf<NoteRecord>()
        helper.readableDatabase.rawQuery(
            "SELECT verse, accepted_greek, english_translation, notable_variants, synoptic, narrative, freeform, cross_refs, updated_at FROM notes WHERE book=? AND chapter=? ORDER BY verse",
            arrayOf(bookId.toString(), chapter.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) out += cursor.toNote(bookId, chapter, cursor.getInt(0), offset = 1)
        }
        return out
    }

    fun englishForChapter(bookId: Int, chapter: Int): Map<Int, String> {
        val out = linkedMapOf<Int, String>()
        helper.readableDatabase.rawQuery(
            "SELECT verse, english_translation FROM notes WHERE book=? AND chapter=? AND english_translation != ''",
            arrayOf(bookId.toString(), chapter.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) out[cursor.getInt(0)] = cursor.getString(1)
        }
        return out
    }

    fun versesWithNotes(bookId: Int, chapter: Int): Set<Int> {
        val out = mutableSetOf<Int>()
        helper.readableDatabase.rawQuery(
            "SELECT verse FROM notes WHERE book=? AND chapter=?",
            arrayOf(bookId.toString(), chapter.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) out += cursor.getInt(0)
        }
        return out
    }

    fun all(): List<NoteRecord> {
        val out = mutableListOf<NoteRecord>()
        helper.readableDatabase.rawQuery(
            "SELECT book, chapter, verse, accepted_greek, english_translation, notable_variants, synoptic, narrative, freeform, cross_refs, updated_at FROM notes ORDER BY book, chapter, verse",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += cursor.toNote(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2), offset = 3)
            }
        }
        return out
    }

    fun count(): Int {
        helper.readableDatabase.rawQuery("SELECT COUNT(*) FROM notes", null).use { cursor ->
            cursor.moveToFirst()
            return cursor.getInt(0)
        }
    }

    fun save(record: NoteRecord) {
        if (!record.hasContent()) {
            delete(record.bookId, record.chapter, record.verse)
            return
        }
        val values = ContentValues().apply {
            put("book", record.bookId)
            put("chapter", record.chapter)
            put("verse", record.verse)
            put("accepted_greek", record.acceptedGreek)
            put("english_translation", record.englishTranslation)
            put("notable_variants", record.notableVariants)
            put("synoptic", record.synoptic)
            put("narrative", record.narrative)
            put("freeform", record.freeform)
            put("cross_refs", record.crossRefs.joinToString("\n"))
            put("updated_at", record.updatedAt)
        }
        helper.writableDatabase.insertWithOnConflict("notes", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun delete(bookId: Int, chapter: Int, verse: Int) {
        helper.writableDatabase.delete(
            "notes",
            "book=? AND chapter=? AND verse=?",
            arrayOf(bookId.toString(), chapter.toString(), verse.toString()),
        )
    }

    fun importNotes(notes: List<ParsedNote>, mode: ImportMode, expandRanges: Boolean): Int {
        val db = helper.writableDatabase
        var saved = 0
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            notes.forEach { incoming ->
                val end = if (expandRanges) incoming.endVerse ?: incoming.verse else incoming.verse
                val last = end.coerceAtLeast(incoming.verse).coerceAtMost(incoming.verse + 200)
                for (verse in incoming.verse..last) {
                    val existing = get(incoming.bookId, incoming.chapter, verse)
                    val record = NoteMerger.apply(existing, incoming.copy(verse = verse, endVerse = null), mode, now)
                    save(record)
                    saved++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return saved
    }

    fun seedSampleIfNeeded() {
        if (meta("sample_seeded") == "1" || count() > 0) return
        val text = try {
            contextAssets().open("sample-luke-1-37-38-chat-paste.txt").bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            return
        }
        val parsed = NoteCodec.parseBackup(text)
        if (parsed.notes.isEmpty()) return
        importNotes(parsed.notes, ImportMode.MERGE, expandRanges = false)
        setMeta("sample_seeded", "1")
    }

    fun versionNames(): List<String> {
        val out = mutableListOf<String>()
        helper.readableDatabase.rawQuery("SELECT name FROM user_versions ORDER BY name", null).use { cursor ->
            while (cursor.moveToNext()) out += cursor.getString(0)
        }
        return out
    }

    fun versionSummaries(): List<UserVersionSummary> {
        val out = mutableListOf<UserVersionSummary>()
        helper.readableDatabase.rawQuery(
            """
            SELECT v.name, COUNT(u.id) FROM user_versions v
            LEFT JOIN user_verses u ON u.version_id = v.id
            GROUP BY v.id ORDER BY v.name
            """.trimIndent(),
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) out += UserVersionSummary(cursor.getString(0), cursor.getInt(1))
        }
        return out
    }

    fun userVersesAt(bookId: Int, chapter: Int, verse: Int): List<StoredUserVerse> {
        val out = mutableListOf<StoredUserVerse>()
        helper.readableDatabase.rawQuery(
            """
            SELECT v.name, u.text FROM user_verses u
            JOIN user_versions v ON v.id = u.version_id
            WHERE u.book=? AND u.chapter=? AND u.verse=?
            ORDER BY v.name
            """.trimIndent(),
            arrayOf(bookId.toString(), chapter.toString(), verse.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) out += StoredUserVerse(cursor.getString(0), cursor.getString(1))
        }
        return out
    }

    fun userVerse(version: String, bookId: Int, chapter: Int, verse: Int): String? {
        helper.readableDatabase.rawQuery(
            """
            SELECT u.text FROM user_verses u
            JOIN user_versions v ON v.id = u.version_id
            WHERE v.name = ? COLLATE NOCASE AND u.book=? AND u.chapter=? AND u.verse=?
            """.trimIndent(),
            arrayOf(version, bookId.toString(), chapter.toString(), verse.toString()),
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    fun importUserText(name: String, verses: List<ParsedUserVerse>, replace: Boolean): Int {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || verses.isEmpty()) return 0
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            val existing = db.rawQuery(
                "SELECT id FROM user_versions WHERE name = ? COLLATE NOCASE",
                arrayOf(trimmed),
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
            val versionId = existing ?: db.insert(
                "user_versions",
                null,
                ContentValues().apply {
                    put("name", trimmed)
                    put("created_at", now)
                },
            )
            if (replace) db.delete("user_verses", "version_id=?", arrayOf(versionId.toString()))
            verses.forEach { verse ->
                val values = ContentValues().apply {
                    put("version_id", versionId)
                    put("book", verse.bookId)
                    put("chapter", verse.chapter)
                    put("verse", verse.verse)
                    put("text", verse.text)
                    put("search_text", foldSearch(verse.text))
                    put("updated_at", now)
                }
                db.insertWithOnConflict("user_verses", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
            return verses.size
        } finally {
            db.endTransaction()
        }
    }

    fun searchUserText(raw: String): List<SearchHit> {
        val tokens = foldSearch(raw).split(Regex("\\s+")).filter { it.length >= 2 }
        if (tokens.isEmpty()) return emptyList()
        val where = tokens.joinToString(" AND ") { "u.search_text LIKE ?" }
        val args = tokens.map { "%$it%" }.toTypedArray()
        val out = mutableListOf<SearchHit>()
        helper.readableDatabase.rawQuery(
            """
            SELECT v.name, u.book, u.chapter, u.verse, u.text
            FROM user_verses u JOIN user_versions v ON v.id = u.version_id
            WHERE $where
            LIMIT 20
            """.trimIndent(),
            args,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += SearchHit(
                    kind = cursor.getString(0),
                    bookId = cursor.getInt(1),
                    chapter = cursor.getInt(2),
                    verse = cursor.getInt(3),
                    text = cursor.getString(4),
                    userVersion = cursor.getString(0),
                )
            }
        }
        return out
    }

    fun marks(kind: String): List<MarkRow> {
        val out = mutableListOf<MarkRow>()
        helper.readableDatabase.rawQuery(
            "SELECT book, chapter, verse, color, label FROM marks WHERE kind=? ORDER BY book, chapter, verse",
            arrayOf(kind),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += MarkRow(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2), cursor.getString(3), cursor.getString(4))
            }
        }
        return out
    }

    fun markColor(bookId: Int, chapter: Int, verse: Int): String? {
        helper.readableDatabase.rawQuery(
            "SELECT color FROM marks WHERE kind='highlight' AND book=? AND chapter=? AND verse=?",
            arrayOf(bookId.toString(), chapter.toString(), verse.toString()),
        ).use { cursor -> return if (cursor.moveToFirst()) cursor.getString(0) else null }
    }

    fun putMark(kind: String, bookId: Int, chapter: Int, verse: Int, color: String, label: String = "") {
        val values = ContentValues().apply {
            put("kind", kind)
            put("book", bookId)
            put("chapter", chapter)
            put("verse", verse)
            put("color", color)
            put("label", label)
            put("updated_at", System.currentTimeMillis())
        }
        helper.writableDatabase.insertWithOnConflict("marks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteMark(kind: String, bookId: Int, chapter: Int, verse: Int) {
        helper.writableDatabase.delete(
            "marks",
            "kind=? AND book=? AND chapter=? AND verse=?",
            arrayOf(kind, bookId.toString(), chapter.toString(), verse.toString()),
        )
    }

    fun studies(): List<StudyRow> {
        val out = mutableListOf<StudyRow>()
        helper.readableDatabase.rawQuery("SELECT id, name, passage, created_at FROM studies ORDER BY created_at DESC", null).use { cursor ->
            while (cursor.moveToNext()) out += StudyRow(cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3))
        }
        return out
    }

    fun study(id: String): StudyRow? = studies().firstOrNull { it.id == id }

    fun saveStudy(id: String, name: String, passage: String) {
        val values = ContentValues().apply {
            put("id", id)
            put("name", name)
            put("passage", passage)
            put("created_at", System.currentTimeMillis())
        }
        val db = helper.writableDatabase
        val exists = db.rawQuery("SELECT id FROM studies WHERE id=?", arrayOf(id)).use { it.moveToFirst() }
        if (exists) {
            db.update("studies", ContentValues().apply {
                put("name", name)
                put("passage", passage)
            }, "id=?", arrayOf(id))
        } else {
            db.insert("studies", null, values)
        }
    }

    fun studyNotes(studyId: String, authorId: String? = null): List<StoredStudyNote> {
        val sql = if (authorId == null) {
            "SELECT author_id, author_name, book, chapter, verse, accepted_greek, english_translation, notable_variants, synoptic, narrative, freeform, updated_at FROM study_notes WHERE study_id=? ORDER BY book, chapter, verse"
        } else {
            "SELECT author_id, author_name, book, chapter, verse, accepted_greek, english_translation, notable_variants, synoptic, narrative, freeform, updated_at FROM study_notes WHERE study_id=? AND author_id=? ORDER BY book, chapter, verse"
        }
        val args = if (authorId == null) arrayOf(studyId) else arrayOf(studyId, authorId)
        return readStudyNotes(sql, args)
    }

    fun visibleStudyNotes(bookId: Int, chapter: Int, verse: Int, hiddenAuthors: Set<String>): List<StoredStudyNote> {
        if (hiddenAuthors.contains("*")) return emptyList()
        return readStudyNotes(
            """
            SELECT author_id, author_name, book, chapter, verse, accepted_greek, english_translation, notable_variants, synoptic, narrative, freeform, updated_at
            FROM study_notes WHERE book=? AND chapter=? AND verse=?
            ORDER BY author_name
            """.trimIndent(),
            arrayOf(bookId.toString(), chapter.toString(), verse.toString()),
        ).filter { it.authorId !in hiddenAuthors }
    }

    /**
     * Stores another person's notes under their author id.
     * A file whose author id is this phone is ignored, so personal notes stay the source of truth.
     */
    fun importStudy(pkg: StudyPackage, localAuthorId: String): Int {
        if (study(pkg.studyId) == null) {
            saveStudy(pkg.studyId, pkg.studyName.ifBlank { "Shared study" }, pkg.passage)
        }
        if (pkg.authorId == localAuthorId) return 0
        val existing = studyNotes(pkg.studyId, pkg.authorId).map { it.toShared() }
        val merged = StudyMerge.mergeNotes(existing, pkg.notes, localAuthorId, pkg.authorId)
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("study_notes", "study_id=? AND author_id=?", arrayOf(pkg.studyId, pkg.authorId))
            merged.forEach { note ->
                db.insert("study_notes", null, noteValues(pkg.studyId, pkg.authorId, pkg.authorName, note))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return merged.size
    }

    fun sermons(): List<SermonRow> {
        val out = mutableListOf<SermonRow>()
        helper.readableDatabase.rawQuery(
            "SELECT id, title, series, outline, updated_at FROM sermons ORDER BY updated_at DESC",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += SermonRow(cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), cursor.getLong(4))
            }
        }
        return out
    }

    fun sermon(id: String): SermonRow? = sermons().firstOrNull { it.id == id }

    fun deleteSermon(id: String) {
        val db = helper.writableDatabase
        db.delete("sermon_passages", "sermon_id=?", arrayOf(id))
        db.delete("sermons", "id=?", arrayOf(id))
    }

    fun deleteStudy(id: String) {
        val db = helper.writableDatabase
        db.delete("study_notes", "study_id=?", arrayOf(id))
        db.delete("studies", "id=?", arrayOf(id))
    }

    fun sharedAuthors(): List<String> {
        val out = mutableListOf<String>()
        helper.readableDatabase.rawQuery("SELECT DISTINCT author FROM shared_notes ORDER BY author", null).use { cursor ->
            while (cursor.moveToNext()) out += cursor.getString(0)
        }
        return out
    }

    fun deleteSharedAuthor(author: String) {
        helper.writableDatabase.delete("shared_notes", "author=?", arrayOf(author))
    }

    fun savePlan(id: String, name: String, creator: String, body: String) {
        val values = ContentValues().apply {
            put("id", id)
            put("name", name)
            put("creator", creator)
            put("body", body)
            put("created_at", System.currentTimeMillis())
        }
        helper.writableDatabase.insertWithOnConflict("saved_plans", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun savedPlans(): List<Triple<String, String, String>> {
        val out = mutableListOf<Triple<String, String, String>>()
        helper.readableDatabase.rawQuery("SELECT id, name, creator, body FROM saved_plans ORDER BY created_at DESC", null).use { cursor ->
            while (cursor.moveToNext()) out += Triple(cursor.getString(0), cursor.getString(1) + if (cursor.getString(2).isBlank()) "" else " · ${cursor.getString(2)}", cursor.getString(3))
        }
        return out
    }

    fun deletePlan(id: String) {
        helper.writableDatabase.delete("saved_plans", "id=?", arrayOf(id))
        helper.writableDatabase.delete("plan_days", "plan_id=?", arrayOf(id))
    }

    fun saveSermon(row: SermonRow) {
        val values = ContentValues().apply {
            put("id", row.id)
            put("title", row.title)
            put("series", row.series)
            put("outline", row.outline)
            put("updated_at", row.updatedAt)
        }
        helper.writableDatabase.insertWithOnConflict("sermons", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun passages(sermonId: String): List<SermonPassage> {
        val out = mutableListOf<SermonPassage>()
        helper.readableDatabase.rawQuery(
            "SELECT book, chapter, verse, end_verse, heading FROM sermon_passages WHERE sermon_id=? ORDER BY position",
            arrayOf(sermonId),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += SermonPassage(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2), cursor.getInt(3), cursor.getString(4))
            }
        }
        return out
    }

    fun savePassages(sermonId: String, passages: List<SermonPassage>) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("sermon_passages", "sermon_id=?", arrayOf(sermonId))
            passages.forEachIndexed { index, passage ->
                db.insert("sermon_passages", null, ContentValues().apply {
                    put("sermon_id", sermonId)
                    put("position", index)
                    put("book", passage.bookId)
                    put("chapter", passage.chapter)
                    put("verse", passage.verse)
                    put("end_verse", passage.endVerse)
                    put("heading", passage.heading)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun readStudyNotes(sql: String, args: Array<String>): List<StoredStudyNote> {
        val out = mutableListOf<StoredStudyNote>()
        helper.readableDatabase.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) {
                out += StoredStudyNote(
                    authorId = cursor.getString(0),
                    authorName = cursor.getString(1),
                    bookId = cursor.getInt(2),
                    chapter = cursor.getInt(3),
                    verse = cursor.getInt(4),
                    acceptedGreek = cursor.getString(5),
                    englishTranslation = cursor.getString(6),
                    notableVariants = cursor.getString(7),
                    synoptic = cursor.getString(8),
                    narrative = cursor.getString(9),
                    freeform = cursor.getString(10),
                    updatedAt = cursor.getLong(11),
                )
            }
        }
        return out
    }

    private fun noteValues(studyId: String, authorId: String, authorName: String, note: SharedNote) = ContentValues().apply {
        put("study_id", studyId)
        put("author_id", authorId)
        put("author_name", authorName)
        put("book", note.bookId)
        put("chapter", note.chapter)
        put("verse", note.verse)
        put("accepted_greek", note.acceptedGreek)
        put("english_translation", note.englishTranslation)
        put("notable_variants", note.notableVariants)
        put("synoptic", note.synoptic)
        put("narrative", note.narrative)
        put("freeform", note.freeform)
        put("updated_at", note.updatedAt)
    }

    fun planDays(planId: String): Map<Int, Int> {
        val out = mutableMapOf<Int, Int>()
        helper.readableDatabase.rawQuery(
            "SELECT day_index, completed_on FROM plan_days WHERE plan_id=?",
            arrayOf(planId),
        ).use { cursor ->
            while (cursor.moveToNext()) out[cursor.getInt(0)] = cursor.getInt(1)
        }
        return out
    }

    fun markPlanDay(planId: String, dayIndex: Int, ymd: Int) {
        val values = ContentValues().apply {
            put("plan_id", planId)
            put("day_index", dayIndex)
            put("completed_on", ymd)
        }
        helper.writableDatabase.insertWithOnConflict("plan_days", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun clearPlanDay(planId: String, dayIndex: Int) {
        helper.writableDatabase.delete("plan_days", "plan_id=? AND day_index=?", arrayOf(planId, dayIndex.toString()))
    }

    fun memoryCards(): List<MemoryCard> {
        val out = mutableListOf<MemoryCard>()
        helper.readableDatabase.rawQuery(
            "SELECT book, chapter, verse, end_verse, translation, due_on, interval_days, ease, reps, lapses FROM memory_cards ORDER BY due_on, book, chapter, verse",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += MemoryCard(
                    cursor.getInt(0), cursor.getInt(1), cursor.getInt(2), cursor.getInt(3), cursor.getString(4),
                    cursor.getInt(5), cursor.getInt(6), cursor.getInt(7), cursor.getInt(8), cursor.getInt(9),
                )
            }
        }
        return out
    }

    fun saveMemory(card: MemoryCard) {
        val values = ContentValues().apply {
            put("book", card.bookId)
            put("chapter", card.chapter)
            put("verse", card.verse)
            put("end_verse", card.endVerse)
            put("translation", card.translation)
            put("added_at", System.currentTimeMillis())
            put("due_on", card.dueOn)
            put("interval_days", card.interval)
            put("ease", card.ease)
            put("reps", card.reps)
            put("lapses", card.lapses)
        }
        helper.writableDatabase.insertWithOnConflict("memory_cards", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteMemory(bookId: Int, chapter: Int, verse: Int, translation: String) {
        helper.writableDatabase.delete(
            "memory_cards",
            "book=? AND chapter=? AND verse=? AND translation=?",
            arrayOf(bookId.toString(), chapter.toString(), verse.toString(), translation),
        )
    }

    fun userNote(bookId: Int, chapter: Int, verse: Int): String {
        helper.readableDatabase.rawQuery(
            "SELECT freeform FROM user_notes WHERE book=? AND chapter=? AND verse=?",
            arrayOf(bookId.toString(), chapter.toString(), verse.toString()),
        ).use { cursor -> return if (cursor.moveToFirst()) cursor.getString(0) else "" }
    }

    fun saveUserNote(bookId: Int, chapter: Int, verse: Int, freeform: String) {
        if (freeform.isBlank()) {
            deleteUserNote(bookId, chapter, verse)
            return
        }
        val values = ContentValues().apply {
            put("book", bookId)
            put("chapter", chapter)
            put("verse", verse)
            put("freeform", freeform)
            put("updated_at", System.currentTimeMillis())
        }
        helper.writableDatabase.insertWithOnConflict("user_notes", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteUserNote(bookId: Int, chapter: Int, verse: Int) {
        helper.writableDatabase.delete(
            "user_notes",
            "book=? AND chapter=? AND verse=?",
            arrayOf(bookId.toString(), chapter.toString(), verse.toString()),
        )
    }

    fun allUserNotes(): List<Triple<Int, Int, Int>> {
        val out = mutableListOf<Triple<Int, Int, Int>>()
        helper.readableDatabase.rawQuery(
            "SELECT book, chapter, verse FROM user_notes WHERE freeform != '' ORDER BY book, chapter, verse",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) out += Triple(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2))
        }
        return out
    }

    fun userNoteRows(): List<Pair<Triple<Int, Int, Int>, String>> {
        val out = mutableListOf<Pair<Triple<Int, Int, Int>, String>>()
        helper.readableDatabase.rawQuery(
            "SELECT book, chapter, verse, freeform FROM user_notes WHERE freeform != '' ORDER BY book, chapter, verse",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += Triple(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2)) to cursor.getString(3)
            }
        }
        return out
    }

    fun sharedNotes(bookId: Int, chapter: Int, verse: Int): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        helper.readableDatabase.rawQuery(
            "SELECT author, body FROM shared_notes WHERE book=? AND chapter=? AND verse=? ORDER BY author",
            arrayOf(bookId.toString(), chapter.toString(), verse.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) out += cursor.getString(0) to cursor.getString(1)
        }
        return out
    }

    fun putSharedNote(bookId: Int, chapter: Int, verse: Int, author: String, body: String) {
        if (body.isBlank()) return
        val values = ContentValues().apply {
            put("book", bookId)
            put("chapter", chapter)
            put("verse", verse)
            put("author", author.ifBlank { "Someone" })
            put("body", body)
            put("received_at", System.currentTimeMillis())
        }
        helper.writableDatabase.insertWithOnConflict("shared_notes", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteSharedNotes(bookId: Int, chapter: Int, verse: Int) {
        helper.writableDatabase.delete(
            "shared_notes",
            "book=? AND chapter=? AND verse=?",
            arrayOf(bookId.toString(), chapter.toString(), verse.toString()),
        )
    }

    fun deleteOthersStudyNotes(bookId: Int, chapter: Int, verse: Int, localAuthorId: String) {
        helper.writableDatabase.delete(
            "study_notes",
            "book=? AND chapter=? AND verse=? AND author_id!=?",
            arrayOf(bookId.toString(), chapter.toString(), verse.toString(), localAuthorId),
        )
    }

    fun allSharedNotes(): List<SharedNoteRow> {
        val out = mutableListOf<SharedNoteRow>()
        helper.readableDatabase.rawQuery(
            "SELECT book, chapter, verse, author, body FROM shared_notes ORDER BY book, chapter, verse, author",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += SharedNoteRow(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2), cursor.getString(3), cursor.getString(4))
            }
        }
        return out
    }

    private fun contextAssets() = helper.context.assets

    private fun meta(key: String): String? {
        helper.readableDatabase.rawQuery("SELECT value FROM meta WHERE key=?", arrayOf(key)).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun setMeta(key: String, value: String) {
        val values = ContentValues().apply {
            put("key", key)
            put("value", value)
        }
        helper.writableDatabase.insertWithOnConflict("meta", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun android.database.Cursor.toNote(bookId: Int, chapter: Int, verse: Int, offset: Int = 0): NoteRecord {
        return NoteRecord(
            bookId = bookId,
            chapter = chapter,
            verse = verse,
            acceptedGreek = getString(offset),
            englishTranslation = getString(offset + 1),
            notableVariants = getString(offset + 2),
            synoptic = getString(offset + 3),
            narrative = getString(offset + 4),
            freeform = getString(offset + 5),
            crossRefs = getString(offset + 6).split('\n').map { it.trim() }.filter { it.isNotEmpty() },
            updatedAt = getLong(offset + 7),
        )
    }
}

private class NotesDbHelper(val context: Context) : SQLiteOpenHelper(context, "notes.db", null, NotesSchema.VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        NotesSchema.create { db.execSQL(it) }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        NotesSchema.upgrade({ db.execSQL(it) }, oldVersion)
    }
}

data class MarkRow(val bookId: Int, val chapter: Int, val verse: Int, val color: String, val label: String)

data class SharedNoteRow(val bookId: Int, val chapter: Int, val verse: Int, val author: String, val body: String)

data class StudyRow(val id: String, val name: String, val passage: String, val createdAt: Long)

data class StoredStudyNote(
    val authorId: String,
    val authorName: String,
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val acceptedGreek: String,
    val englishTranslation: String,
    val notableVariants: String,
    val synoptic: String,
    val narrative: String,
    val freeform: String,
    val updatedAt: Long,
) {
    fun toShared() = SharedNote(
        bookId, chapter, verse, acceptedGreek, englishTranslation, notableVariants, synoptic, narrative, freeform, updatedAt,
    )

    fun body(): String = listOf(acceptedGreek, englishTranslation, notableVariants, synoptic, narrative, freeform)
        .filter { it.isNotBlank() }
        .joinToString("\n\n")
}

data class SermonRow(val id: String, val title: String, val series: String, val outline: String, val updatedAt: Long)

data class MemoryCard(
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val endVerse: Int,
    val translation: String,
    val dueOn: Int,
    val interval: Int,
    val ease: Int,
    val reps: Int,
    val lapses: Int,
)

private fun foldSearch(raw: String): String {
    val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
    return buildString(decomposed.length) {
        decomposed.forEach { ch ->
            val type = Character.getType(ch)
            if (type != Character.NON_SPACING_MARK.toInt() && type != Character.COMBINING_SPACING_MARK.toInt()) {
                append(ch.lowercaseChar())
            }
        }
    }
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("miller_bible", Context.MODE_PRIVATE)
    var theme by androidx.compose.runtime.mutableStateOf(prefs.getString("theme", "system") ?: "system")
    var fontScale by androidx.compose.runtime.mutableStateOf(prefs.getFloat("font", 1.05f))
    var translation by androidx.compose.runtime.mutableStateOf(prefs.getString("translation", "mft") ?: "mft")
    var developerUnlocked by androidx.compose.runtime.mutableStateOf(prefs.getBoolean("dev_unlocked", false))
    var developerMode by androidx.compose.runtime.mutableStateOf(
        prefs.getBoolean("dev_unlocked", false) && prefs.getBoolean("dev_mode", false),
    )
    var showFallbackMarker by androidx.compose.runtime.mutableStateOf(prefs.getBoolean("show_fallback", true))
    var lastBook by androidx.compose.runtime.mutableStateOf(prefs.getInt("last_book", 42))
    var lastChapter by androidx.compose.runtime.mutableStateOf(prefs.getInt("last_chapter", 1))
    var lastVerse by androidx.compose.runtime.mutableStateOf(prefs.getInt("last_verse", 0))
    var fontFamily by androidx.compose.runtime.mutableStateOf(prefs.getString("font_family", "cardo") ?: "cardo")
    var lineSpacing by androidx.compose.runtime.mutableStateOf(prefs.getFloat("line_spacing", 1.5f))
    var keepScreenOn by androidx.compose.runtime.mutableStateOf(prefs.getBoolean("keep_screen", false))
    var speechRate by androidx.compose.runtime.mutableStateOf(prefs.getFloat("speech_rate", 1f))
    var speechVoice by androidx.compose.runtime.mutableStateOf(prefs.getString("speech_voice", "") ?: "")
    var voiceEnglish by androidx.compose.runtime.mutableStateOf(prefs.getString("voice_en", "male") ?: "male")
    var voiceHebrew by androidx.compose.runtime.mutableStateOf(prefs.getString("voice_he", "male") ?: "male")
    var voiceGreek by androidx.compose.runtime.mutableStateOf(prefs.getString("voice_el", "male") ?: "male")
    var showOthers by androidx.compose.runtime.mutableStateOf(prefs.getBoolean("show_others", true))
    var hiddenAuthors by androidx.compose.runtime.mutableStateOf(prefs.getStringSet("hidden_authors", emptySet()) ?: emptySet())
    var displayName by androidx.compose.runtime.mutableStateOf(prefs.getString("display_name", "") ?: "")
    var authorId by androidx.compose.runtime.mutableStateOf(prefs.getString("author_id", "") ?: "")
    var seenVersion by androidx.compose.runtime.mutableStateOf(prefs.getString("seen_version", "") ?: "")
    var activePlan by androidx.compose.runtime.mutableStateOf(prefs.getString("active_plan", "bible-year") ?: "bible-year")
    var planReminder by androidx.compose.runtime.mutableStateOf(prefs.getBoolean("plan_reminder", false))
    var planMinute by androidx.compose.runtime.mutableStateOf(prefs.getInt("plan_minute", 7 * 60))
    var votdEnabled by androidx.compose.runtime.mutableStateOf(prefs.getBoolean("votd_enabled", false))
    var votdMinute by androidx.compose.runtime.mutableStateOf(prefs.getInt("votd_minute", 7 * 60))
    var parallelRight by androidx.compose.runtime.mutableStateOf(prefs.getString("parallel_right", "kjv") ?: "kjv")
    var customPlan by androidx.compose.runtime.mutableStateOf(prefs.getString("custom_plan", "40,66,90") ?: "40,66,90")

    init {
        if (authorId.isBlank()) {
            authorId = java.util.UUID.randomUUID().toString()
            prefs.edit().putString("author_id", authorId).apply()
        }
        if (!prefs.getBoolean("mft_default_set", false)) {
            translation = "mft"
            prefs.edit().putString("translation", "mft").putBoolean("mft_default_set", true).apply()
        }
    }

    fun unlockDeveloper() {
        developerUnlocked = true
        developerMode = true
        prefs.edit().putBoolean("dev_unlocked", true).putBoolean("dev_mode", true).apply()
    }

    fun chooseDeveloperMode(enabled: Boolean) {
        if (!developerUnlocked) return
        developerMode = enabled
        prefs.edit().putBoolean("dev_mode", enabled).apply()
    }

    fun chooseFallbackMarker(enabled: Boolean) {
        showFallbackMarker = enabled
        prefs.edit().putBoolean("show_fallback", enabled).apply()
    }

    fun chooseTheme(value: String) {
        theme = value
        prefs.edit().putString("theme", value).apply()
    }

    fun chooseFontScale(value: Float) {
        fontScale = value
        prefs.edit().putFloat("font", value).apply()
    }

    fun chooseTranslation(value: String) {
        translation = value
        prefs.edit().putString("translation", value).apply()
    }

    fun chooseFontFamily(value: String) {
        fontFamily = value
        prefs.edit().putString("font_family", value).apply()
    }

    fun chooseLineSpacing(value: Float) {
        lineSpacing = value
        prefs.edit().putFloat("line_spacing", value).apply()
    }

    fun chooseKeepScreenOn(value: Boolean) {
        keepScreenOn = value
        prefs.edit().putBoolean("keep_screen", value).apply()
    }

    fun chooseSpeechRate(value: Float) {
        speechRate = value
        prefs.edit().putFloat("speech_rate", value).apply()
    }

    fun chooseSpeechVoice(value: String) {
        speechVoice = value
        prefs.edit().putString("speech_voice", value).apply()
    }

    fun chooseVoice(language: String, value: String) {
        when (language) {
            "he" -> {
                voiceHebrew = value
                prefs.edit().putString("voice_he", value).apply()
            }
            "el" -> {
                voiceGreek = value
                prefs.edit().putString("voice_el", value).apply()
            }
            else -> {
                voiceEnglish = value
                prefs.edit().putString("voice_en", value).apply()
            }
        }
    }

    fun chooseShowOthers(value: Boolean) {
        showOthers = value
        prefs.edit().putBoolean("show_others", value).apply()
    }

    fun chooseHiddenAuthors(value: Set<String>) {
        hiddenAuthors = value
        prefs.edit().putStringSet("hidden_authors", value).apply()
    }

    fun chooseDisplayName(value: String) {
        displayName = value.trim()
        prefs.edit().putString("display_name", displayName).apply()
    }

    fun chooseActivePlan(value: String) {
        activePlan = value
        prefs.edit().putString("active_plan", value).apply()
    }

    fun choosePlanReminder(enabled: Boolean, minuteOfDay: Int) {
        planReminder = enabled
        planMinute = minuteOfDay
        prefs.edit().putBoolean("plan_reminder", enabled).putInt("plan_minute", minuteOfDay).apply()
    }

    fun chooseVotd(enabled: Boolean, minuteOfDay: Int) {
        votdEnabled = enabled
        votdMinute = minuteOfDay
        prefs.edit().putBoolean("votd_enabled", enabled).putInt("votd_minute", minuteOfDay).apply()
    }

    fun chooseCustomPlan(firstBook: Int, lastBook: Int, days: Int) {
        customPlan = "$firstBook,$lastBook,$days"
        activePlan = "custom"
        prefs.edit().putString("custom_plan", customPlan).putString("active_plan", "custom").apply()
    }

    fun chooseParallelRight(value: String) {
        parallelRight = value
        prefs.edit().putString("parallel_right", value).apply()
    }

    fun markVersionSeen(value: String) {
        seenVersion = value
        prefs.edit().putString("seen_version", value).apply()
    }

    fun remember(bookId: Int, chapter: Int, verse: Int = 0) {
        lastBook = bookId
        lastChapter = chapter
        lastVerse = verse
        prefs.edit().putInt("last_book", bookId).putInt("last_chapter", chapter).putInt("last_verse", verse).apply()
    }
}
