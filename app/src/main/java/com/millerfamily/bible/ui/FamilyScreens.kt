package com.millerfamily.bible.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.navigation.NavHostController
import com.millerfamily.bible.BibleApp
import com.millerfamily.bible.BuildConfig
import com.millerfamily.bible.ReadingService
import com.millerfamily.bible.ReadingSession
import com.millerfamily.bible.data.MarkRow
import com.millerfamily.bible.data.SermonRow
import com.millerfamily.bible.data.StoredStudyNote
import com.millerfamily.bible.data.StudyRow
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.Connections
import com.millerfamily.bible.model.JumpTarget
import com.millerfamily.bible.model.NoteRecord
import com.millerfamily.bible.model.SermonPassage
import com.millerfamily.bible.model.SermonSection
import com.millerfamily.bible.model.SermonText
import com.millerfamily.bible.model.SharedNote
import com.millerfamily.bible.model.StudyCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

val HighlightPalette = listOf(
    "gold" to Color(0x66C4A35A),
    "wine" to Color(0x668C3A4C),
    "olive" to Color(0x663D6B4F),
    "sky" to Color(0x663D6F8C),
    "rose" to Color(0x66A85A6A),
)

fun highlightColor(name: String): Color = HighlightPalette.firstOrNull { it.first == name }?.second ?: HighlightPalette.first().second

fun authorColor(authorId: String): Color {
    val colors = listOf(Color(0xFF8C3A4C), Color(0xFF3D6B4F), Color(0xFF3D6F8C), Color(0xFF8A5A2B), Color(0xFF6A4C93))
    return colors[Math.floorMod(authorId.hashCode(), colors.size)]
}

@Composable
fun ReadingBar(bookId: Int, chapter: Int, firstVerse: Int) {
    val context = LocalContext.current
    val bible = app()
    var minutes by remember { mutableStateOf(0) }
    var endChapter by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListen(context, bible, bookId, chapter, firstVerse, minutes, endChapter)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (ReadingSession.status.isNotBlank()) {
            Text(ReadingSession.status, color = MaterialTheme.colorScheme.primary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val startVerse = if (ReadingSession.bookId == bookId && ReadingSession.chapter == chapter && ReadingSession.verse > 0) {
                    ReadingSession.verse
                } else {
                    firstVerse
                }
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else if (ReadingSession.playing && ReadingSession.bookId == bookId && ReadingSession.chapter == chapter) {
                    ReadingService.pause(context)
                } else if (!ReadingSession.playing && ReadingSession.bookId == bookId && ReadingSession.verse > 0) {
                    ReadingService.resume(context)
                } else {
                    startListen(context, bible, bookId, chapter, startVerse, minutes, endChapter)
                }
            }) { Text(if (ReadingSession.playing) "Pause" else "Read aloud") }
            if (ReadingSession.bookId != 0) {
                OutlinedButton(onClick = { ReadingService.skip(context) }) { Text("Next verse") }
                TextButton(onClick = { ReadingService.stop(context) }) { Text("Stop") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.8f, 1f, 1.2f, 1.5f).forEach { rate ->
                FilterChip(
                    selected = bible.settings.speechRate == rate,
                    onClick = { bible.settings.chooseSpeechRate(rate) },
                    label = { Text("${rate}×") },
                )
            }
        }
        TextButton(onClick = { more = !more }) { Text(if (more) "Hide timer and voice" else "Sleep timer and voice") }
        if (more) {
        Text("Sleep timer", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "Off", 10 to "10", 15 to "15", 30 to "30", 45 to "45", 60 to "60").forEach { (value, label) ->
                FilterChip(
                    selected = minutes == value && !endChapter,
                    onClick = {
                        minutes = value
                        endChapter = false
                    },
                    label = { Text(label) },
                )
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
        if (ReadingSession.voices.isNotEmpty()) {
            var open by remember { mutableStateOf(false) }
            TextButton(onClick = { open = !open }) { Text(bible.settings.speechVoice.ifBlank { "Default voice" }) }
            if (open) {
                Column {
                    ReadingSession.voices.take(12).forEach { name ->
                        TextButton(onClick = {
                            bible.settings.chooseSpeechVoice(name)
                            open = false
                        }) { Text(name) }
                    }
                }
            }
        }
        }
    }
}

