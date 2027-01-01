package com.millerfamily.bible.ui

import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.millerfamily.bible.ReadingSession

fun openSpeechSettings(context: android.content.Context) {
    val settings = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val install = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val target = when {
        settings.resolveActivity(context.packageManager) != null -> settings
        install.resolveActivity(context.packageManager) != null -> install
        else -> fallback
    }
    context.startActivity(target)
}

@Composable
fun ListenFailureDialog(onEnglish: () -> Unit) {
    val context = LocalContext.current
    if (ReadingSession.failure.isBlank()) return
    val language = ReadingSession.failureLanguage
    AlertDialog(
        onDismissRequest = { ReadingSession.failure = "" },
        title = { Text("Listen could not start") },
        text = { Text(ReadingSession.failure) },
        confirmButton = {
            TextButton(onClick = {
                ReadingSession.failure = ""
                openSpeechSettings(context)
            }) { Text("Open speech settings") }
        },
        dismissButton = {
            if (language == "he" || language == "el") {
                TextButton(onClick = {
                    ReadingSession.failure = ""
                    onEnglish()
                }) { Text("Listen in English") }
            } else {
                TextButton(onClick = { ReadingSession.failure = "" }) { Text("Close") }
            }
        },
    )
}

@Composable
fun ListenHelpScreen(nav: NavHostController) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        SimpleBar("Listen help") { nav.popBackStack() }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("If Listen does not start, check these.", style = MaterialTheme.typography.titleMedium)
            Text("1. Open speech settings and make sure a speech engine is installed and turned on. Google text-to-speech is preferred when it is installed. Samsung text-to-speech is used when Google is not available.")
            Text("2. Download the English voice. Hebrew and Greek are optional. Aramaic is read with the Hebrew voice. Original-language pronunciation is a modern approximation.")
            Text("3. Turn the media volume up. Listen uses the media volume, not the ringtone volume.")
            Text("4. Notifications are only needed for lock-screen controls. Listen still starts if notifications are denied.")
            Text("5. On a Samsung phone, open Settings, Apps, Miller Family Bible, Battery, and choose Unrestricted. Also remove the app from Sleeping apps and Deep sleeping apps.")
            Text("Voice: Male is preferred for Hebrew, Aramaic, and Greek when an offline male voice is installed. If that voice is missing, another offline voice is used. Download more voices from speech settings.")
            Button(onClick = { openSpeechSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                Text("Open speech settings")
            }
        }
    }
}

@Composable
fun VoiceSettings() {
    val bible = app()
    Text("Listen settings", style = MaterialTheme.typography.titleMedium)
    Text("Male, Female, or a saved voice. Only offline voices are used. Download more voices from speech settings.")
    listOf("en" to "English", "he" to "Hebrew and Aramaic", "el" to "Greek").forEach { (code, label) ->
        val current = when (code) {
            "he" -> bible.settings.voiceHebrew
            "el" -> bible.settings.voiceGreek
            else -> bible.settings.voiceEnglish
        }
        Text(label)
        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = current == "male", onClick = { bible.settings.chooseVoice(code, "male") }, label = { Text("Male") })
            FilterChip(selected = current == "female", onClick = { bible.settings.chooseVoice(code, "female") }, label = { Text("Female") })
        }
    }
}
