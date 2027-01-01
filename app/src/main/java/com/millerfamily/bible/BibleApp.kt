package com.millerfamily.bible

import android.app.Application
import com.millerfamily.bible.data.BuiltinNotes
import com.millerfamily.bible.data.NotesRepository
import com.millerfamily.bible.data.ScriptureRepository
import com.millerfamily.bible.data.SettingsStore
import com.millerfamily.bible.data.StudyRepository

class BibleApp : Application() {
    lateinit var scripture: ScriptureRepository
        private set
    lateinit var notes: NotesRepository
        private set
    lateinit var builtin: BuiltinNotes
        private set
    lateinit var study: StudyRepository
        private set
    lateinit var settings: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        scripture = ScriptureRepository(this)
        notes = NotesRepository(this)
        builtin = BuiltinNotes(this)
        study = StudyRepository(this)
        settings = SettingsStore(this)
        if (settings.votdEnabled) {
            settings.chooseVotd(false, settings.votdMinute)
        }
        ReminderScheduler.schedule(this)
    }
}