fun startListen(
    context: android.content.Context,
    bible: BibleApp,
    bookId: Int,
    chapter: Int,
    verse: Int,
    minutes: Int,
    endChapter: Boolean,
) {
    ReadingService.play(
        context,
        bookId,
        chapter,
        verse,
        bible.settings.translation,
        bible.settings.speechRate,
        minutes,
        endChapter,
        bible.settings.speechVoice,
    )
}

@Composable
fun MarksScreen(nav: NavHostController) {
    val bible = app()
    var kind by remember { mutableStateOf("highlight") }
    var rows by remember { mutableStateOf<List<MarkRow>>(emptyList()) }
    OnResume(kind) { rows = withContext(Dispatchers.IO) { bible.notes.marks(kind) } }
    Column(Modifier.fillMaxSize()) {
        SimpleBar("Highlights and bookmarks") { nav.popBackStack() }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = kind == "highlight", onClick = { kind = "highlight" }, label = { Text("Highlights") })
            FilterChip(selected = kind == "bookmark", onClick = { kind = "bookmark" }, label = { Text("Bookmarks") })
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (rows.isEmpty()) Text("Nothing saved here yet. Press and hold a verse while reading.")
            rows.forEach { row ->
                val book = Books.byId(row.bookId)
                Text(
                    "${book.cite(row.chapter, row.verse)}  ${row.color}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(highlightColor(row.color), MaterialTheme.shapes.medium)
                        .clickable { nav.navigate("verse/${row.bookId}/${row.chapter}/${row.verse}?lxx=false") }
                        .padding(12.dp),
                )
            }
        }
    }
}

