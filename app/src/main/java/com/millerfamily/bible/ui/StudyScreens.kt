package com.millerfamily.bible.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.millerfamily.bible.data.SearchHit
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.BuildConfig
import com.millerfamily.bible.model.ExportPack
import com.millerfamily.bible.model.FamilyExperience
import com.millerfamily.bible.model.ImportMode
import com.millerfamily.bible.model.JumpTarget
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import com.millerfamily.bible.model.NoteCodec
import com.millerfamily.bible.model.NoteRecord
import com.millerfamily.bible.model.ParseResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SearchScreen(nav: NavHostController) {
    val bible = app()
    var query by remember { mutableStateOf(SearchSession.query) }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val jump = Books.parseJump(query)
    LaunchedEffect(query) {
        SearchSession.query = query
        if (query.isBlank()) {
            hits = emptyList()
            return@LaunchedEffect
        }
        searching = true
        hits = withContext(Dispatchers.IO) {
            val millerNotes = if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
                bible.builtin.searchEnglish(query)
            } else {
                bible.notes.all().filter { it.englishTranslation.contains(query, ignoreCase = true) }.take(30)
            }
            val miller = millerNotes.map { note ->
                com.millerfamily.bible.data.SearchHit("MFT", note.bookId, note.chapter, note.verse, note.englishTranslation)
            }
            miller + bible.scripture.search(query) + bible.notes.searchUserText(query)
        }
        searching = false
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            singleLine = true,
            label = { Text("Search the Bible, or type Luke 1:37") },
        )
        if (searching) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        LazyColumn(
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (jump != null) {
                item {
                    Button(onClick = {
                        when (jump) {
                            is JumpTarget.Chapter -> nav.navigate("read/${jump.bookId}/${jump.chapter}")
                            is JumpTarget.Verse -> openScripture(nav, jump.ref)
                        }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("Go to ${query.trim()}")
                    }
                }
            }
            items(hits) { hit ->
                val book = Books.byId(hit.bookId)
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    TextButton(onClick = {
                        openScripture(
                            nav,
                            com.millerfamily.bible.model.ScriptureRef(
                                bookId = hit.bookId,
                                chapter = hit.chapter,
                                verse = hit.verse,
                                lxx = hit.userVersion == null && hit.kind == "LXX",
                                versionName = hit.userVersion ?: if (hit.kind == "LXX") "LXX" else null,
                            ),
                        )
                    }) {
                        Text("${book.cite(hit.chapter, hit.verse)} · ${hit.kind}")
                    }
                    Text(
                        hit.text.take(280),
                        style = scriptureStyle(),
                        maxLines = 4,
                    )
                }
            }
            if (!searching && query.isNotBlank() && hits.isEmpty() && jump == null) {
                item { Text("No verses matched.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@Composable
fun NotesScreen(nav: NavHostController) {
    val context = LocalContext.current
    val bible = app()
    var notes by remember { mutableStateOf<List<NoteRecord>>(emptyList()) }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadImport(context, uri, nav)
    }
    OnResume("notes") {
        notes = withContext(Dispatchers.IO) {
            if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
                val mine = bible.notes.userNoteRows().map { (place, text) ->
                    NoteRecord(place.first, place.second, place.third, freeform = text)
                }
                val shared = bible.notes.allSharedNotes().map { row ->
                    NoteRecord(row.bookId, row.chapter, row.verse, freeform = "${row.author}: ${row.body}")
                }
                (mine + shared).distinctBy { Triple(it.bookId, it.chapter, it.verse) to it.freeform }
            } else {
                bible.notes.all()
            }
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            ScreenHeader(if (com.millerfamily.bible.BuildConfig.USER_EDITION) "Your notes" else "Family notes", "${notes.size} verse${if (notes.size == 1) "" else "s"}")
            if (!com.millerfamily.bible.BuildConfig.USER_EDITION && FamilyExperience.showsImportTools(bible.settings.developerMode)) {
                Button(onClick = { pasteInto(context, nav) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Paste notes from clipboard")
                }
                OutlinedButton(
                    onClick = { openFile.launch(arrayOf("text/*", "application/json", "application/octet-stream")) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text("Import a file") }
            }
            if (notes.isEmpty()) {
                Text(
                    if (FamilyExperience.showsImportTools(bible.settings.developerMode)) {
                        "Notes you paste or type stay on this phone. Export a backup before you reinstall."
                    } else {
                        "Notes Joshua has imported show up here."
                    },
                    modifier = Modifier.padding(top = 12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(notes, key = { "${it.bookId}:${it.chapter}:${it.verse}" }) { note ->
            TextButton(onClick = {
                nav.navigate("verse/${note.bookId}/${note.chapter}/${note.verse}?lxx=false")
            }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    Text(note.referenceLabel(), fontWeight = FontWeight.SemiBold)
                    val preview = listOf(note.narrative, note.notableVariants, note.freeform, note.englishTranslation)
                        .firstOrNull { it.isNotBlank() }.orEmpty()
                    if (preview.isNotEmpty()) {
                        Text(preview.take(140), maxLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun ImportScreen(nav: NavHostController) {
    val context = LocalContext.current
    val bible = app()
    val scope = rememberCoroutineScope()
    var parsed by remember { mutableStateOf(ParseResult(emptyList(), emptyList())) }
    var mode by remember { mutableStateOf(ImportMode.MERGE) }
    var expandRanges by remember { mutableStateOf(false) }
    var existing by remember { mutableStateOf<Set<String>>(emptySet()) }
    var saving by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(ImportSession.raw) }
    var readingClipboard by remember { mutableStateOf(ImportSession.awaitingClipboard) }
    var clipboardMessage by remember { mutableStateOf<String?>(null) }
    val view = LocalView.current
    LaunchedEffect(ImportSession.generation) {
        if (ImportSession.awaitingClipboard) {
            readingClipboard = true
            snapshotFlow { view.hasWindowFocus() }.filter { it }.first()
            val text = try {
                readClipboard(context)
            } catch (_: Exception) {
                ""
            }
            ImportSession.completeClipboardRead(text)
            draft = text
            readingClipboard = false
            clipboardMessage = if (text.isBlank()) {
                "The clipboard was empty, or Android did not allow this app to read it. Long-press the box below and choose Paste."
            } else {
                null
            }
        } else {
            draft = ImportSession.raw
            clipboardMessage = null
        }
    }
    LaunchedEffect(draft) {
        val result = withContext(Dispatchers.Default) { NoteCodec.parseBackup(draft) }
        parsed = result
        val keys = withContext(Dispatchers.IO) {
            bible.notes.all().map { "${it.bookId}:${it.chapter}:${it.verse}" }.toSet()
        }
        existing = keys
    }
    val hasRange = parsed.notes.any { it.endVerse != null && it.endVerse != it.verse }
    Column(Modifier.fillMaxSize()) {
        SimpleBar("Import notes") { nav.popBackStack() }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    when {
                        readingClipboard -> "Reading the clipboard after the window is focused. Nothing is saved until you tap Save."
                        draft.isBlank() -> clipboardMessage
                            ?: "Nothing to import yet. Long-press the box below and choose Paste."
                        else -> "Found ${parsed.notes.size} verse${if (parsed.notes.size == 1) "" else "s"} in ${ImportSession.label}. Nothing is saved until you tap Save."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        ImportSession.raw = it
                        ImportSession.label = "Pasted text"
                        clipboardMessage = null
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp).padding(top = 8.dp),
                    label = { Text("Paste text here") },
                    placeholder = { Text("Long-press and choose Paste") },
                    minLines = 8,
                )
                if (!readingClipboard && draft.isNotBlank() && parsed.notes.isEmpty()) {
                    Text(
                        "First 200 characters of what was read:",
                        modifier = Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(draft.take(200), style = scriptureStyle())
                }
            }
            if (draft.isNotBlank() && parsed.warnings.isNotEmpty()) {
                item {
                    Column {
                        parsed.warnings.forEach { warning ->
                            Text(warning, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = mode == ImportMode.MERGE, onClick = { mode = ImportMode.MERGE })
                    Text("Merge into existing notes", modifier = Modifier.padding(end = 8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = mode == ImportMode.REPLACE, onClick = { mode = ImportMode.REPLACE })
                    Text("Replace existing notes for these verses")
                }
                Text(
                    if (mode == ImportMode.MERGE) {
                        "A section in the paste replaces that section. Sections you did not paste are kept."
                    } else {
                        "Each verse in this paste becomes the whole note. Sections missing from the paste are cleared."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (hasRange) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = !expandRanges, onClick = { expandRanges = false })
                        Text("Save a ranged heading on its first verse")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = expandRanges, onClick = { expandRanges = true })
                        Text("Copy a ranged heading onto every verse in the range")
                    }
                }
            }
            items(parsed.notes) { note ->
                val key = "${note.bookId}:${note.chapter}:${note.verse}"
                val already = key in existing
                SectionCard(note.referenceLabel()) {
                    Text(
                        when {
                            already && mode == ImportMode.REPLACE -> "Replaces the note already saved here."
                            already -> "Merges with the note already saved here."
                            else -> "New note."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    note.sections().forEach { (title, body) ->
                        Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                        Text(body.take(240), style = scriptureStyle())
                    }
                }
            }
            if (parsed.notes.isEmpty()) {
                item {
                    TextButton(onClick = { nav.navigate("help") }) {
                        Text("Open the prompt that produces notes this importer reads best")
                    }
                }
            }
            item {
                Button(
                    enabled = parsed.notes.isNotEmpty() && !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            val count = withContext(Dispatchers.IO) {
                                bible.notes.importNotes(parsed.notes, mode, expandRanges)
                            }
                            toast(context, "Saved notes on $count verse${if (count == 1) "" else "s"}.")
                            nav.popBackStack()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (saving) "Saving…" else "Save notes") }
            }
        }
    }
}

@Composable
fun EditorScreen(nav: NavHostController, bookId: Int, chapter: Int, verse: Int) {
    val context = LocalContext.current
    val bible = app()
    val scope = rememberCoroutineScope()
    val book = Books.byId(bookId)
    var greek by remember { mutableStateOf("") }
    var english by remember { mutableStateOf("") }
    var variants by remember { mutableStateOf("") }
    var synoptic by remember { mutableStateOf("") }
    var narrative by remember { mutableStateOf("") }
    var freeform by remember { mutableStateOf("") }
    var refs by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(bookId, chapter, verse) {
        val note = withContext(Dispatchers.IO) { bible.notes.get(bookId, chapter, verse) }
        greek = note?.acceptedGreek.orEmpty()
        english = note?.englishTranslation.orEmpty()
        variants = note?.notableVariants.orEmpty()
        synoptic = note?.synoptic.orEmpty()
        narrative = note?.narrative.orEmpty()
        freeform = note?.freeform.orEmpty()
        refs = note?.crossRefs?.joinToString("\n").orEmpty()
        loaded = true
    }
    Column(Modifier.fillMaxSize()) {
        SimpleBar(book.cite(chapter, verse)) { nav.popBackStack() }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NoteField("Original-language text", greek) { greek = it }
            NoteField("English translation", english) { english = it }
            NoteField("Notable textual variants", variants) { variants = it }
            NoteField("Parallels", synoptic) { synoptic = it }
            NoteField("Original narrative / historical sense", narrative) { narrative = it }
            NoteField("Notes", freeform) { freeform = it }
            NoteField("Cross-references, one per line", refs) { refs = it }
            Button(
                enabled = loaded,
                onClick = {
                    scope.launch {
                        val record = NoteRecord(
                            bookId = bookId,
                            chapter = chapter,
                            verse = verse,
                            acceptedGreek = greek.trim(),
                            englishTranslation = english.trim(),
                            notableVariants = variants.trim(),
                            synoptic = synoptic.trim(),
                            narrative = narrative.trim(),
                            freeform = freeform.trim(),
                            crossRefs = refs.split('\n').map { it.trim() }.filter { it.isNotEmpty() },
                            updatedAt = System.currentTimeMillis(),
                        )
                        withContext(Dispatchers.IO) { bible.notes.save(record) }
                        toast(context, if (record.hasContent()) "Note saved." else "Note removed.")
                        nav.popBackStack()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { bible.notes.delete(bookId, chapter, verse) }
                        toast(context, "Note removed.")
                        nav.popBackStack()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Delete note") }
        }
    }
}

@Composable
private fun NoteField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        minLines = 3,
        textStyle = androidx.compose.ui.text.TextStyle(
            textDirection = if (value.any { it in '\u0590'..'\u05FF' }) TextDirection.Rtl else TextDirection.Content,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(nav: NavHostController) {
    val context = LocalContext.current
    val bible = app()
    val scope = rememberCoroutineScope()
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadImport(context, uri, nav)
    }
    var versions by remember { mutableStateOf<List<com.millerfamily.bible.data.UserVersionSummary>>(emptyList()) }
    OnResume("versions-${bible.settings.developerMode}") {
        if (bible.settings.developerMode) versions = withContext(Dispatchers.IO) { bible.notes.versionSummaries() }
    }
    val saveMarkdown = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        if (uri != null) writeBackup(context, uri, markdown = true)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader("Settings")
        Button(
            onClick = { nav.navigate("reference") },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Reference", style = MaterialTheme.typography.titleLarge) }
        Text("Reading", style = MaterialTheme.typography.titleMedium)
        Text("Translation")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            translationChoices().forEach { (id, label) ->
                FilterChip(
                    selected = bible.settings.translation == id,
                    onClick = { bible.settings.chooseTranslation(id) },
                    label = { Text(label) },
                )
            }
        }
        Text("Appearance")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "system" to "System",
                "light" to "Light",
                "sepia" to "Sepia",
                "dark" to "Dark",
                "black" to "Night",
            ).forEach { (id, label) ->
                FilterChip(
                    selected = bible.settings.theme == id,
                    onClick = { bible.settings.chooseTheme(id) },
                    label = { Text(label) },
                )
            }
        }
        Text("Scripture size ${"%.0f".format(bible.settings.fontScale * 100)}%")
        Slider(
            value = bible.settings.fontScale,
            onValueChange = { bible.settings.chooseFontScale(it) },
            valueRange = 0.85f..1.8f,
        )
        Text("Font")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("cardo" to "Cardo", "serif" to "Serif", "sans" to "Sans").forEach { (id, label) ->
                FilterChip(
                    selected = bible.settings.fontFamily == id,
                    onClick = { bible.settings.chooseFontFamily(id) },
                    label = { Text(label) },
                )
            }
        }
        Text("Line spacing")
        Slider(
            value = bible.settings.lineSpacing,
            onValueChange = { bible.settings.chooseLineSpacing(it) },
            valueRange = 1.15f..2.1f,
        )
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Keep the screen on while reading", modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(
                checked = bible.settings.keepScreenOn,
                onCheckedChange = { bible.settings.chooseKeepScreenOn(it) },
                modifier = Modifier.semantics { contentDescription = "Keep the screen on while reading" },
            )
        }
        Text("Sample", style = scriptureStyle())
        if (!com.millerfamily.bible.BuildConfig.USER_EDITION && bible.settings.translation == "mft") {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Mark verses still using the public-domain text", modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(
                    checked = bible.settings.showFallbackMarker,
                    onCheckedChange = { bible.settings.chooseFallbackMarker(it) },
                    modifier = Modifier.semantics { contentDescription = "Mark verses still using the public-domain text" },
                )
            }
        }
        if (!com.millerfamily.bible.BuildConfig.USER_EDITION) {
        Text("Study", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Button(onClick = { nav.navigate("plans") }, modifier = Modifier.fillMaxWidth()) { Text("Reading plans") }
        Button(onClick = { nav.navigate("memory") }, modifier = Modifier.fillMaxWidth()) { Text("Memory verses") }
        Button(onClick = { nav.navigate("marks") }, modifier = Modifier.fillMaxWidth()) { Text("Highlights and bookmarks") }
        Button(onClick = { nav.navigate("studies") }, modifier = Modifier.fillMaxWidth()) { Text("Shared Notes") }
        VoiceSettings()
        TextButton(onClick = { nav.navigate("listen-help") }) { Text("Listen help") }
        Button(onClick = { nav.navigate("sermons") }, modifier = Modifier.fillMaxWidth()) { Text("Sermons") }
        }
        OutlinedButton(onClick = { shareInstalledApk(context) }, modifier = Modifier.fillMaxWidth()) { Text("Share this app") }
        TextButton(onClick = { nav.navigate("whatsnew") }) { Text("What’s new") }
        if (!com.millerfamily.bible.BuildConfig.USER_EDITION) Button(onClick = {
            scope.launch {
                val file = withContext(Dispatchers.IO) { writeExportZip(context, bible) }
                shareExport(context, file)
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Export all") }
        val saveExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) {
                scope.launch {
                    val bytes = withContext(Dispatchers.IO) { exportBytes(bible) }
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    toast(context, "Export saved.")
                }
            }
        }
        if (!com.millerfamily.bible.BuildConfig.USER_EDITION) OutlinedButton(onClick = { saveExport.launch("miller-family-bible-export.zip") }, modifier = Modifier.fillMaxWidth()) {
            Text("Save export to Files")
        }
        if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
            Text("Backup", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Text("Backups cover Your Notes and Shared Notes. The built-in study notes stay in the app.")
            Button(onClick = { nav.navigate("notes") }, modifier = Modifier.fillMaxWidth()) { Text("Your notes and shared notes") }
            OutlinedButton(onClick = {
                scope.launch {
                    val text = withContext(Dispatchers.IO) {
                        com.millerfamily.bible.model.SharedNotesFile.toJson(
                            bible.settings.displayName.ifBlank { "A reader" },
                            bible.notes.userNoteRows().map { (place, body) ->
                                com.millerfamily.bible.model.SharedNotesFile.Entry(place.first, place.second, place.third, body)
                            },
                        )
                    }
                    shareTextFile(context, "my-notes.json", "application/json", text, "Back up my notes")
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Back up my notes") }
        } else {
        Text("Backup", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        CleanImportButton()
        }
        if (FamilyExperience.showsImportTools(bible.settings.developerMode)) {
        Text("Extra texts", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Text(
            "Import a Septuagint or any other version a chunk at a time. A link such as Genesis 18:14 LXX opens that version when the verse is there.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = { nav.navigate("importText") }, modifier = Modifier.fillMaxWidth()) {
            Text("Import a text version")
        }
        versions.forEach { version ->
            Text("${version.name} · ${version.verses} verse${if (version.verses == 1) "" else "s"}")
        }
        Text("Notes", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Button(onClick = { pasteInto(context, nav) }, modifier = Modifier.fillMaxWidth()) {
            Text("Paste notes from clipboard")
        }
        OutlinedButton(onClick = {
            openFile.launch(arrayOf("text/*", "application/json", "application/octet-stream"))
        }, modifier = Modifier.fillMaxWidth()) { Text("Restore from a file") }
        OutlinedButton(onClick = {
            scope.launch {
                val text = withContext(Dispatchers.IO) { NoteCodec.toMarkdown(bible.notes.all()) }
                shareTextFile(context, "miller-family-bible-notes.md", "text/markdown", text, "Export notes")
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Share a backup") }
        OutlinedButton(onClick = { saveMarkdown.launch("miller-family-bible-notes.md") }, modifier = Modifier.fillMaxWidth()) {
            Text("Save a backup file")
        }
        OutlinedButton(onClick = {
            scope.launch {
                val text = withContext(Dispatchers.IO) { NoteCodec.toJson(bible.notes.all()) }
                shareTextFile(context, "miller-family-bible-notes.json", "application/json", text, "Export JSON")
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Share JSON") }
        if (!com.millerfamily.bible.BuildConfig.USER_EDITION) TextButton(onClick = { nav.navigate("help") }) { Text("Help and the study prompt") }
        }
        if (!com.millerfamily.bible.BuildConfig.USER_EDITION && bible.settings.developerUnlocked) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Developer mode", modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(
                    checked = bible.settings.developerMode,
                    onCheckedChange = { bible.settings.chooseDeveloperMode(it) },
                    modifier = Modifier.semantics { contentDescription = "Developer mode" },
                )
            }
        }
        TextButton(onClick = { nav.navigate("about") }) { Text("About, sources, and licenses") }
    }
}

@Composable
fun HelpScreen(nav: NavHostController) {
    val context = LocalContext.current
    val prompt = remember {
        context.assets.open("PROMPT.md").bufferedReader().use { it.readText() }
    }
    val format = remember {
        context.assets.open("IMPORT_FORMAT.md").bufferedReader().use { it.readText() }
    }
    val texts = remember {
        context.assets.open("TEXT_IMPORT.md").bufferedReader().use { it.readText() }
    }
    Column(Modifier.fillMaxSize()) {
        SimpleBar("Help") { nav.popBackStack() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Ask a chat for one passage, copy the whole answer, then use Paste notes from clipboard. You get a preview before anything is saved. Greek and Hebrew read-aloud uses a modern pronunciation, not an ancient one.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(onClick = { copyText(context, "Miller Bible prompt", prompt) }, modifier = Modifier.fillMaxWidth()) {
                Text("Copy the study prompt")
            }
            SelectionContainer {
                Text(prompt, style = MaterialTheme.typography.bodyMedium)
            }
            Text("Import format", style = MaterialTheme.typography.titleMedium)
            SelectionContainer { Text(format, style = MaterialTheme.typography.bodyMedium) }
            Text("Importing another text", style = MaterialTheme.typography.titleMedium)
            SelectionContainer { Text(texts, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
fun AboutScreen(nav: NavHostController) {
    val context = LocalContext.current
    var license by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        SimpleBar("About") { nav.popBackStack() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Miller Family Bible", style = MaterialTheme.typography.headlineMedium)
            Text(com.millerfamily.bible.model.LaunchCopy.FULL)
            Text("Launch supported by Sarah's Smile of Illinois")
            Text("Joshua Miller's study notes and the Miller Family Translation are dedicated to the public domain under CC0 1.0.")
            Text("Anyone may use the assembled original-language text in this app to make a fresh translation in their own native language. The source texts keep the licenses in Credits. Verified contributions will be added to the app.")
            val bible = app()
            var versionTaps by remember { mutableStateOf(0) }
            TextButton(
                onClick = {
                    versionTaps += 1
                    if (!com.millerfamily.bible.BuildConfig.USER_EDITION && versionTaps >= FamilyExperience.UNLOCK_TAPS) {
                        bible.settings.unlockDeveloper()
                        toast(context, "Developer mode is on. Import tools are in More.")
                        versionTaps = 0
                    }
                },
                modifier = Modifier.semantics { contentDescription = "Version ${BuildConfig.VERSION_NAME}" },
            ) { Text("Version ${BuildConfig.VERSION_NAME}") }
            TextButton(onClick = { nav.navigate("credits") }) { Text("Credits and license") }
            Credit(
                "Berean Standard Bible",
                "Public domain. Dedicated to the public domain on April 30, 2023. The Holy Bible, Berean Standard Bible, is produced in cooperation with Bible Hub, Discovery Bible, OpenBible.com, and the Berean Bible Translation Committee. This copy is the BSB USFM release v5.24. https://berean.bible/terms.htm",
            )
            Credit(
                "World English Bible",
                "Public domain. “World English Bible” is a trademark of eBible.org. This is the 2020 classic edition from eBible.org. If the wording is changed it should not be called the World English Bible. https://worldenglish.bible/",
            )
            Credit(
                "King James Version",
                "Public domain outside the United Kingdom. This is the 1769 standardized text distributed by eBible.org and the Crosswire Bible Society. Letters patent still govern printing the KJV inside the UK.",
            )
            Credit(
                "SBL Greek New Testament",
                "The Greek New Testament: SBL Edition, edited by Michael W. Holmes. Copyright 2010 Society of Biblical Literature and Logos Bible Software. Licensed under CC BY 4.0. The reading text and the textual apparatus in this app both come from that edition (GitHub Faithlife/SBLGNT, commit 1c804c4). Critical sigla are omitted from the reading line; the apparatus is shown separately. https://sblgnt.com",
            )
            Credit(
                "Westminster Leningrad Codex",
                "The Westminster Leningrad Codex text is in the public domain. It is maintained by the J. Alan Groves Center for Advanced Biblical Research. The words in this app are read from the Open Scriptures Hebrew Bible (commit db6c5c9). Morphology in that project is CC BY 4.0; this app keeps the Hebrew words, shows qere where the file marks a read-form, and drops cantillation marks. Attribute the file source as: Original work of the Open Scriptures Hebrew Bible, https://github.com/openscriptures/morphhb",
            )
            Credit(
                "Septuagint (Swete)",
                "Henry Barclay Swete, The Old Testament in Greek according to the Septuagint (Cambridge University Press, printings of 1909–1930), is in the public domain. The digital text bundled here is the transcription compiled by Pasquale Amicarelli and published by Eliran Wong as LXX-Swete-1930 (commit 1d3efc3c63), under the GNU General Public License version 3. Daniel is Theodotion’s version. Greek psalm numbers are mapped onto the English psalms. Swete’s own verse numbers are kept elsewhere, so Jeremiah’s Greek order, the additions inside Daniel 3, and Proverbs after chapter 29 can differ from the English Bible. Deuterocanonical books are not included.",
            )
            Credit(
                "Cardo",
                "Scripture is set in Cardo by David J. Perry, used under the SIL Open Font License 1.1. The font covers Latin, polytonic Greek, and pointed Hebrew.",
            )
            Credit(
                "Cover lettering",
                "The words Holy Bible on the icon are drawn from UnifrakturMaguntia by j. ‘mach’ wust, used under the SIL Open Font License. The font file itself is not bundled; only the drawn cover is.",
            )
            Credit(
                "Cross-references",
                "Cross-references are from OpenBible.info, used under CC BY. The bundled file is dated 2026-11-30. Each link keeps its vote count, and the lists are ranked by those votes. https://www.openbible.info/labs/cross-references/",
            )
            Credit(
                "MorphGNT",
                "Greek word study uses MorphGNT: SBLGNT Edition, version 6.12, edited by James K. Tauber (2017), DOI 10.5281/zenodo.376200. The morphological parsing and lemmatization are CC BY-SA 3.0. The SBLGNT wording itself remains CC BY 4.0. https://github.com/morphgnt/sblgnt",
            )
            Credit(
                "Open Scriptures Hebrew Bible morphology",
                "Hebrew lemmas and morphology are from the Open Scriptures Hebrew Bible, CC BY 4.0. The Westminster Leningrad Codex wording remains in the public domain. https://github.com/openscriptures/morphhb",
            )
            Credit(
                "Strong’s dictionaries",
                "Greek and Hebrew definitions are from Strong’s Exhaustive Concordance (1890), public domain. The XML editions are the Open Scriptures Strong’s dictionaries. https://github.com/openscriptures/strongs",
            )
            Credit(
                "Connections",
                "Sermon connections still mark a short list of famous quotations as quotes, quoted by, or parallels, and they add the OpenBible.info cross-references plus the parallels already in your notes.",
            )
            TextButton(onClick = {
                license = if (license == null) {
                    context.assets.open("GPL-3.0.txt").bufferedReader().use { it.readText() }
                } else {
                    null
                }
            }) { Text(if (license == null) "Show the GPL-3.0 license" else "Hide the GPL-3.0 license") }
            if (license != null) {
                SelectionContainer { Text(license.orEmpty(), style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun Credit(title: String, body: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun CleanImportButton() {
    val context = LocalContext.current
    val bible = app()
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<com.millerfamily.bible.model.CleanImportPreview?>(null) }
    var pending by remember { mutableStateOf<List<com.millerfamily.bible.model.ExportBook>>(emptyList()) }
    var cleanupPreview by remember { mutableStateOf<com.millerfamily.bible.model.FreeformCleanupPreview?>(null) }
    var pendingCleanup by remember { mutableStateOf<List<com.millerfamily.bible.model.FreeformClear>>(emptyList()) }
    val undoFile = remember { java.io.File(context.filesDir, "undo-clean-import.json") }
    val marksFile = remember { java.io.File(context.filesDir, "undo-clean-import-marks.txt") }
    var canUndo by remember { mutableStateOf(undoFile.exists()) }
    val openZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
                val zip = bytes.size > 1 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
                if (!zip) {
                    val cleanup = com.millerfamily.bible.model.FreeformCleanup.parse(bytes.toString(Charsets.UTF_8))
                    if (cleanup != null) return@withContext cleanup to null
                }
                val files = if (zip) {
                    com.millerfamily.bible.model.ExportPack.unzip(bytes)
                } else {
                    mapOf("json/notes.json" to bytes.toString(Charsets.UTF_8))
                }
                null to com.millerfamily.bible.model.CleanImport.booksFromExport(files)
            }
            if (loaded == null) {
                toast(context, "That file could not be read.")
                return@launch
            }
            val cleanup = loaded.first
            val books = loaded.second
            val current = withContext(Dispatchers.IO) { bible.notes.all() }
            if (cleanup != null) {
                if (cleanup.isEmpty()) {
                    toast(context, "That cleanup file has no verses.")
                    return@launch
                }
                pendingCleanup = cleanup
                cleanupPreview = com.millerfamily.bible.model.FreeformCleanup.preview(current, cleanup)
                return@launch
            }
            if (books.isNullOrEmpty()) {
                toast(context, "That file has no exported books.")
                return@launch
            }
            pending = books
            preview = com.millerfamily.bible.model.CleanImport.preview(current, books)
        }
    }
    cleanupPreview?.let { count ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { cleanupPreview = null },
            title = { Text("Clear leftover freeform notes") },
            text = {
                Text("${count.summary()} Only the freeform field is cleared, and only when it still matches the cleanup file. Other note fields, highlights, and bookmarks stay. A backup is saved first, so this can be undone.")
            },
            confirmButton = {
                TextButton(onClick = {
                    cleanupPreview = null
                    scope.launch {
                        val cleared = withContext(Dispatchers.IO) {
                            undoFile.writeText(com.millerfamily.bible.model.NoteCodec.toJson(bible.notes.all()))
                            marksFile.writeText("")
                            var countCleared = 0
                            pendingCleanup.forEach { item ->
                                val existing = bible.notes.get(item.bookId, item.chapter, item.verse) ?: return@forEach
                                if (existing.freeform == item.freeform) {
                                    bible.notes.save(com.millerfamily.bible.model.FreeformCleanup.cleared(existing))
                                    countCleared++
                                }
                            }
                            countCleared
                        }
                        NotesRefresh.bump()
                        canUndo = true
                        toast(context, "Cleared $cleared freeform notes.")
                    }
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { cleanupPreview = null }) { Text("Cancel") } },
        )
    }
    preview?.let { count ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text("Import cleaned notes") },
            text = {
                Text("${count.summary()}. ${count.unchanged} already match. A backup of the notes on this phone is saved first, so this can be undone.")
            },
            confirmButton = {
                TextButton(onClick = {
                    preview = null
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            undoFile.writeText(com.millerfamily.bible.model.NoteCodec.toJson(bible.notes.all()))
                            val highlights = bible.notes.marks("highlight")
                            val bookmarks = bible.notes.marks("bookmark")
                            val savedMarks = mutableListOf<String>()
                            pending.forEach { book ->
                                book.verses.forEach { verse ->
                                    val existing = bible.notes.get(book.bookId, verse.chapter, verse.verse)
                                    if (verse.delete) {
                                        if (existing != null) {
                                            bible.notes.delete(book.bookId, verse.chapter, verse.verse)
                                            val inKjv = bible.scripture.verse("kjv", book.bookId, verse.chapter, verse.verse) != null
                                            if (!inKjv) {
                                                highlights.find { it.bookId == book.bookId && it.chapter == verse.chapter && it.verse == verse.verse }?.let { mark ->
                                                    savedMarks += "highlight\t${book.bookId}\t${verse.chapter}\t${verse.verse}\t${mark.color}"
                                                    bible.notes.deleteMark("highlight", book.bookId, verse.chapter, verse.verse)
                                                }
                                                bookmarks.find { it.bookId == book.bookId && it.chapter == verse.chapter && it.verse == verse.verse }?.let {
                                                    savedMarks += "bookmark\t${book.bookId}\t${verse.chapter}\t${verse.verse}\tgold"
                                                    bible.notes.deleteMark("bookmark", book.bookId, verse.chapter, verse.verse)
                                                }
                                            }
                                        }
                                    } else {
                                        bible.notes.save(com.millerfamily.bible.model.CleanImport.merge(existing, book.bookId, verse))
                                    }
                                }
                            }
                            marksFile.writeText(savedMarks.joinToString("\n"))
                        }
                        NotesRefresh.bump()
                        canUndo = true
                        toast(
                            context,
                            if (count.deleted > 0) "Updated ${count.willWrite} verses, deleted ${count.deleted}."
                            else "Imported ${count.willWrite} verses.",
                        )
                    }
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text("Cancel") } },
        )
    }
    Button(onClick = { openZip.launch(arrayOf("application/zip", "application/json", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) {
        Text("Import cleaned notes")
    }
    if (canUndo) {
        OutlinedButton(onClick = {
            scope.launch {
                val restored = withContext(Dispatchers.IO) {
                    if (!undoFile.exists()) return@withContext 0
                    val parsed = com.millerfamily.bible.model.NoteCodec.parseBackup(undoFile.readText())
                    if (parsed.notes.isEmpty()) return@withContext -1
                    bible.notes.all().forEach { bible.notes.delete(it.bookId, it.chapter, it.verse) }
                    parsed.notes.forEach { incoming ->
                        bible.notes.save(
                            com.millerfamily.bible.model.NoteRecord(
                                bookId = incoming.bookId,
                                chapter = incoming.chapter,
                                verse = incoming.verse,
                                acceptedGreek = incoming.acceptedGreek,
                                englishTranslation = incoming.englishTranslation,
                                notableVariants = incoming.notableVariants,
                                synoptic = incoming.synoptic,
                                narrative = incoming.narrative,
                                freeform = incoming.freeform,
                                crossRefs = incoming.crossRefs,
                            ),
                        )
                    }
                    val count = parsed.notes.size
                    if (marksFile.exists()) {
                        marksFile.readLines().forEach { line ->
                            val parts = line.split('\t')
                            if (parts.size >= 5) {
                                bible.notes.putMark(parts[0], parts[1].toInt(), parts[2].toInt(), parts[3].toInt(), parts[4])
                            }
                        }
                    }
                    count
                }
                NotesRefresh.bump()
                if (restored < 0) {
                    toast(context, "The backup could not be read.")
                    return@launch
                }
                toast(context, "Restored $restored notes from the backup.")
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Undo cleaned import") }
    }
}

@Composable
fun CreditsScreen(nav: NavHostController) {
    Column(Modifier.fillMaxSize()) {
        SimpleBar("Credits and license") { nav.popBackStack() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("License", style = MaterialTheme.typography.titleMedium)
            SelectionContainer { Text(ExportPack.license()) }
            Text("Credits", style = MaterialTheme.typography.titleMedium)
            SelectionContainer { Text(ExportPack.credits()) }
        }
    }
}

private fun exportBytes(bible: com.millerfamily.bible.BibleApp): ByteArray {
    val books = ExportPack.fromNotes(bible.notes.all(), bible.settings.displayName.ifBlank { "Joshua Miller" })
    return ExportPack.zip(ExportPack.files(books))
}

private fun writeExportZip(context: android.content.Context, bible: com.millerfamily.bible.BibleApp): java.io.File {
    val dir = java.io.File(context.cacheDir, "share").apply { mkdirs() }
    val file = java.io.File(dir, "miller-family-bible-export.zip")
    file.writeBytes(exportBytes(bible))
    return file
}

private fun shareExport(context: android.content.Context, file: java.io.File) {
    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(android.content.Intent.createChooser(send, "Export all"))
}

private fun loadImport(context: android.content.Context, uri: Uri, nav: NavHostController) {
    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
    if (text.isBlank()) {
        toast(context, "That file was empty.")
        return
    }
    ImportSession.set(text, "File")
    nav.navigate("import")
}

private fun writeBackup(context: android.content.Context, uri: Uri, markdown: Boolean) {
    val bible = context.applicationContext as com.millerfamily.bible.BibleApp
    val notes = bible.notes.all()
    val text = if (markdown) NoteCodec.toMarkdown(notes) else NoteCodec.toJson(notes)
    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(text) }
    toast(context, "Backup saved.")
}
