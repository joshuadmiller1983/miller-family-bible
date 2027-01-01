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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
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
            val stored = if (com.millerfamily.bible.BuildConfig.USER_EDITION) bible.builtin.get(bookId, chapter, verse) else bible.notes.get(bookId, chapter, verse)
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(book.cite(chapter, verse), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                startListen(context, bible, bookId, chapter, verse, minutes, endChapter)
            }) { Text("Play") }
        }
        Text(english, style = scriptureStyle())
        var highlightOpen by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { highlightOpen = !highlightOpen }) { Text("Highlight") }
        }
        if (highlightOpen) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HighlightPalette.forEach { (name, color) ->
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(color)
                            .clickable {
                                bible.notes.putMark("highlight", bookId, chapter, verse, name)
                                NotesRefresh.bump()
                                highlightOpen = false
                            },
                    )
                }
                TextButton(onClick = {
                    bible.notes.deleteMark("highlight", bookId, chapter, verse)
                    NotesRefresh.bump()
                    highlightOpen = false
                }) { Text("None") }
            }
        }
        if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
            UserVerseNotes(nav, bookId, chapter, verse)
        }
        if (!com.millerfamily.bible.BuildConfig.USER_EDITION) Button(
            onClick = {
                val needsPermission = Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                if (needsPermission) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else if (ReadingSession.playing && ReadingSession.bookId == bookId && ReadingSession.chapter == chapter) ReadingService.pause(context)
                else startListen(context, bible, bookId, chapter, verse, minutes, endChapter)
            },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Listen from this verse" },
        ) { Text(if (ReadingSession.playing && ReadingSession.bookId == bookId && ReadingSession.chapter == chapter) "Pause" else "Listen") }
        if (!com.millerfamily.bible.BuildConfig.USER_EDITION) {
        if (ReadingSession.bookId == bookId && ReadingSession.chapter == chapter && ReadingSession.verse > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { ReadingService.skip(context) }) { Text("Next verse") }
                TextButton(onClick = { ReadingService.stop(context) }) { Text("Stop") }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.5f, 0.6f, 0.7f, 0.8f, 1f, 1.2f, 1.5f).forEach { rate ->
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
        }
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
        TextButton(onClick = { nav.navigate("parallel/$bookId/$chapter") }) { Text("Compare two texts") }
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
            Text(if (com.millerfamily.bible.BuildConfig.USER_EDITION) "Study notes" else "Notes", style = MaterialTheme.typography.titleMedium)
            NoteLine("Parallels", stored.synoptic)
            if (!com.millerfamily.bible.BuildConfig.USER_EDITION) {
                NoteLine("Historical sense", stored.narrative)
                NoteLine("Variants", stored.notableVariants)
                NoteLine("English", stored.englishTranslation)
            }
            if (FamilyExperience.showsImportTools(bible.settings.developerMode)) {
                TextButton(onClick = { nav.navigate("editor/$bookId/$chapter/$verse") }) { Text("Edit notes") }
            }
        }
        if (com.millerfamily.bible.BuildConfig.USER_EDITION && refs.isNotEmpty()) {
            Text("Cross-references", style = MaterialTheme.typography.titleMedium)
            refs.forEach { ref ->
                TextButton(onClick = { VersePeek.open(ref.bookId, ref.chapter, ref.verse) }) {
                    Text(Books.byId(ref.bookId).cite(ref.chapter, ref.verse))
                }
            }
        }
        if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
            note?.let { stored ->
                NoteLine("Historical sense", stored.narrative)
                NoteLine("Variants", stored.notableVariants)
                NoteLine("English", stored.englishTranslation)
            }
        }
        if (!com.millerfamily.bible.BuildConfig.USER_EDITION && refs.isNotEmpty()) {
            Text("Cross-references", style = MaterialTheme.typography.titleMedium)
            refs.forEach { ref ->
                TextButton(onClick = { VersePeek.open(ref.bookId, ref.chapter, ref.verse) }) {
                    Text(Books.byId(ref.bookId).cite(ref.chapter, ref.verse))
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
        if (!com.millerfamily.bible.BuildConfig.USER_EDITION && note?.hasContent() == true) {
            TextButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.semantics { contentDescription = "Delete notes for ${book.cite(chapter, verse)}" },
            ) { Text("Delete notes for this verse") }
        }
        if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
            UserListenControls(bookId, chapter, verse, minutes, endChapter, custom, { custom = it }, { minutes = it }, { endChapter = it })
        }
    }
}

