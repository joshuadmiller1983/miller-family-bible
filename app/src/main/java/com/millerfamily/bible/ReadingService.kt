package com.millerfamily.bible

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.millerfamily.bible.data.VerseText
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.MillerText
import com.millerfamily.bible.model.SleepTimer
import com.millerfamily.bible.model.SpeechChoice
import java.util.Locale
import java.util.concurrent.Executors

object ReadingSession {
    var bookId by mutableStateOf(0)
    var chapter by mutableStateOf(0)
    var verse by mutableStateOf(0)
    var playing by mutableStateOf(false)
    var originalSpeaking by mutableStateOf(false)
    var stopOriginal: (() -> Unit)? = null
    var status by mutableStateOf("")
    var voices by mutableStateOf<List<String>>(emptyList())
    var sleepEndsAt by mutableStateOf(0L)
    var stopAtChapterEnd by mutableStateOf(false)
    var rate by mutableStateOf(1f)
    var failure by mutableStateOf("")
    var failureLanguage by mutableStateOf("")
    var engineName by mutableStateOf("")
    var notice by mutableStateOf("")
}

class ReadingService : Service(), TextToSpeech.OnInitListener {
    private val io = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var paused = false
    private var acceptDone = true
    private var bookId = 1
    private var chapter = 1
    private var index = 0
    private var originBook = 1
    private var originChapter = 1
    private var translation = "bsb"
    private var original = false
    private var verses = emptyList<VerseText>()
    private var wake: PowerManager.WakeLock? = null
    private var engines = emptyList<String>()
    private var engineIndex = 0
    private var pendingSpeak = false
    private var initTries = 0
    private var focusRequest: AudioFocusRequest? = null
    private val tick = object : Runnable {
        override fun run() {
            if (!ReadingSession.playing) return
            if (SleepTimer.finished(System.currentTimeMillis(), ReadingSession.sleepEndsAt)) {
                stopReading()
                return
            }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        engines = installedEngines()
        openEngine()
        val power = getSystemService(POWER_SERVICE) as PowerManager
        wake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "millerbible:read")
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ready = false
            if (engineIndex + 1 < engines.size) {
                engineIndex++
                openEngine()
                return
            }
            if (initTries < 1) {
                initTries++
                handler.postDelayed({ openEngine() }, 400)
                return
            }
            fail("Speech isn’t available on this phone.", "")
            return
        }
        ready = true
        ReadingSession.engineName = engines.getOrNull(engineIndex).orEmpty().ifBlank { tts?.defaultEngine.orEmpty() }
        ReadingSession.voices = tts?.voices?.map { it.name }?.sorted().orEmpty()
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                handler.post {
                    if (!acceptDone || paused || !ReadingSession.playing) return@post
                    index++
                    speakCurrent()
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                handler.post { fail("Reading stopped on ${engineLabel()}.", currentLanguage()) }
            }
        })
        if (pendingSpeak) {
            pendingSpeak = false
            speakCurrent()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> pause()
            ACTION_RESUME -> resume()
            ACTION_SKIP -> skip()
            ACTION_STOP -> stopReading()
            ACTION_PLAY -> begin(intent)
            else -> Unit
        }
        return START_NOT_STICKY
    }

    private fun begin(intent: Intent) {
        bookId = intent.getIntExtra(EXTRA_BOOK, 1)
        chapter = intent.getIntExtra(EXTRA_CHAPTER, 1)
        val verse = intent.getIntExtra(EXTRA_VERSE, 1)
        translation = intent.getStringExtra(EXTRA_TRANSLATION) ?: "bsb"
        original = intent.getBooleanExtra(EXTRA_ORIGINAL, false)
        originBook = bookId
        originChapter = chapter
        ReadingSession.rate = intent.getFloatExtra(EXTRA_RATE, 1f)
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 0)
        ReadingSession.stopAtChapterEnd = intent.getBooleanExtra(EXTRA_END_CHAPTER, false)
        ReadingSession.sleepEndsAt = if (minutes > 0) SleepTimer.endsAt(System.currentTimeMillis(), minutes) else 0L
        ReadingSession.failure = ""
        ReadingSession.notice = intent.getStringExtra(EXTRA_NOTICE).orEmpty()
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            ReadingSession.notice = listOf(ReadingSession.notice, "Media volume is 0. Turn it up to hear the reading.")
                .filter { it.isNotBlank() }.joinToString(" ")
        }
        startForeground(NOTE_ID, notification("Starting…"))
        acquireWake()
        requestFocus()
        paused = false
        ReadingSession.playing = true
        ReadingSession.bookId = bookId
        ReadingSession.chapter = chapter
        io.execute {
            val loaded = loadChapter()
            handler.post {
                verses = loaded
                index = loaded.indexOfFirst { it.verse >= verse }.coerceAtLeast(0)
                speakCurrent()
                handler.removeCallbacks(tick)
                handler.post(tick)
            }
        }
    }

    private fun speakCurrent() {
        if (SleepTimer.finished(System.currentTimeMillis(), ReadingSession.sleepEndsAt)) {
            stopReading()
            return
        }
        if (index >= verses.size) {
            if (ReadingSession.stopAtChapterEnd && bookId == originBook && chapter == originChapter) {
                stopReading()
                return
            }
            if (!advanceChapter()) {
                stopReading()
                return
            }
            io.execute {
                val loaded = loadChapter()
                handler.post {
                    verses = loaded
                    index = 0
                    speakCurrent()
                }
            }
            return
        }
        val line = verses[index]
        ReadingSession.bookId = bookId
        ReadingSession.chapter = chapter
        ReadingSession.verse = line.verse
        ReadingSession.status = "${Books.byId(bookId).name} $chapter:${line.verse}"
        val engine = tts
        if (engine == null || !ready) {
            pendingSpeak = true
            ReadingSession.status = "Speech isn’t ready yet."
            return
        }
        val language = currentLanguage()
        if (!applyLanguage(engine, language)) {
            val name = SpeechChoice.languageName(language)
            val aramaic = if (original && Books.byId(bookId).testament == "OT") " Aramaic is read with the Hebrew voice." else ""
            fail("${engineLabel()} has no $name voice.$aramaic Install speech data, or listen in English.", language)
            return
        }
        applyVoice(engine, language)
        engine.setSpeechRate(ReadingSession.rate)
        val remaining = SleepTimer.remaining(System.currentTimeMillis(), ReadingSession.sleepEndsAt)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, SleepTimer.volume(remaining))
        }
        acceptDone = true
        val id = "$bookId:$chapter:${line.verse}"
        val spoken = engine.speak(line.text, TextToSpeech.QUEUE_FLUSH, params, id)
        if (spoken == TextToSpeech.ERROR) {
            fail("${engineLabel()} could not read this verse.", language)
            return
        }
        notify(ReadingSession.status)
    }

    private fun applyLanguage(engine: TextToSpeech, language: String): Boolean {
        val locales = when (language) {
            "he" -> listOf(Locale("he"), Locale("iw"))
            "el" -> listOf(Locale("el"))
            else -> listOf(Locale.US, Locale.ENGLISH)
        }
        val locale = locales.firstOrNull { engine.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE } ?: return false
        return engine.setLanguage(locale) >= TextToSpeech.LANG_AVAILABLE
    }

    private fun applyVoice(engine: TextToSpeech, language: String) {
        val settings = (application as BibleApp).settings
        val preference = when (language) {
            "he" -> settings.voiceHebrew
            "el" -> settings.voiceGreek
            else -> settings.voiceEnglish.ifBlank { settings.speechVoice.ifBlank { "male" } }
        }
        val options = engine.voices.orEmpty().map { voice ->
            SpeechChoice.VoiceOption(
                voice.name,
                voice.locale.language,
                offline(voice),
                SpeechChoice.genderOf(voice.name),
            )
        }
        val picked = SpeechChoice.pickVoice(options, language, preference) ?: return
        engine.voices?.firstOrNull { it.name == picked.name }?.let { engine.voice = it }
    }

    private fun offline(voice: Voice): Boolean {
        if (voice.isNetworkConnectionRequired) return false
        return TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features
    }

    private fun currentLanguage(): String =
        SpeechChoice.languageCode(original, Books.byId(bookId).testament)

    private fun engineLabel(): String {
        val id = ReadingSession.engineName
        return when (id) {
            SpeechChoice.GOOGLE -> "Google text-to-speech"
            SpeechChoice.SAMSUNG -> "Samsung text-to-speech"
            "" -> "This phone’s speech engine"
            else -> id
        }
    }

    private fun fail(message: String, language: String) {
        ReadingSession.failure = message
        ReadingSession.failureLanguage = language
        ReadingSession.status = message
        stopReading(keepFailure = true)
    }

    private fun loadChapter(): List<VerseText> {
        val app = application as BibleApp
        if (original) {
            val lang = if (Books.byId(bookId).testament == "OT") "heb" else "grc"
            return app.scripture.chapterOriginal(lang, bookId, chapter).map { VerseText(it.key, it.value) }
        }
        if (translation != MillerText.ID) return app.scripture.chapter(translation, bookId, chapter)
        val base = app.scripture.chapter(MillerText.FALLBACK, bookId, chapter)
        val own = if (BuildConfig.USER_EDITION) app.builtin.englishForChapter(bookId, chapter) else app.notes.englishForChapter(bookId, chapter)
        return base.mapNotNull { verse ->
            MillerText.resolve(own[verse.verse], verse.text)?.let { VerseText(verse.verse, it.text) }
        }
    }

    private fun advanceChapter(): Boolean {
        val book = Books.byId(bookId)
        if (chapter < book.chapters) {
            chapter += 1
            return true
        }
        val next = Books.all.firstOrNull { it.id > bookId } ?: return false
        bookId = next.id
        chapter = 1
        return true
    }

    private fun pause() {
        paused = true
        acceptDone = false
        ReadingSession.playing = false
        tts?.stop()
        notify("Paused")
    }

    private fun resume() {
        if (verses.isEmpty()) return
        paused = false
        ReadingSession.playing = true
        acquireWake()
        requestFocus()
        speakCurrent()
        handler.post(tick)
    }

    private fun skip() {
        acceptDone = false
        tts?.stop()
        index++
        paused = false
        ReadingSession.playing = true
        speakCurrent()
    }

    private fun stopReading(keepFailure: Boolean = false) {
        acceptDone = false
        paused = true
        pendingSpeak = false
        ReadingSession.playing = false
        ReadingSession.verse = 0
        if (!keepFailure) ReadingSession.status = ""
        ReadingSession.sleepEndsAt = 0L
        handler.removeCallbacks(tick)
        tts?.stop()
        releaseWake()
        abandonFocus()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun installedEngines(): List<String> {
        val intent = Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
        val names = packageManager.queryIntentServices(intent, 0).map { it.serviceInfo.packageName }.distinct()
        return SpeechChoice.engineOrder(names.ifEmpty { listOf("") })
    }

    private fun openEngine() {
        ready = false
        tts?.shutdown()
        val engine = engines.getOrNull(engineIndex).orEmpty()
        tts = if (engine.isBlank()) TextToSpeech(this, this) else TextToSpeech(this, this, engine)
    }

    private fun requestFocus() {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= 26) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setOnAudioFocusChangeListener { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS) handler.post { pause() }
                }
                .build()
            focusRequest = request
            audio.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audio.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        }
    }

    private fun abandonFocus() {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= 26) {
            focusRequest?.let { audio.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audio.abandonAudioFocus(null)
        }
    }

    private fun acquireWake() {
        val lock = wake ?: return
        if (!lock.isHeld) lock.acquire(2 * 60 * 60 * 1000L)
    }

    private fun releaseWake() {
        if (wake?.isHeld == true) wake?.release()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL, "Read aloud", NotificationManager.IMPORTANCE_LOW)
        channel.setSound(null, null)
        manager.createNotificationChannel(channel)
    }

    private fun notify(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTE_ID, notification(text))
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val pauseAction = Notification.Action.Builder(
            null,
            if (ReadingSession.playing) "Pause" else "Play",
            serviceIntent(if (ReadingSession.playing) ACTION_PAUSE else ACTION_RESUME, 1),
        ).build()
        val skipAction = Notification.Action.Builder(null, "Next verse", serviceIntent(ACTION_SKIP, 2)).build()
        val stopAction = Notification.Action.Builder(null, "Stop", serviceIntent(ACTION_STOP, 3)).build()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bible)
            .setContentTitle("Miller Family Bible")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(ReadingSession.playing)
            .addAction(pauseAction)
            .addAction(skipAction)
            .addAction(stopAction)
            .setStyle(Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun serviceIntent(action: String, request: Int): PendingIntent {
        val intent = Intent(this, ReadingService::class.java).setAction(action)
        return PendingIntent.getService(this, request, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        tts?.shutdown()
        releaseWake()
        abandonFocus()
        io.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "read-aloud"
        private const val NOTE_ID = 41
        private const val ACTION_PLAY = "play"
        private const val ACTION_PAUSE = "pause"
        private const val ACTION_RESUME = "resume"
        private const val ACTION_SKIP = "skip"
        private const val ACTION_STOP = "stop"
        private const val EXTRA_BOOK = "book"
        private const val EXTRA_CHAPTER = "chapter"
        private const val EXTRA_VERSE = "verse"
        private const val EXTRA_TRANSLATION = "translation"
        private const val EXTRA_RATE = "rate"
        private const val EXTRA_MINUTES = "minutes"
        private const val EXTRA_END_CHAPTER = "end"
        private const val EXTRA_VOICE = "voice"
        private const val EXTRA_ORIGINAL = "original"
        private const val EXTRA_NOTICE = "notice"

        fun play(
            context: Context,
            bookId: Int,
            chapter: Int,
            verse: Int,
            translation: String,
            rate: Float,
            minutes: Int,
            endOfChapter: Boolean,
            voice: String,
            original: Boolean = false,
            notice: String = "",
        ) {
            val intent = Intent(context, ReadingService::class.java).setAction(ACTION_PLAY).apply {
                putExtra(EXTRA_BOOK, bookId)
                putExtra(EXTRA_CHAPTER, chapter)
                putExtra(EXTRA_VERSE, verse)
                putExtra(EXTRA_TRANSLATION, translation)
                putExtra(EXTRA_RATE, rate)
                putExtra(EXTRA_MINUTES, minutes)
                putExtra(EXTRA_END_CHAPTER, endOfChapter)
                putExtra(EXTRA_VOICE, voice)
                putExtra(EXTRA_ORIGINAL, original)
                putExtra(EXTRA_NOTICE, notice)
            }
            context.startForegroundService(intent)
        }

        fun pause(context: Context) = send(context, ACTION_PAUSE)
        fun resume(context: Context) = send(context, ACTION_RESUME)
        fun skip(context: Context) = send(context, ACTION_SKIP)
        fun stop(context: Context) = send(context, ACTION_STOP)

        private fun send(context: Context, action: String) {
            context.startService(Intent(context, ReadingService::class.java).setAction(action))
        }
    }
}
