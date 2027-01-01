package com.millerfamily.bible.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.millerfamily.bible.model.VerseKey
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class WordToken(
    val pos: Int,
    val strong: Int,
    val lemmaId: Int,
    val lemma: String,
    val morph: String,
)

data class Lexeme(
    val lang: String,
    val num: Int,
    val lemma: String,
    val gloss: String,
    val definition: String,
)

data class CrossRef(val bookId: Int, val chapter: Int, val verse: Int, val votes: Int)

data class Occurrence(val bookId: Int, val chapter: Int, val verse: Int, val pos: Int)

class StudyRepository(private val context: Context) {
    private val lock = Any()
    private var database: SQLiteDatabase? = null

    fun open() {
        synchronized(lock) {
            if (database?.isOpen == true) return
            val file = context.getDatabasePath("study.db")
            val versionFile = File(file.parentFile, "study.version")
            val assetVersion = context.assets.open("study.version").bufferedReader().use { it.readText().trim() }
            val installed = if (versionFile.exists()) versionFile.readText().trim() else ""
            if (!file.exists() || installed != assetVersion) {
                file.parentFile?.mkdirs()
                if (file.exists()) file.delete()
                context.assets.open("study.bin").use { input -> install(input, file) }
                versionFile.writeText(assetVersion)
            }
            database = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        }
    }

