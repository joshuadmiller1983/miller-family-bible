package com.millerfamily.bible.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import com.millerfamily.bible.ReadingService
import com.millerfamily.bible.ReadingSession
import com.millerfamily.bible.data.CrossRef
import com.millerfamily.bible.data.OriginalText
import com.millerfamily.bible.data.WordToken
import com.millerfamily.bible.data.NotesRepository
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.FamilyExperience
import com.millerfamily.bible.model.NoteDelete
import com.millerfamily.bible.model.NoteRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VerseSheet(
    nav: NavHostController,
    bookId: Int,
    chapter: Int,
    verse: Int,
    onOpenVerse: (bookId: Int, chapter: Int, verse: Int) -> Unit,
    onDeleted: (DeletedNotes) -> Unit,
) {
    val context = LocalContext.current
    val bible = app()
    val book = Books.byId(bookId)
    var english by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<NoteRecord?>(null) }
    var greek by remember { mutableStateOf<OriginalText?>(null) }
    var hebrew by remember { mutableStateOf<OriginalText?>(null) }
    var greekWords by remember { mutableStateOf<List<WordToken>>(emptyList()) }
    var hebrewWords by remember { mutableStateOf<List<WordToken>>(emptyList()) }
    var refs by remember { mutableStateOf<List<CrossRef>>(emptyList()) }
    var bookmarked by remember { mutableStateOf(false) }
    var minutes by remember { mutableStateOf(0) }
    var endChapter by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }
    var showOriginal by remember { mutableStateOf(false) }
    var inKjv by remember { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListen(context, bible, bookId, chapter, verse, minutes, endChapter)
    }
    OnResume("$bookId-$chapter-$verse-${bible.settings.translation}") {
        val loaded = withContext(Dispatchers.IO) {
            val scriptureId = if (bible.settings.translation == "mft") "bsb" else bible.settings.translation
            val base = bible.scripture.verse(scriptureId, bookId, chapter, verse)
            val stored = bible.notes.get(bookId, chapter, verse)
            val resolved = if (bible.settings.translation == "mft") {
                com.millerfamily.bible.model.MillerText.resolve(stored?.englishTranslation, base)?.text
            } else {
                base
            }
            SheetLoad(
                text = resolved.orEmpty(),
                note = stored,
                greek = if (book.testament == "NT") bible.scripture.original("grc", bookId, chapter, verse) else null,
                hebrew = if (book.testament == "OT") bible.scripture.original("heb", bookId, chapter, verse) else null,
                greekWords = if (book.testament == "NT") bible.study.words("grc", bookId, chapter, verse) else emptyList(),
                hebrewWords = if (book.testament == "OT") bible.study.words("heb", bookId, chapter, verse) else emptyList(),
                refs = bible.study.crossReferences(bookId, chapter, verse, 16),
                marked = bible.notes.marks("bookmark").any { it.bookId == bookId && it.chapter == chapter && it.verse == verse },
                inKjv = bible.scripture.verse("kjv", bookId, chapter, verse) != null,
            )
        }
        english = loaded.text
        note = loaded.note
        greek = loaded.greek
        hebrew = loaded.hebrew
        greekWords = loaded.greekWords
        hebrewWords = loaded.hebrewWords
        refs = loaded.refs
        bookmarked = loaded.marked
        inKjv = loaded.inKjv
    }
    if (confirmDelete && note != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete notes for ${book.cite(chapter, verse)}?") },
            text = {
                Text(
                    if (inKjv) "This removes the imported text for this verse. A freeform note, highlight, or bookmark stays."
                    else "This verse is not in the KJV numbering, so the whole entry is removed and it disappears from the chapter.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val stored = note ?: return@TextButton
                    val plan = NoteDelete.plan(stored, inKjv)
                    val highlight = bible.notes.markColor(bookId, chapter, verse)
                    val marked = bookmarked
                    if (plan.clearMarks) {
                        bible.notes.deleteMark("highlight", bookId, chapter, verse)
                        bible.notes.deleteMark("bookmark", bookId, chapter, verse)
                    }
                    if (plan.removeRow) bible.notes.delete(bookId, chapter, verse)
                    else bible.notes.save(plan.kept ?: stored)
                    confirmDelete = false
                    onDeleted(
                        DeletedNotes(
                            note = stored,
                            highlight = highlight,
                            bookmarked = marked,
                            clearedMarks = plan.clearMarks,
                            reference = book.cite(chapter, verse),
                        ),
                    )
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(book.cite(chapter, verse), style = MaterialTheme.typography.headlineMedium)
        Text(english, style = scriptureStyle())
        Button(
            onClick = {
                val needsPermission = Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                if (needsPermission) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else if (ReadingSession.playing && ReadingSession.bookId == bookId && ReadingSession.chapter == chapter) ReadingService.pause(context)
                else startListen(context, bible, bookId, chapter, verse, minutes, endChapter)
            },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Listen from this verse" },
        ) { Text(if (ReadingSession.playing && ReadingSession.bookId == bookId && ReadingSession.chapter == chapter) "Pause" else "Listen") }
        if (ReadingSession.bookId == bookId && ReadingSession.chapter == chapter && ReadingSession.verse > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { ReadingService.skip(context) }) { Text("Next verse") }
                TextButton(onClick = { ReadingService.stop(context) }) { Text("Stop") }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.8f, 1f, 1.2f, 1.5f).forEach { rate ->
                FilterChip(
                    selected = bible.settings.speechRate == rate,
                    onClick = { bible.settings.chooseSpeechRate(rate) },
                    label = { Text("${rate}×") },
                )
            }
        }
        Text("Sleep timer", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "Off", 10 to "10", 15 to "15", 30 to "30", 45 to "45", 60 to "60").forEach { (value, label) ->
                FilterChip(selected = minutes == value && !endChapter, onClick = { minutes = value; endChapter = false }, label = { Text(label) })
            }
            FilterChip(selected = endChapter, onClick = { endChapter = true; minutes = 0 }, label = { Text("End of chapter") })
        }
        OutlinedTextField(
            value = custom,
            onValueChange = {
                custom = it.filter { ch -> ch.isDigit() }.take(3)
                minutes = custom.toIntOrNull() ?: minutes
                endChapter = false
            },
            label = { Text("Custom minutes") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Text("Translation", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            translationChoices().forEach { (id, label) ->
                FilterChip(
                    selected = bible.settings.translation == id,
                    onClick = { bible.settings.chooseTranslation(id) },
                    label = { Text(label) },
                )
            }
        }
        TextButton(onClick = { nav.navigate("parallel/$bookId/$chapter") }) { Text("Two texts") }
        TextButton(onClick = { showOriginal = !showOriginal }) {
            Text(if (showOriginal) "Hide Greek and Hebrew" else "Greek and Hebrew")
        }
        if (showOriginal) {
            greek?.let { text ->
                Text("Greek", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                SpeakOriginalButton(text.text, "grc")
                WordLine("grc", text.text, greekWords) { pos -> nav.navigate("word/grc/$bookId/$chapter/$verse/$pos") }
            }
            hebrew?.let { text ->
                Text("Hebrew", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                SpeakOriginalButton(text.text, "heb")
                WordLine("heb", text.text, hebrewWords) { pos -> nav.navigate("word/heb/$bookId/$chapter/$verse/$pos") }
            }
            if (greek == null && hebrew == null) Text("No original-language text for this verse.")
        }
        note?.takeIf { it.hasContent() }?.let { stored ->
            Text("Notes", style = MaterialTheme.typography.titleMedium)
            NoteLine("Parallels", stored.synoptic)
            NoteLine("Historical sense", stored.narrative)
            NoteLine("Variants", stored.notableVariants)
            NoteLine("English", stored.englishTranslation)
            if (FamilyExperience.showsImportTools(bible.settings.developerMode)) {
                TextButton(onClick = { nav.navigate("editor/$bookId/$chapter/$verse") }) { Text("Edit notes") }
            }
        }
        if (refs.isNotEmpty()) {
            Text("Cross-references", style = MaterialTheme.typography.titleMedium)
            refs.forEach { ref ->
                TextButton(onClick = { onOpenVerse(ref.bookId, ref.chapter, ref.verse) }) {
                    Text("${Books.byId(ref.bookId).cite(ref.chapter, ref.verse)} · ${ref.votes}")
                }
            }
        }
        Text("Highlight", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HighlightPalette.forEach { (name, color) ->
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(color)
                        .semantics { contentDescription = "Highlight $name" }
                        .clickable { bible.notes.putMark("highlight", bookId, chapter, verse, name) },
                )
            }
            TextButton(onClick = { bible.notes.deleteMark("highlight", bookId, chapter, verse) }) { Text("Clear") }
        }
        TextButton(onClick = {
            if (bookmarked) bible.notes.deleteMark("bookmark", bookId, chapter, verse) else bible.notes.putMark("bookmark", bookId, chapter, verse, "gold")
            bookmarked = !bookmarked
        }) { Text(if (bookmarked) "Remove bookmark" else "Bookmark") }
        TextButton(onClick = { nav.navigate("studies") }) { Text("Studies") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val clip = context.getSystemService(ClipboardManager::class.java)
                clip.setPrimaryClip(ClipData.newPlainText(book.cite(chapter, verse), "${book.cite(chapter, verse)} $english"))
                toast(context, "Copied.")
            }) { Text("Copy") }
            OutlinedButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${book.cite(chapter, verse)}\n$english")
                }
                context.startActivity(Intent.createChooser(send, "Share verse"))
            }) { Text("Share") }
            TextButton(onClick = { shareVerseImage(context, book.cite(chapter, verse), english, "leather") }) { Text("Picture") }
        }
        if (note?.hasContent() == true) {
            TextButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.semantics { contentDescription = "Delete notes for ${book.cite(chapter, verse)}" },
            ) { Text("Delete notes for this verse") }
        }
    }
}

data class DeletedNotes(
    val note: NoteRecord,
    val highlight: String?,
    val bookmarked: Boolean,
    val clearedMarks: Boolean,
    val reference: String,
) {
    fun restore(notes: NotesRepository) {
        notes.save(note)
        if (!clearedMarks) return
        if (highlight != null) notes.putMark("highlight", note.bookId, note.chapter, note.verse, highlight)
        if (bookmarked) notes.putMark("bookmark", note.bookId, note.chapter, note.verse, "gold")
    }
}

object NotesRefresh {
    var generation by androidx.compose.runtime.mutableStateOf(0)
        private set

    fun bump() {
        generation++
    }
}

@Composable
private fun NoteLine(title: String, body: String) {
    if (body.isBlank()) return
    Text(title, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
    Text(body)
}

private data class SheetLoad(
    val text: String,
    val note: NoteRecord?,
    val greek: OriginalText?,
    val hebrew: OriginalText?,
    val greekWords: List<WordToken>,
    val hebrewWords: List<WordToken>,
    val refs: List<CrossRef>,
    val marked: Boolean,
    val inKjv: Boolean,
)
