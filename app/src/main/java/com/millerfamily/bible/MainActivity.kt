package com.millerfamily.bible

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.millerfamily.bible.model.ScriptureRef
import com.millerfamily.bible.ui.MillerApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MillerApp(
                app = application as BibleApp,
                initialLink = linkOf(intent),
                studyUri = studyOf(intent),
            )
        }
    }
}

private fun studyOf(intent: Intent?): Uri? {
    if (intent?.action != Intent.ACTION_VIEW) return null
    val data = intent.data ?: return null
    if (data.scheme == "millerbible") return null
    val name = data.lastPathSegment.orEmpty()
    val type = intent.type.orEmpty()
    val known = name.endsWith(".mfbstudy", ignoreCase = true) ||
        name.endsWith(".mfbnotes", ignoreCase = true) ||
        name.endsWith(".mfbplan", ignoreCase = true) ||
        type == "application/vnd.millerfamily.study" ||
        type == "application/vnd.millerfamily.notes" ||
        type == "application/vnd.millerfamily.plan" ||
        type == "application/json"
    return if (known) data else null
}

private fun linkOf(intent: Intent?): ScriptureRef? {
    val data = intent?.data ?: return null
    if (data.scheme != "millerbible" || data.host != "verse") return null
    val parts = data.pathSegments
    if (parts.size < 3) return null
    val book = parts[0].toIntOrNull() ?: return null
    val chapter = parts[1].toIntOrNull() ?: return null
    val verse = parts[2].toIntOrNull() ?: return null
    return ScriptureRef(book, chapter, verse, lxx = data.getQueryParameter("lxx") == "1")
}