    fun words(lang: String, bookId: Int, chapter: Int, verse: Int): List<WordToken> {
        val table = if (lang == "heb") "hword" else "gword"
        val out = mutableListOf<WordToken>()
        db().rawQuery(
            """
            SELECT w.pos, w.strong, w.lemma, l.text, m.text
            FROM $table w
            JOIN lemma l ON l.id = w.lemma
            JOIN morph m ON m.id = w.morph
            WHERE w.bcv=? ORDER BY w.pos
            """.trimIndent(),
            arrayOf(VerseKey.pack(bookId, chapter, verse).toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += WordToken(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2), cursor.getString(3), cursor.getString(4))
            }
        }
        return out
    }

    fun crossReferences(bookId: Int, chapter: Int, verse: Int, limit: Int = 24): List<CrossRef> {
        val out = mutableListOf<CrossRef>()
        db().rawQuery(
            "SELECT dst, votes FROM xref WHERE src=? ORDER BY votes DESC LIMIT ?",
            arrayOf(VerseKey.pack(bookId, chapter, verse).toString(), limit.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val dst = cursor.getInt(0)
                out += CrossRef(VerseKey.book(dst), VerseKey.chapter(dst), VerseKey.verse(dst), cursor.getInt(1))
            }
        }
        return out
    }

    fun lexeme(lang: String, num: Int): Lexeme? {
        if (num <= 0) return null
        db().rawQuery(
            "SELECT lemma, gloss, definition FROM strong WHERE lang=? AND num=?",
            arrayOf(lang, num.toString()),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return Lexeme(lang, num, cursor.getString(0), cursor.getString(1), cursor.getString(2))
        }
    }

    fun concordance(lang: String, lemmaId: Int, limit: Int = 300): Pair<Int, List<Occurrence>> {
        val table = if (lang == "heb") "hword" else "gword"
        val total = db().rawQuery("SELECT COUNT(*) FROM $table WHERE lemma=?", arrayOf(lemmaId.toString())).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
        val out = mutableListOf<Occurrence>()
        db().rawQuery(
            "SELECT bcv, pos FROM $table WHERE lemma=? ORDER BY bcv LIMIT ?",
            arrayOf(lemmaId.toString(), limit.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val key = cursor.getInt(0)
                out += Occurrence(VerseKey.book(key), VerseKey.chapter(key), VerseKey.verse(key), cursor.getInt(1))
            }
        }
        return total to out
    }

    private fun db(): SQLiteDatabase {
        open()
        return database ?: error("Study database is not open")
    }

    private fun install(input: java.io.InputStream, file: File) {
        val bytes = input.readBytes()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = ByteArray(4)
        buf.get(magic)
        check(String(magic, Charsets.US_ASCII) == "MFS1") { "Study data is not a Miller Family Bible bundle." }
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        db.beginTransaction()
        try {
            db.execSQL("CREATE TABLE xref (src INTEGER NOT NULL, dst INTEGER NOT NULL, votes INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE gword (bcv INTEGER NOT NULL, pos INTEGER NOT NULL, strong INTEGER NOT NULL, lemma INTEGER NOT NULL, morph INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE hword (bcv INTEGER NOT NULL, pos INTEGER NOT NULL, strong INTEGER NOT NULL, lemma INTEGER NOT NULL, morph INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE lemma (id INTEGER PRIMARY KEY, text TEXT NOT NULL)")
            db.execSQL("CREATE TABLE morph (id INTEGER PRIMARY KEY, text TEXT NOT NULL)")
            db.execSQL("CREATE TABLE strong (lang TEXT NOT NULL, num INTEGER NOT NULL, lemma TEXT NOT NULL, gloss TEXT NOT NULL, definition TEXT NOT NULL, PRIMARY KEY (lang, num))")
            insertRefs(db, buf)
            insertWords(db, "gword", buf)
            insertWords(db, "hword", buf)
            insertStrings(db, "lemma", buf)
            insertStrings(db, "morph", buf)
            insertLexemes(db, buf)
            db.execSQL("CREATE INDEX xref_src ON xref(src)")
            db.execSQL("CREATE INDEX gword_bcv ON gword(bcv)")
            db.execSQL("CREATE INDEX gword_lemma ON gword(lemma)")
            db.execSQL("CREATE INDEX hword_bcv ON hword(bcv)")
            db.execSQL("CREATE INDEX hword_lemma ON hword(lemma)")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
            db.close()
        }
    }

    private fun insertRefs(db: SQLiteDatabase, buf: ByteBuffer) {
        val count = buf.int
        val stmt = db.compileStatement("INSERT INTO xref VALUES (?,?,?)")
        repeat(count) {
            stmt.bindLong(1, buf.int.toLong() and 0xffffffffL)
            stmt.bindLong(2, buf.int.toLong() and 0xffffffffL)
            stmt.bindLong(3, u16(buf).toLong())
            stmt.executeInsert()
            stmt.clearBindings()
        }
    }

    private fun insertWords(db: SQLiteDatabase, table: String, buf: ByteBuffer) {
        val count = buf.int
        val stmt = db.compileStatement("INSERT INTO $table VALUES (?,?,?,?,?)")
        repeat(count) {
            stmt.bindLong(1, buf.int.toLong() and 0xffffffffL)
            stmt.bindLong(2, u16(buf).toLong())
            stmt.bindLong(3, u16(buf).toLong())
            stmt.bindLong(4, u16(buf).toLong())
            stmt.bindLong(5, u16(buf).toLong())
            stmt.executeInsert()
            stmt.clearBindings()
        }
    }

    private fun insertStrings(db: SQLiteDatabase, table: String, buf: ByteBuffer) {
        val count = buf.int
        val stmt = db.compileStatement("INSERT INTO $table VALUES (?,?)")
        repeat(count) { index ->
            stmt.bindLong(1, (index + 1).toLong())
            stmt.bindString(2, text(buf))
            stmt.executeInsert()
            stmt.clearBindings()
        }
    }

    private fun insertLexemes(db: SQLiteDatabase, buf: ByteBuffer) {
        val count = buf.int
        val stmt = db.compileStatement("INSERT INTO strong VALUES (?,?,?,?,?)")
        repeat(count) {
            val lang = byteArrayOf(buf.get()).toString(Charsets.US_ASCII)
            stmt.bindString(1, lang)
            stmt.bindLong(2, u16(buf).toLong())
            stmt.bindString(3, text(buf))
            stmt.bindString(4, text(buf))
            stmt.bindString(5, text(buf))
            stmt.executeInsert()
            stmt.clearBindings()
        }
    }

    private fun u16(buf: ByteBuffer): Int = buf.short.toInt() and 0xFFFF

    private fun text(buf: ByteBuffer): String {
        val size = u16(buf)
        val bytes = ByteArray(size)
        buf.get(bytes)
        return String(bytes, Charsets.UTF_8)
    }
}
