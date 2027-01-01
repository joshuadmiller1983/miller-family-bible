package com.millerfamily.bible.data

/** SQL for notes.db. Version 4 adds reading plans and memory cards without touching notes. */
object NotesSchema {
    const val VERSION = 6

    fun create(exec: (String) -> Unit) {
        exec(
            """
            CREATE TABLE notes (
              book INTEGER NOT NULL,
              chapter INTEGER NOT NULL,
              verse INTEGER NOT NULL,
              accepted_greek TEXT NOT NULL DEFAULT '',
              english_translation TEXT NOT NULL DEFAULT '',
              notable_variants TEXT NOT NULL DEFAULT '',
              synoptic TEXT NOT NULL DEFAULT '',
              narrative TEXT NOT NULL DEFAULT '',
              freeform TEXT NOT NULL DEFAULT '',
              cross_refs TEXT NOT NULL DEFAULT '',
              updated_at INTEGER NOT NULL,
              PRIMARY KEY (book, chapter, verse)
            )
            """.trimIndent(),
        )
        exec("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        userTables(exec)
        familyTables(exec)
        practiceTables(exec)
        personalTables(exec)
        planTables(exec)
    }

    fun upgrade(exec: (String) -> Unit, oldVersion: Int) {
        if (oldVersion < 2) userTables(exec)
        if (oldVersion < 3) familyTables(exec)
        if (oldVersion < 4) practiceTables(exec)
        if (oldVersion < 5) personalTables(exec)
        if (oldVersion < 6) planTables(exec)
    }

    private fun planTables(exec: (String) -> Unit) {
        exec(
            """
            CREATE TABLE IF NOT EXISTS saved_plans (
              id TEXT PRIMARY KEY,
              name TEXT NOT NULL,
              creator TEXT NOT NULL DEFAULT '',
              body TEXT NOT NULL,
              created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    private fun personalTables(exec: (String) -> Unit) {
        exec(
            """
            CREATE TABLE IF NOT EXISTS user_notes (
              book INTEGER NOT NULL,
              chapter INTEGER NOT NULL,
              verse INTEGER NOT NULL,
              freeform TEXT NOT NULL DEFAULT '',
              updated_at INTEGER NOT NULL,
              PRIMARY KEY (book, chapter, verse)
            )
            """.trimIndent(),
        )
        exec(
            """
            CREATE TABLE IF NOT EXISTS shared_notes (
              book INTEGER NOT NULL,
              chapter INTEGER NOT NULL,
              verse INTEGER NOT NULL,
              author TEXT NOT NULL,
              body TEXT NOT NULL,
              received_at INTEGER NOT NULL,
              PRIMARY KEY (book, chapter, verse, author)
            )
            """.trimIndent(),
        )
    }

    private fun userTables(exec: (String) -> Unit) {
        exec(
            """
            CREATE TABLE IF NOT EXISTS user_versions (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              name TEXT NOT NULL COLLATE NOCASE UNIQUE,
              created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        exec(
            """
            CREATE TABLE IF NOT EXISTS user_verses (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              version_id INTEGER NOT NULL,
              book INTEGER NOT NULL,
              chapter INTEGER NOT NULL,
              verse INTEGER NOT NULL,
              text TEXT NOT NULL,
              search_text TEXT NOT NULL,
              updated_at INTEGER NOT NULL,
              UNIQUE (version_id, book, chapter, verse)
            )
            """.trimIndent(),
        )
    }

    private fun familyTables(exec: (String) -> Unit) {
        exec(
            """
            CREATE TABLE IF NOT EXISTS marks (
              kind TEXT NOT NULL,
              book INTEGER NOT NULL,
              chapter INTEGER NOT NULL,
              verse INTEGER NOT NULL,
              color TEXT NOT NULL DEFAULT '',
              label TEXT NOT NULL DEFAULT '',
              updated_at INTEGER NOT NULL,
              PRIMARY KEY (kind, book, chapter, verse)
            )
            """.trimIndent(),
        )
        exec(
            """
            CREATE TABLE IF NOT EXISTS studies (
              id TEXT PRIMARY KEY,
              name TEXT NOT NULL,
              passage TEXT NOT NULL DEFAULT '',
              created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        exec(
            """
            CREATE TABLE IF NOT EXISTS study_notes (
              study_id TEXT NOT NULL,
              author_id TEXT NOT NULL,
              author_name TEXT NOT NULL,
              book INTEGER NOT NULL,
              chapter INTEGER NOT NULL,
              verse INTEGER NOT NULL,
              accepted_greek TEXT NOT NULL DEFAULT '',
              english_translation TEXT NOT NULL DEFAULT '',
              notable_variants TEXT NOT NULL DEFAULT '',
              synoptic TEXT NOT NULL DEFAULT '',
              narrative TEXT NOT NULL DEFAULT '',
              freeform TEXT NOT NULL DEFAULT '',
              updated_at INTEGER NOT NULL,
              PRIMARY KEY (study_id, author_id, book, chapter, verse)
            )
            """.trimIndent(),
        )
        exec(
            """
            CREATE TABLE IF NOT EXISTS sermons (
              id TEXT PRIMARY KEY,
              title TEXT NOT NULL,
              series TEXT NOT NULL DEFAULT '',
              outline TEXT NOT NULL DEFAULT '',
              updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        exec(
            """
            CREATE TABLE IF NOT EXISTS sermon_passages (
              sermon_id TEXT NOT NULL,
              position INTEGER NOT NULL,
              book INTEGER NOT NULL,
              chapter INTEGER NOT NULL,
              verse INTEGER NOT NULL,
              end_verse INTEGER NOT NULL,
              heading TEXT NOT NULL DEFAULT '',
              PRIMARY KEY (sermon_id, position)
            )
            """.trimIndent(),
        )
    }

    private fun practiceTables(exec: (String) -> Unit) {
        exec(
            """
            CREATE TABLE IF NOT EXISTS plan_days (
              plan_id TEXT NOT NULL,
              day_index INTEGER NOT NULL,
              completed_on INTEGER NOT NULL,
              PRIMARY KEY (plan_id, day_index)
            )
            """.trimIndent(),
        )
        exec(
            """
            CREATE TABLE IF NOT EXISTS memory_cards (
              book INTEGER NOT NULL,
              chapter INTEGER NOT NULL,
              verse INTEGER NOT NULL,
              end_verse INTEGER NOT NULL,
              translation TEXT NOT NULL,
              added_at INTEGER NOT NULL,
              due_on INTEGER NOT NULL,
              interval_days INTEGER NOT NULL,
              ease INTEGER NOT NULL,
              reps INTEGER NOT NULL,
              lapses INTEGER NOT NULL,
              PRIMARY KEY (book, chapter, verse, translation)
            )
            """.trimIndent(),
        )
    }
}