@Composable
fun StudiesScreen(nav: NavHostController) {
    val bible = app()
    val scope = rememberCoroutineScope()
    var studies by remember { mutableStateOf<List<StudyRow>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    var passage by remember { mutableStateOf("") }
    var askName by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<String, String>?>(null) }
    OnResume("studies") { studies = withContext(Dispatchers.IO) { bible.notes.studies() } }
    if (askName) {
        NameDialog(
            onSave = {
                bible.settings.chooseDisplayName(it)
                askName = false
                pending?.let { (studyName, studyPassage) ->
                    val id = UUID.randomUUID().toString()
                    scope.launch(Dispatchers.IO) { bible.notes.saveStudy(id, studyName, studyPassage) }
                    nav.navigate("study/$id")
                }
            },
            onDismiss = { askName = false },
        )
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SimpleBar("Studies") { nav.popBackStack() }
        Text("A study is a shared set of notes. Each person keeps their own copy. Sharing a file never replaces your notes.")
        OutlinedTextField(name, { name = it }, label = { Text("Study name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(passage, { passage = it }, label = { Text("Passage (optional)") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            if (name.isBlank()) return@Button
            if (bible.settings.displayName.isBlank()) {
                pending = name to passage
                askName = true
            } else {
                val id = UUID.randomUUID().toString()
                scope.launch {
                    withContext(Dispatchers.IO) { bible.notes.saveStudy(id, name.trim(), passage.trim()) }
                    nav.navigate("study/$id")
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Create study") }
        studies.forEach { study ->
            Text(
                study.name + if (study.passage.isBlank()) "" else " · ${study.passage}",
                modifier = Modifier.fillMaxWidth().clickable { nav.navigate("study/${study.id}") }.padding(vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
fun StudyScreen(nav: NavHostController, studyId: String) {
    val context = LocalContext.current
    val bible = app()
    val scope = rememberCoroutineScope()
    var study by remember { mutableStateOf<StudyRow?>(null) }
    var notes by remember { mutableStateOf<List<StoredStudyNote>>(emptyList()) }
    OnResume(studyId) {
        val loaded = withContext(Dispatchers.IO) { bible.notes.study(studyId) to bible.notes.studyNotes(studyId) }
        study = loaded.first
        notes = loaded.second
    }
    val people = notes.map { it.authorId to it.authorName }.distinct()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SimpleBar(study?.name ?: "Study") { nav.popBackStack() }
        Text(study?.passage.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Your name: ${bible.settings.displayName.ifBlank { "not set" }}")
        Button(onClick = {
            scope.launch {
                val pkg = withContext(Dispatchers.IO) { exportPackage(bible, studyId) }
                shareTextFile(
                    context,
                    "study.mfbstudy",
                    "application/vnd.millerfamily.study",
                    StudyCodec.toJson(pkg),
                    "Share my notes",
                )
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Share my notes for this study") }
        Text("Show other people’s notes", style = MaterialTheme.typography.titleMedium)
        FilterChip(
            selected = bible.settings.showOthers,
            onClick = { bible.settings.chooseShowOthers(!bible.settings.showOthers) },
            label = { Text(if (bible.settings.showOthers) "Showing" else "Hidden") },
        )
        people.forEach { (id, author) ->
            val hidden = id in bible.settings.hiddenAuthors
            FilterChip(
                selected = !hidden,
                onClick = {
                    val next = bible.settings.hiddenAuthors.toMutableSet()
                    if (hidden) next.remove(id) else next.add(id)
                    bible.settings.chooseHiddenAuthors(next)
                },
                label = { Text(author.ifBlank { "Someone" }) },
            )
        }
        notes.groupBy { it.authorId }.forEach { (_, rows) ->
            val author = rows.first().authorName
            Text(author, color = authorColor(rows.first().authorId), style = MaterialTheme.typography.titleMedium)
            rows.take(40).forEach { row ->
                Text(Books.byId(row.bookId).cite(row.chapter, row.verse), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Text(row.body().take(400))
            }
        }
    }
}

private fun exportPackage(bible: BibleApp, studyId: String): com.millerfamily.bible.model.StudyPackage {
    val study = bible.notes.study(studyId)
    val mine = bible.notes.all().map { note ->
        SharedNote(
            note.bookId, note.chapter, note.verse, note.acceptedGreek, note.englishTranslation,
            note.notableVariants, note.synoptic, note.narrative, note.freeform, note.updatedAt,
        )
    }
    val passage = study?.passage.orEmpty()
    val filtered = filterPassage(mine, passage)
    val highlights = bible.notes.marks("highlight").map {
        com.millerfamily.bible.model.SharedHighlight(it.bookId, it.chapter, it.verse, it.color)
    }
    return com.millerfamily.bible.model.StudyPackage(
        studyId = studyId,
        studyName = study?.name ?: "Study",
        passage = passage,
        authorId = bible.settings.authorId,
        authorName = bible.settings.displayName.ifBlank { "Miller" },
        exportedAt = System.currentTimeMillis(),
        notes = filtered,
        highlights = highlights,
    )
}

private fun filterPassage(notes: List<SharedNote>, passage: String): List<SharedNote> {
    if (passage.isBlank()) return notes
    val jump = Books.parseJump(passage) ?: return notes
    return when (jump) {
        is JumpTarget.Chapter -> notes.filter { it.bookId == jump.bookId && it.chapter == jump.chapter }
        is JumpTarget.Verse -> notes.filter { note ->
            note.bookId == jump.ref.bookId && note.chapter == jump.ref.chapter &&
                note.verse in jump.ref.verse..(jump.ref.endVerse ?: jump.ref.verse)
        }
    }
}

fun importStudyFile(context: android.content.Context, uri: Uri): String {
    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
    if (!text.contains("miller-family-bible-study")) return "That file is not a Miller Family Bible study."
    val pkg = StudyCodec.parse(text)
    val bible = context.applicationContext as BibleApp
    val stored = bible.notes.importStudy(pkg, bible.settings.authorId)
    return if (pkg.authorId == bible.settings.authorId) {
        "This file is your own export, so your notes were left as they are."
    } else {
        "Added ${pkg.authorName.ifBlank { "their" }} notes ($stored verses) to ${pkg.studyName}."
    }
}

@Composable
fun SermonsScreen(nav: NavHostController) {
    val bible = app()
    val scope = rememberCoroutineScope()
    var sermons by remember { mutableStateOf<List<SermonRow>>(emptyList()) }
    var title by remember { mutableStateOf("") }
    var series by remember { mutableStateOf("") }
    OnResume("sermons") { sermons = withContext(Dispatchers.IO) { bible.notes.sermons() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SimpleBar("Sermons") { nav.popBackStack() }
        OutlinedTextField(title, { title = it }, label = { Text("Sermon title") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(series, { series = it }, label = { Text("Series (optional)") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            if (title.isBlank()) return@Button
            val id = UUID.randomUUID().toString()
            scope.launch {
                withContext(Dispatchers.IO) {
                    bible.notes.saveSermon(SermonRow(id, title.trim(), series.trim(), "", System.currentTimeMillis()))
                }
                nav.navigate("sermon/$id")
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Create sermon") }
        sermons.forEach { sermon ->
            Text(
                sermon.title + if (sermon.series.isBlank()) "" else " · ${sermon.series}",
                modifier = Modifier.fillMaxWidth().clickable { nav.navigate("sermon/${sermon.id}") }.padding(vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
fun SermonScreen(nav: NavHostController, sermonId: String) {
    val context = LocalContext.current
    val bible = app()
    val scope = rememberCoroutineScope()
    var sermon by remember { mutableStateOf<SermonRow?>(null) }
    var passages by remember { mutableStateOf<List<SermonPassage>>(emptyList()) }
    var outline by remember { mutableStateOf("") }
    var reference by remember { mutableStateOf("") }
    var heading by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("kjv") }
    OnResume(sermonId) {
        val loaded = withContext(Dispatchers.IO) { bible.notes.sermon(sermonId) to bible.notes.passages(sermonId) }
        sermon = loaded.first
        passages = loaded.second
        if (outline.isEmpty()) outline = loaded.first?.outline.orEmpty()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SimpleBar(sermon?.title ?: "Sermon") { nav.popBackStack() }
        Text(sermon?.series.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(outline, { outline = it }, label = { Text("Outline and point headings") }, modifier = Modifier.fillMaxWidth(), minLines = 4)
        TextButton(onClick = {
            val current = sermon ?: return@TextButton
            scope.launch(Dispatchers.IO) {
                bible.notes.saveSermon(current.copy(outline = outline, updatedAt = System.currentTimeMillis()))
            }
            toast(context, "Outline saved.")
        }) { Text("Save outline") }
        OutlinedTextField(reference, { reference = it }, label = { Text("Add a passage, such as Luke 1:37-38") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(heading, { heading = it }, label = { Text("Point heading") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            val jump = Books.parseJump(reference)
            val verse = (jump as? JumpTarget.Verse)?.ref ?: return@Button
            val next = passages + SermonPassage(verse.bookId, verse.chapter, verse.verse, verse.endVerse ?: verse.verse, heading.trim())
            passages = next
            scope.launch(Dispatchers.IO) { bible.notes.savePassages(sermonId, next) }
            reference = ""
            heading = ""
        }) { Text("Add passage") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("bsb", "web", "kjv").filter { it != bible.settings.translation }.forEach { id ->
                FilterChip(selected = second == id, onClick = { second = id }, label = { Text(translationAbbr(id)) })
            }
        }
        passages.forEachIndexed { index, passage ->
            SermonPassageBlock(nav, bible, passage, second, index, passages.size, onMove = { delta ->
                val next = com.millerfamily.bible.model.SermonOrder.move(passages, index, delta)
                passages = next
                scope.launch(Dispatchers.IO) { bible.notes.savePassages(sermonId, next) }
            })
        }
        OutlinedButton(onClick = {
            scope.launch {
                val markdown = withContext(Dispatchers.IO) { buildSermon(bible, sermon, passages, outline, second) }
                shareTextFile(context, "sermon.md", "text/markdown", markdown, "Share sermon")
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Share as Markdown") }
        OutlinedButton(onClick = {
            scope.launch {
                val markdown = withContext(Dispatchers.IO) { buildSermon(bible, sermon, passages, outline, second) }
                val file = withContext(Dispatchers.IO) { writePdf(context, sermon?.title ?: "sermon", markdown) }
                shareFile(context, file, "application/pdf", "Share sermon PDF")
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Share as PDF") }
    }
}

@Composable
private fun SermonPassageBlock(
    nav: NavHostController,
    bible: BibleApp,
    passage: SermonPassage,
    second: String,
    index: Int,
    count: Int,
    onMove: (Int) -> Unit,
) {
    var lines by remember(passage, second) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var notes by remember(passage) { mutableStateOf("") }
    var connections by remember(passage) { mutableStateOf<List<com.millerfamily.bible.model.Connection>>(emptyList()) }
    OnResume("$passage-$second-${bible.settings.showOthers}") {
        val loaded = withContext(Dispatchers.IO) { passageView(bible, passage, second) }
        lines = loaded.first
        notes = loaded.second
        connections = loaded.third
    }
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium).padding(12.dp)) {
        Text(passage.heading.ifBlank { Books.byId(passage.bookId).cite(passage.chapter, passage.verse, passage.endVerse) }, style = MaterialTheme.typography.titleMedium)
        Text(
            Books.byId(passage.bookId).cite(passage.chapter, passage.verse, passage.endVerse),
            modifier = Modifier.clickable { nav.navigate("verse/${passage.bookId}/${passage.chapter}/${passage.verse}?lxx=false&end=${passage.endVerse}") },
            color = MaterialTheme.colorScheme.primary,
        )
        lines.forEach { (label, text) ->
            Text(label, color = MaterialTheme.colorScheme.secondary)
            Text(text, style = scriptureStyle())
        }
        if (notes.isNotBlank()) {
            Text("Notes", color = MaterialTheme.colorScheme.primary)
            Text(notes)
        }
        if (connections.isNotEmpty()) {
            Text("Connections", color = MaterialTheme.colorScheme.primary)
            connections.forEach { link ->
                Text("${link.kind}: ${link.label}", modifier = Modifier.clickable {
                    nav.navigate("verse/${link.bookId}/${link.chapter}/${link.verse}?lxx=false")
                })
            }
        }
        Row {
            if (index > 0) TextButton(onClick = { onMove(-1) }) { Text("Move up") }
            if (index < count - 1) TextButton(onClick = { onMove(1) }) { Text("Move down") }
        }
    }
}

private fun passageView(bible: BibleApp, passage: SermonPassage, second: String): Triple<List<Pair<String, String>>, String, List<com.millerfamily.bible.model.Connection>> {
    val primary = bible.settings.translation
    val readings = mutableListOf<Pair<String, String>>()
    val first = versesOf(bible, primary, passage)
    val other = versesOf(bible, second, passage)
    if (first.isNotBlank()) readings += translationName(primary) to first
    if (other.isNotBlank()) readings += translationName(second) to other
    val book = Books.byId(passage.bookId)
    val original = if (book.testament == "NT") {
        bible.scripture.original("grc", passage.bookId, passage.chapter, passage.verse)?.text
    } else {
        bible.scripture.original("heb", passage.bookId, passage.chapter, passage.verse)?.text
    }
    if (!original.isNullOrBlank()) readings += (if (book.testament == "NT") "Greek" else "Hebrew") to original
    val note = bible.notes.get(passage.bookId, passage.chapter, passage.verse)
    val others = if (bible.settings.showOthers) {
        bible.notes.visibleStudyNotes(passage.bookId, passage.chapter, passage.verse, bible.settings.hiddenAuthors)
    } else {
        emptyList()
    }
    val noteText = buildString {
        append(noteText(note))
        others.forEach { person ->
            append("\n\n").append(person.authorName).append("\n").append(person.body())
        }
    }
    val fromNotes = Books.scanLinks(note?.synoptic.orEmpty() + "\n" + note?.crossRefs?.joinToString("\n").orEmpty()).map { it.ref }
    val links = (passage.verse..passage.endVerse).flatMap { verse ->
        val bundled = Connections.forVerse(passage.bookId, passage.chapter, verse, if (verse == passage.verse) fromNotes else emptyList())
        val ranked = bible.study.crossReferences(passage.bookId, passage.chapter, verse, 12).map { ref ->
            com.millerfamily.bible.model.Connection(
                "cross-references",
                ref.bookId,
                ref.chapter,
                ref.verse,
                Books.byId(ref.bookId).cite(ref.chapter, ref.verse) + " · ${ref.votes}",
            )
        }
        bundled + ranked
    }.distinctBy { "${it.kind}:${it.bookId}:${it.chapter}:${it.verse}" }
    return Triple(readings, noteText.trim(), links)
}

private fun versesOf(bible: BibleApp, translation: String, passage: SermonPassage): String {
    return (passage.verse..passage.endVerse).mapNotNull { verse ->
        bible.scripture.verse(translation, passage.bookId, passage.chapter, verse)?.let { "$verse $it" }
    }.joinToString("\n")
}

private fun noteText(note: NoteRecord?): String {
    if (note == null) return ""
    return listOf(
        "Original-language text" to note.acceptedGreek,
        "English translation" to note.englishTranslation,
        "Notable textual variants" to note.notableVariants,
        "Parallels" to note.synoptic,
        "Original narrative / historical sense" to note.narrative,
        "Notes" to note.freeform,
    ).filter { it.second.isNotBlank() }.joinToString("\n") { "${it.first}: ${it.second}" }
}

private fun buildSermon(bible: BibleApp, sermon: SermonRow?, passages: List<SermonPassage>, outline: String, second: String): String {
    val sections = passages.map { passage ->
        val view = passageView(bible, passage, second)
        SermonSection(
            heading = passage.heading,
            reference = Books.byId(passage.bookId).cite(passage.chapter, passage.verse, passage.endVerse),
            readings = view.first,
            notes = view.second,
            connections = view.third,
        )
    }
    return SermonText.markdown(sermon?.title.orEmpty(), sermon?.series.orEmpty(), outline, sections)
}

@Composable
fun OthersNotes(notes: List<StoredStudyNote>) {
    if (notes.isEmpty()) return
    notes.groupBy { it.authorId }.forEach { (_, rows) ->
        val author = rows.first()
        SectionCard(author.authorName.ifBlank { "Shared notes" }) {
            Text(author.authorName, color = authorColor(author.authorId))
            rows.forEach { row ->
                if (row.body().isNotBlank()) Text(row.body())
            }
        }
    }
}

@Composable
fun WhatsNewScreen(nav: NavHostController) {
    val bible = app()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("What’s new in ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.headlineMedium)
        Text("Open the app and choose Read or Listen. A chapter is just the verses. Tap a verse for listening, the translation, Greek or Hebrew, notes, and cross-references. The book list opens a chapter grid in place.")
        Text("Your notes from the previous version are still here. Nothing in this update needs the internet.")
        Button(onClick = {
            bible.settings.markVersionSeen(BuildConfig.VERSION_NAME)
            nav.popBackStack()
        }, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
    }
}

@Composable
private fun NameDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your name") },
        text = {
            OutlinedTextField(name, { name = it }, label = { Text("Name on shared notes") })
        },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(name) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

fun shareInstalledApk(context: android.content.Context) {
    val source = File(context.applicationInfo.sourceDir)
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val dest = File(dir, "MillerFamilyBible.apk")
    source.copyTo(dest, overwrite = true)
    shareFile(context, dest, "application/vnd.android.package-archive", "Share this app")
}

private fun shareFile(context: android.content.Context, file: File, mime: String, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, title))
}

private fun writePdf(context: android.content.Context, title: String, body: String): File {
    val document = PdfDocument()
    val paint = Paint().apply {
        color = AndroidColor.BLACK
        textSize = 11f
        isAntiAlias = true
    }
    val width = 595
    val height = 842
    val lines = wrap(body, paint, width - 72)
    var pageNumber = 1
    var index = 0
    while (index < lines.size || pageNumber == 1) {
        val page = document.startPage(PdfDocument.PageInfo.Builder(width, height, pageNumber).create())
        var y = 48f
        if (pageNumber == 1) {
            page.canvas.drawText(title, 36f, y, Paint(paint).apply { textSize = 18f; isFakeBoldText = true })
            y += 28f
        }
        while (index < lines.size && y < height - 48) {
            page.canvas.drawText(lines[index], 36f, y, paint)
            y += 16f
            index++
        }
        document.finishPage(page)
        pageNumber++
        if (index >= lines.size) break
    }
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, "sermon.pdf")
    file.outputStream().use { document.writeTo(it) }
    document.close()
    return file
}

private fun wrap(text: String, paint: Paint, width: Int): List<String> {
    val out = mutableListOf<String>()
    text.replace("\r", "").split('\n').forEach { raw ->
        if (raw.isBlank()) {
            out += ""
            return@forEach
        }
        var rest = raw
        while (rest.isNotEmpty()) {
            val count = paint.breakText(rest, true, width.toFloat(), null)
            out += rest.substring(0, count)
            rest = rest.substring(count).trimStart()
        }
    }
    return out
}
