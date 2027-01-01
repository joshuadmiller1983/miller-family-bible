package com.millerfamily.bible.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.millerfamily.bible.ReadingSession
import com.millerfamily.bible.model.SleepTimer
import java.util.Locale

/** Speaks one original-language verse. Uses the sleep timer already running for read-aloud. */
class OriginalSpeaker(context: android.content.Context) {
    private val handler = Handler(Looper.getMainLooper())
    private var ready = false
    private var tts: TextToSpeech? = null
    private var pending: (() -> Unit)? = null
    private val tick = object : Runnable {
        override fun run() {
            if (SleepTimer.finished(System.currentTimeMillis(), ReadingSession.sleepEndsAt)) {
                tts?.stop()
                return
            }
            handler.postDelayed(this, 500)
        }
    }

    init {
        val engine = run {
            val intent = Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
            val names = context.packageManager.queryIntentServices(intent, 0).map { it.serviceInfo.packageName }
            com.millerfamily.bible.model.SpeechChoice.engineOrder(names).firstOrNull()
        }
        tts = if (engine.isNullOrBlank()) TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) pending?.invoke()
            pending = null
        } else TextToSpeech(context.applicationContext, { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) pending?.invoke()
            pending = null
        }, engine)
    }

    fun speak(text: String, language: String, rate: Float, onMissing: () -> Unit) {
        val run = fun() {
            val engine = tts ?: return
            if (SleepTimer.finished(System.currentTimeMillis(), ReadingSession.sleepEndsAt)) return
            val locale = availableLocale(engine, language)
            if (locale == null) {
                onMissing()
                return
            }
            engine.language = locale
            engine.setSpeechRate(rate)
            val volume = SleepTimer.volume(SleepTimer.remaining(System.currentTimeMillis(), ReadingSession.sleepEndsAt))
            val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume) }
            engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    ReadingSession.originalSpeaking = true
                }
                override fun onDone(utteranceId: String?) {
                    ReadingSession.originalSpeaking = false
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    ReadingSession.originalSpeaking = false
                }
            })
            ReadingSession.stopOriginal = { stop() }
            ReadingSession.originalSpeaking = true
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "original")
            handler.removeCallbacks(tick)
            handler.post(tick)
        }
        if (ready) run() else pending = run
    }

    fun stop() {
        handler.removeCallbacks(tick)
        tts?.stop()
        ReadingSession.originalSpeaking = false
    }

    fun shutdown() {
        stop()
        if (ReadingSession.stopOriginal != null) ReadingSession.stopOriginal = null
        tts?.shutdown()
        tts = null
    }

    private fun availableLocale(engine: TextToSpeech, language: String): Locale? {
        val locales = if (language == "heb") listOf(Locale("he"), Locale("iw")) else listOf(Locale("el"))
        return locales.firstOrNull { engine.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE }
    }
}

@Composable
fun SpeakOriginalButton(text: String, language: String) {
    val context = LocalContext.current
    val bible = app()
    val speaker = remember { OriginalSpeaker(context) }
    var missing by remember { mutableStateOf(false) }
    DisposableEffect(speaker) { onDispose { speaker.shutdown() } }
    val languageName = if (language == "heb") "Hebrew" else "Greek"
    TextButton(
        onClick = {
            speaker.speak(text, language, bible.settings.speechRate) { missing = true }
        },
        modifier = androidx.compose.ui.Modifier.semantics {
            contentDescription = "Read this $languageName aloud. Pronunciation is modern."
        },
    ) { Text("Speak") }
    if (ReadingSession.originalSpeaking) {
        TextButton(
            onClick = { ReadingSession.stopOriginal?.invoke() },
            modifier = androidx.compose.ui.Modifier.semantics { contentDescription = "Stop reading aloud" },
        ) { Text("Stop") }
    }
    Text("Modern pronunciation.", style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
    if (missing) {
        AlertDialog(
            onDismissRequest = { missing = false },
            title = { Text("No $languageName voice yet") },
            text = {
                Text("This phone doesn't have a $languageName voice installed. Android can download one. The reading uses a modern pronunciation, not an ancient one.")
            },
            confirmButton = {
                TextButton(onClick = {
                    missing = false
                    context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Install voice data") }
            },
            dismissButton = { TextButton(onClick = { missing = false }) { Text("Not now") } },
        )
    }
}
