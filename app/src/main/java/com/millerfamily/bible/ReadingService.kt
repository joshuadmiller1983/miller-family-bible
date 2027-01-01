package com.millerfamily.bible

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.millerfamily.bible.data.VerseText
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.MillerText
import com.millerfamily.bible.model.SleepTimer
import java.util.Locale
import java.util.concurrent.Executors

object ReadingSession {
    var bookId by mutableStateOf(0)
    var chapter by mutableStateOf(0)
    var verse by mutableStateOf(0)
    var playing by mutableStateOf(false)
    var status by mutableStateOf("")
    var voices by mutableStateOf<List<String>>(emptyList())
    var sleepEndsAt by mutableStateOf(0L)
    var stopAtChapterEnd by mutableStateOf(false)
    var rate by mutableStateOf(1f)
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
    private var verses = emptyList<com.millerfamily.bible.data.VerseText>()
    private var wake: PowerManager.WakeLock? = null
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
        tts = TextToSpeech(this, this)
        val power = getSystemService(POWER_SERVICE) as PowerManager
        wake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "millerbible:read")
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (!ready) {
            ReadingSession.status = "Speech isn’t available on this phone."
            return
        }
        tts?.language = Locale.US
        val names = tts?.voices?.map { it.name }?.sorted().orEmpty()
        ReadingSession.voices = names
        val chosen = (application as BibleApp).settings.speechVoice
        names.firstOrNull { it == chosen }?.let { name ->
            tts?.voice = tts?.voices?.firstOrNull { it.name == name }
        }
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
                handler.post { ReadingSession.status = "Reading stopped." }
            }
        })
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
        originBook = bookId
        originChapter = chapter
        ReadingSession.rate = intent.getFloatExtra(EXTRA_RATE, 1f)
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 0)
        ReadingSession.stopAtChapterEnd = intent.getBooleanExtra(EXTRA_END_CHAPTER, false)
        ReadingSession.sleepEndsAt = if (minutes > 0) SleepTimer.endsAt(System.currentTimeMillis(), minutes) else 0L
        val voice = intent.getStringExtra(EXTRA_VOICE).orEmpty()
        if (voice.isNotBlank()) {
            tts?.voice = tts?.voices?.firstOrNull { it.name == voice }
        }
        startForeground(NOTE_ID, notification("Starting…"))
        acquireWake()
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
            ReadingSession.status = "Speech isn’t ready yet."
            return
        }
        engine.setSpeechRate(ReadingSession.rate)
        val remaining = SleepTimer.remaining(System.currentTimeMillis(), ReadingSession.sleepEndsAt)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, SleepTimer.volume(remaining))
        }
        acceptDone = true
        val id = "$bookId:$chapter:${line.verse}"
        engine.speak(line.text, TextToSpeech.QUEUE_FLUSH, params, id)
        notify(ReadingSession.status)
    }

    private fun loadChapter(): List<VerseText> {
        val app = application as BibleApp
        if (translation != MillerText.ID) return app.scripture.chapter(translation, bookId, chapter)
        val base = app.scripture.chapter(MillerText.FALLBACK, bookId, chapter)
        val own = app.notes.englishForChapter(bookId, chapter)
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

    private fun stopReading() {
        acceptDone = false
        paused = true
        ReadingSession.playing = false
        ReadingSession.verse = 0
        ReadingSession.status = ""
        ReadingSession.sleepEndsAt = 0L
        handler.removeCallbacks(tick)
        tts?.stop()
        releaseWake()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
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
