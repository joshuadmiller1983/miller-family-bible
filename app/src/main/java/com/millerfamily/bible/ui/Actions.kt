package com.millerfamily.bible.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.navigation.NavHostController
import com.millerfamily.bible.model.ScriptureRef
import java.io.File

fun openScripture(nav: NavHostController, ref: ScriptureRef) {
    val end = ref.endVerse ?: 0
    val version = Uri.encode(ref.versionName.orEmpty())
    nav.navigate(
        "verse/${ref.bookId}/${ref.chapter}/${ref.verse}?lxx=${ref.lxx}&end=$end&version=$version",
    )
}

object TextImportSession {
    var raw: String = ""
    var label: String = "Clipboard"
    var generation: Int = 0

    fun set(text: String, source: String) {
        raw = text
        label = source
        generation += 1
    }
}

object ImportSession {
    var raw: String = ""
    var label: String = "Clipboard"
    var generation: Int = 0
    var awaitingClipboard: Boolean = false

    fun beginClipboardRead() {
        raw = ""
        label = "Clipboard"
        awaitingClipboard = true
        generation += 1
    }

    fun set(text: String, source: String) {
        raw = text
        label = source
        awaitingClipboard = false
        generation += 1
    }

    fun completeClipboardRead(text: String) {
        raw = text
        label = "Clipboard"
        awaitingClipboard = false
    }
}

fun readClipboard(context: Context): String {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = try {
        manager.primaryClip
    } catch (_: SecurityException) {
        null
    } ?: return ""
    if (clip.itemCount == 0) return ""
    val parts = mutableListOf<String>()
    for (index in 0 until clip.itemCount) {
        val item = clip.getItemAt(index)
        val plain = item.text?.toString()?.trim().orEmpty()
        val html = item.htmlText?.let { stripHtml(it) }?.trim().orEmpty()
        val coerced = try {
            item.coerceToText(context)?.toString()?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }
        val best = when {
            html.length > plain.length + 40 -> html
            plain.isNotEmpty() -> plain
            html.isNotEmpty() -> html
            coerced.isNotEmpty() -> stripHtml(coerced)
            else -> ""
        }
        if (best.isNotEmpty()) parts += best
    }
    return parts.joinToString("\n\n")
}

fun stripHtml(html: String): String {
    return html
        .replace(Regex("(?i)<\\s*br\\s*/?>"), "\n")
        .replace(Regex("(?i)</\\s*p\\s*>"), "\n")
        .replace(Regex("(?i)</\\s*(div|li|tr|h[1-6])\\s*>"), "\n")
        .replace(Regex("(?i)<\\s*li[^>]*>"), "\n")
        .replace(Regex("<[^>\\n]+>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace(Regex("&#(\\d+);")) { match ->
            match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: match.value
        }
}

fun copyText(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

fun shareTextFile(context: Context, filename: String, mime: String, text: String, title: String) {
    val dir = File(context.cacheDir, "notes").apply { mkdirs() }
    val file = File(dir, filename)
    file.writeText(text)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Miller Family Bible notes")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, title))
}

fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

fun translationChoices(): List<Pair<String, String>> = listOf(
    "mft" to "Miller",
    "bsb" to "BSB",
    "web" to "WEB",
    "kjv" to "KJV",
)

fun translationName(id: String): String = when (id) {
    "mft" -> "Miller Family Translation"
    "web" -> "World English Bible"
    "kjv" -> "King James Version"
    else -> "Berean Standard Bible"
}

fun translationAbbr(id: String): String = when (id) {
    "mft" -> "Miller"
    "web" -> "WEB"
    "kjv" -> "KJV"
    else -> "BSB"
}