@Composable
private fun UserVerseNotes(nav: NavHostController, bookId: Int, chapter: Int, verse: Int) {
    val context = LocalContext.current
    val bible = app()
    var mine by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var shared by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var confirm by remember { mutableStateOf(false) }
    val receive = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
        val pack = com.millerfamily.bible.model.SharedNotesFile.parse(text)
        if (pack != null) {
            pack.notes.forEach { bible.notes.putSharedNote(it.bookId, it.chapter, it.verse, pack.author, it.body) }
            shared = bible.notes.sharedNotes(bookId, chapter, verse)
            toast(context, "Saved ${pack.notes.size} shared notes.")
        } else {
            val message = importStudyFile(context, uri)
            toast(context, message)
            shared = bible.notes.sharedNotes(bookId, chapter, verse)
        }
    }
    OnResume("user-notes-$bookId-$chapter-$verse") {
        mine = withContext(Dispatchers.IO) { bible.notes.userNote(bookId, chapter, verse) }
        val fileNotes = withContext(Dispatchers.IO) { bible.notes.sharedNotes(bookId, chapter, verse) }
        val studyNotes = withContext(Dispatchers.IO) {
            bible.notes.visibleStudyNotes(bookId, chapter, verse, bible.settings.hiddenAuthors)
                .filter { it.authorId != bible.settings.authorId }
                .map { it.authorName.ifBlank { "Someone" } to it.body() }
        }
        shared = fileNotes + studyNotes
        draft = mine
    }
    val noteFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable {
                draft = mine
                editing = true
            }
            .semantics {
                contentDescription = if (mine.isBlank()) "Your Notes. Tap to add a note." else "Your Notes. Tap to edit."
            }
            .padding(vertical = 4.dp),
    ) {
        Text("Your Notes", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (mine.isBlank()) {
            Text("Tap to add a note", color = MaterialTheme.colorScheme.primary)
        } else {
            Text(mine)
            Text("Tap to edit", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
    if (editing) {
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(Books.byId(bookId).cite(chapter, verse)) },
            text = {
                Column {
                    Text(bible.scripture.verse("bsb", bookId, chapter, verse).orEmpty(), style = scriptureStyle())
                    androidx.compose.runtime.LaunchedEffect(editing) { noteFocus.requestFocus() }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.fillMaxWidth().focusRequester(noteFocus),
                        label = { Text("Your Notes") },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    bible.notes.saveUserNote(bookId, chapter, verse, draft.trim())
                    mine = draft.trim()
                    editing = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
    Text("Shared Notes", style = MaterialTheme.typography.titleMedium)
    if (shared.isEmpty()) Text("No shared notes on this verse.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    shared.forEach { (author, body) ->
        Text(author, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
        Text(body)
    }
    TextButton(onClick = {
        val body = bible.notes.userNote(bookId, chapter, verse)
        if (body.isBlank()) {
            toast(context, "Write Your Notes before sharing.")
        } else {
            val json = com.millerfamily.bible.model.SharedNotesFile.toJson(
                bible.settings.displayName.ifBlank { "A reader" },
                listOf(com.millerfamily.bible.model.SharedNotesFile.Entry(bookId, chapter, verse, body)),
            )
            shareTextFile(context, "shared-notes.json", "application/json", json, "Share notes")
        }
    }) { Text("Share my notes") }
    TextButton(onClick = { receive.launch(arrayOf("application/json", "application/octet-stream", "text/*", "application/vnd.millerfamily.study")) }) {
        Text("Receive shared notes")
    }
    if (mine.isNotBlank() || shared.isNotEmpty()) {
        TextButton(onClick = { confirm = true }) { Text("Delete Your Notes and Shared Notes") }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete Your Notes and Shared Notes?") },
            text = { Text("This removes only your note and shared notes on ${Books.byId(bookId).cite(chapter, verse)}. The built-in study notes stay.") },
            confirmButton = {
                TextButton(onClick = {
                    bible.notes.deleteUserNote(bookId, chapter, verse)
                    bible.notes.deleteSharedNotes(bookId, chapter, verse)
                    bible.notes.deleteOthersStudyNotes(bookId, chapter, verse, bible.settings.authorId)
                    mine = ""
                    shared = emptyList()
                    confirm = false
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserListenControls(
    bookId: Int,
    chapter: Int,
    verse: Int,
    minutes: Int,
    endChapter: Boolean,
    custom: String,
    onCustom: (String) -> Unit,
    onMinutes: (Int) -> Unit,
    onEnd: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val bible = app()
    var choose by remember { mutableStateOf(false) }
    Button(onClick = { choose = true }, modifier = Modifier.fillMaxWidth()) { Text("Listen") }
    if (ReadingSession.playing || ReadingSession.bookId != 0) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ReadingSession.playing) OutlinedButton(onClick = { ReadingService.pause(context) }) { Text("Pause") }
            OutlinedButton(onClick = { ReadingService.skip(context) }) { Text("Next verse") }
            Button(
                onClick = { ReadingService.stop(context) },
                modifier = Modifier.semantics { contentDescription = "Stop reading aloud" },
            ) { Text("Stop") }
        }
    }
    if (choose) {
        AlertDialog(
            onDismissRequest = { choose = false },
            title = { Text("Listen in") },
            text = { Text("Choose the original language or English.") },
            confirmButton = {
                TextButton(onClick = {
                    choose = false
                    startListen(context, bible, bookId, chapter, verse, minutes, endChapter, original = false)
                }) { Text("English") }
            },
            dismissButton = {
                TextButton(onClick = {
                    choose = false
                    startListen(context, bible, bookId, chapter, verse, minutes, endChapter, original = true)
                }) { Text("Original Language") }
            },
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(0.5f, 0.6f, 0.7f, 0.8f, 1f, 1.2f, 1.5f).forEach { rate ->
            FilterChip(selected = bible.settings.speechRate == rate, onClick = { bible.settings.chooseSpeechRate(rate) }, label = { Text("${rate}×") })
        }
    }
    Text("Sleep timer", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(0 to "Off", 10 to "10", 15 to "15", 30 to "30", 45 to "45", 60 to "60").forEach { (value, label) ->
            FilterChip(selected = minutes == value && !endChapter, onClick = { onMinutes(value); onEnd(false) }, label = { Text(label) })
        }
        FilterChip(selected = endChapter, onClick = { onEnd(true); onMinutes(0) }, label = { Text("End of chapter") })
    }
    OutlinedTextField(
        value = custom,
        onValueChange = {
            val digits = it.filter { ch -> ch.isDigit() }.take(3)
            onCustom(digits)
            digits.toIntOrNull()?.let(onMinutes)
            onEnd(false)
        },
        label = { Text("Custom minutes") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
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
