package com.millerfamily.bible.ui

import androidx.compose.foundation.background
import android.view.WindowManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import android.app.Activity
import com.millerfamily.bible.ReadingSession
import com.millerfamily.bible.data.OriginalText
import com.millerfamily.bible.data.StoredStudyNote
import com.millerfamily.bible.data.VerseText
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.ChapterLines
import com.millerfamily.bible.model.FamilyExperience
import com.millerfamily.bible.model.JumpTarget
import com.millerfamily.bible.model.MillerText
import com.millerfamily.bible.model.NoteRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(nav: NavHostController) {
    val context = LocalContext.current
    val bible = app()
    var query by remember { mutableStateOf("") }
    val jump = Books.parseJump(query)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            ScreenHeader("Miller Family Bible", "Joshua Miller and family")
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                singleLine = true,
                label = { Text("Search or go to Luke 1:37") },
            )
            if (jump != null) {
                TextButton(onClick = {
                    when (jump) {
                        is JumpTarget.Chapter -> nav.navigate("read/${jump.bookId}/${jump.chapter}")
                        is JumpTarget.Verse -> openScripture(nav, jump.ref)
                    }
                }) { Text("Open ${query.trim()}") }
            } else if (query.isNotBlank()) {
                TextButton(onClick = {
                    SearchSession.query = query
                    nav.navigate("search")
                }) { Text("Search for “$query”") }
            }
            if (FamilyExperience.showsImportTools(bible.settings.developerMode)) {
                Button(
                    onClick = { pasteInto(context, nav) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text("Paste notes from clipboard") }
            }
            val book = Books.byId(bible.settings.lastBook)
            TextButton(onClick = {
                val verse = bible.settings.lastVerse
                if (verse > 0) nav.navigate("verse/${book.id}/${bible.settings.lastChapter}/$verse?lxx=false")
                else nav.navigate("read/${book.id}/${bible.settings.lastChapter}")
            }) { Text("Continue in ${book.name} ${bible.settings.lastChapter}") }
            val votd = com.millerfamily.bible.model.VerseOfTheDay.reference(java.time.LocalDate.now().dayOfYear)
            val votdBook = Books.byId(votd.first)
            TextButton(onClick = {
                nav.navigate("verse/${votd.first}/${votd.second}/${votd.third}?lxx=false")
            }) { Text("Verse of the day · ${votdBook.cite(votd.second, votd.third)}") }
            Text("Old Testament", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
        }
        val ot = Books.all.filter { it.testament == "OT" }
        val nt = Books.all.filter { it.testament == "NT" }
        items(ot, key = { it.id }) { book ->
            BookRow(book.name) { nav.navigate("chapters/${book.id}") }
        }
        item {
            Text("New Testament", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
        }
        items(nt, key = { it.id }) { book ->
            BookRow(book.name) { nav.navigate("chapters/${book.id}") }
        }
    }
}

@Composable
private fun BookRow(name: String, onClick: () -> Unit) {
    Text(
        name,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
    )
}

@Composable
fun ChapterScreen(nav: NavHostController, bookId: Int) {
    val book = Books.byId(bookId)
    val bible = app()
    var pickChapter by remember { mutableStateOf<Int?>(null) }
    var pickVerses by remember { mutableStateOf<List<Int>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(pickChapter) {
        val chapter = pickChapter ?: return@LaunchedEffect
        pickVerses = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            bible.scripture.chapter("kjv", bookId, chapter).map { it.verse }
        }
    }
    if (pickChapter != null) {
        AlertDialog(
            onDismissRequest = { pickChapter = null },
            title = { Text("Start at a verse") },
            text = {
                LazyColumn {
                    items(pickVerses.ifEmpty { listOf(1) }) { verse ->
                        Text(
                            com.millerfamily.bible.model.ChapterWords.verse(verse),
                            modifier = Modifier.fillMaxWidth().clickable {
                                val chapter = pickChapter ?: 1
                                pickChapter = null
                                nav.navigate("read/$bookId/$chapter?verse=$verse")
                            }.padding(vertical = 8.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val chapter = pickChapter ?: 1
                    pickChapter = null
                    nav.navigate("read/$bookId/$chapter?verse=1")
                }) { Text("Verse One") }
            },
            dismissButton = { TextButton(onClick = { pickChapter = null }) { Text("Cancel") } },
        )
    }
    Column(Modifier.fillMaxSize()) {
        SimpleBar(book.name) { nav.popBackStack() }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(72.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items((1..book.chapters).toList()) { chapter ->
                if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
                    Text(
                        com.millerfamily.bible.model.ChapterWords.chapter(chapter),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickChapter = chapter }
                            .semantics { contentDescription = com.millerfamily.bible.model.ChapterWords.chapter(chapter) }
                            .padding(vertical = 10.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable { nav.navigate("read/$bookId/$chapter") }
                            .semantics { contentDescription = "Chapter $chapter" }
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(chapter.toString(), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(nav: NavHostController, bookId: Int, chapter: Int, initialVerse: Int = 0) {
    val bible = app()
    val book = Books.byId(bookId)
    val scope = rememberCoroutineScope()
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(initialPage = (chapter - 1).coerceIn(0, book.chapters - 1)) { book.chapters }
    var sheetChapter by remember { mutableStateOf(chapter) }
    var sheetVerse by remember { mutableStateOf(initialVerse.takeIf { it > 0 }) }
    val snackbar = remember { SnackbarHostState() }
    val view = LocalView.current
    DisposableEffect(bible.settings.keepScreenOn) {
        val window = (view.context as Activity).window
        if (bible.settings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    LaunchedEffect(pagerState.currentPage) {
        bible.settings.remember(bookId, pagerState.currentPage + 1)
    }
    LaunchedEffect(chapter, initialVerse) {
        val page = (chapter - 1).coerceIn(0, book.chapters - 1)
        if (pagerState.currentPage != page) pagerState.scrollToPage(page)
        if (initialVerse > 0) {
            sheetChapter = chapter
        }
    }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("${book.name} ${pagerState.currentPage + 1}", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(onClick = { nav.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                val context = LocalContext.current
                var chooseLanguage by remember { mutableStateOf(false) }
                var jump by remember { mutableStateOf(false) }
                Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = {
                    val verse = sheetVerse ?: 1
                    if (com.millerfamily.bible.BuildConfig.USER_EDITION) chooseLanguage = true
                    else startListen(context, bible, bookId, pagerState.currentPage + 1, verse, 0, false)
                }) { Text("Play") }
                IconButton(onClick = { jump = true }) {
                    Icon(Icons.Filled.Search, contentDescription = "Jump to a reference")
                }
                }
                if (jump) JumpDialog(nav) { jump = false }
                if (chooseLanguage) {
                    AlertDialog(
                        onDismissRequest = { chooseLanguage = false },
                        title = { Text("Listen in") },
                        text = { Text("Choose the original language or English.") },
                        confirmButton = {
                            TextButton(onClick = {
                                chooseLanguage = false
                                startListen(context, bible, bookId, pagerState.currentPage + 1, sheetVerse ?: 1, 0, false, original = false)
                            }) { Text("English") }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                chooseLanguage = false
                                startListen(context, bible, bookId, pagerState.currentPage + 1, sheetVerse ?: 1, 0, false, original = true)
                            }) { Text("Original Language") }
                        },
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        androidx.compose.foundation.pager.HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
            ChapterPage(
                bookId,
                page + 1,
                bible.settings.translation,
                bible.settings.showFallbackMarker,
                startVerse = if (page + 1 == chapter) initialVerse else 0,
                onVerse = { verse ->
                    sheetChapter = page + 1
                    sheetVerse = verse
                },
                onStep = { delta ->
                    scope.launch {
                        pagerState.animateScrollToPage((pagerState.currentPage + delta).coerceIn(0, book.chapters - 1))
                    }
                },
            )
        }
    }
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(12.dp))
    }
    if (sheetVerse != null) {
        ModalBottomSheet(onDismissRequest = { sheetVerse = null }) {
            VerseSheet(
                nav,
                bookId,
                sheetChapter,
                sheetVerse ?: 1,
                onOpenVerse = { nextBook, nextChapter, nextVerse ->
                    sheetVerse = null
                    nav.navigate("read/$nextBook/$nextChapter?verse=$nextVerse")
                },
                onDeleted = { deleted ->
                    val reference = deleted.reference
                    sheetVerse = null
                    NotesRefresh.bump()
                    scope.launch {
                        val result = snackbar.showSnackbar(
                            message = "Deleted notes for $reference",
                            actionLabel = "Undo",
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            deleted.restore(bible.notes)
                            NotesRefresh.bump()
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun ChapterPage(
    bookId: Int,
    chapter: Int,
    translation: String,
    showFallback: Boolean,
    onVerse: (Int) -> Unit,
    onStep: (Int) -> Unit,
    startVerse: Int = 0,
) {
    val bible = app()
    val book = Books.byId(bookId)
    var verses by remember { mutableStateOf<List<VerseText>>(emptyList()) }
    var noted by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var highlights by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var bookmarks by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var fallbackVerses by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var beyondKjv by remember { mutableStateOf<Set<Int>>(emptySet()) }
    val listState = rememberLazyListState()
    OnResume("$bookId-$chapter-$translation-${NotesRefresh.generation}") {
        val loaded = withContext(Dispatchers.IO) {
            val scriptureId = if (translation == MillerText.ID) MillerText.FALLBACK else translation
            val base = bible.scripture.chapter(scriptureId, bookId, chapter)
            val kjv = bible.scripture.chapter("kjv", bookId, chapter).map { it.verse }.toSet()
            val records = if (com.millerfamily.bible.BuildConfig.USER_EDITION) bible.builtin.chapter(bookId, chapter) else bible.notes.chapterRecords(bookId, chapter)
            val marked = if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
                bible.builtin.versesWithNotes(bookId, chapter) + bible.notes.allUserNotes().filter { it.first == bookId && it.second == chapter }.map { it.third }
            } else {
                bible.notes.versesWithNotes(bookId, chapter)
            }
            ChapterLines.assemble(base.map { it.verse to it.text }, kjv, records, translation == MillerText.ID) to marked
        }
        val lines = loaded.first
        verses = lines.map { VerseText(it.verse, it.text) }
        fallbackVerses = lines.filter { it.fallback }.map { it.verse }.toSet()
        beyondKjv = lines.filter { it.beyondKjv }.map { it.verse }.toSet()
        noted = loaded.second
        val marks = withContext(Dispatchers.IO) {
            bible.notes.marks("highlight").filter { it.bookId == bookId && it.chapter == chapter } to
                bible.notes.marks("bookmark").filter { it.bookId == bookId && it.chapter == chapter }.map { it.verse }.toSet()
        }
        highlights = marks.first.associate { it.verse to it.color }
        bookmarks = marks.second
    }
    LaunchedEffect(startVerse, verses) {
        if (startVerse > 0) {
            val index = verses.indexOfFirst { it.verse == startVerse }
            if (index >= 0) listState.scrollToItem(index)
        }
    }
    LaunchedEffect(ReadingSession.bookId, ReadingSession.chapter, ReadingSession.verse, verses) {
        if (ReadingSession.bookId == bookId && ReadingSession.chapter == chapter && ReadingSession.verse > 0) {
            val index = verses.indexOfFirst { it.verse == ReadingSession.verse }
            if (index >= 0) listState.animateScrollToItem(index)
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(verses, key = { it.verse }) { verse ->
            VerseRow(
                verse,
                verse.verse in noted,
                highlightColor(highlights[verse.verse].orEmpty()).takeIf { verse.verse in highlights },
                verse.verse in bookmarks,
                ReadingSession.bookId == bookId && ReadingSession.chapter == chapter && ReadingSession.verse == verse.verse,
                verse.verse in fallbackVerses && showFallback,
                verse.verse in beyondKjv,
                onClick = { onVerse(verse.verse) },
                onLongClick = { onVerse(verse.verse) },
            )
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    enabled = chapter > 1,
                    onClick = { onStep(-1) },
                    modifier = Modifier.semantics { contentDescription = "Previous chapter" },
                ) { Text(if (chapter > 1) "‹ ${chapter - 1}" else "") }
                TextButton(
                    enabled = chapter < book.chapters,
                    onClick = { onStep(1) },
                    modifier = Modifier.semantics { contentDescription = "Next chapter" },
                ) { Text(if (chapter < book.chapters) "${chapter + 1} ›" else "") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VerseRow(
    verse: VerseText,
    hasNote: Boolean,
    highlight: Color?,
    bookmarked: Boolean,
    speaking: Boolean,
    fallback: Boolean = false,
    beyondKjv: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    speaking -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    highlight != null -> highlight
                    else -> Color.Transparent
                },
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                verse.verse.toString(),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
            )
            if (fallback) {
                Text(
                    "BSB",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.semantics { contentDescription = "Public-domain text, not yet in the Miller Family Translation" },
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(verse.text, style = scriptureStyle())
            if (beyondKjv) {
                Text(
                    "not in KJV numbering",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.semantics { contentDescription = "Not in KJV numbering" },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VerseScreen(
    nav: NavHostController,
    bookId: Int,
    chapter: Int,
    verse: Int,
    lxx: Boolean,
    endVerse: Int = 0,
    requestedVersion: String = "",
) {
    val context = LocalContext.current
    val bible = app()
    val book = Books.byId(bookId)
    var english by remember { mutableStateOf<String?>(null) }
    var greek by remember { mutableStateOf<OriginalText?>(null) }
    var hebrew by remember { mutableStateOf<OriginalText?>(null) }
    var septuagint by remember { mutableStateOf<OriginalText?>(null) }
    var note by remember { mutableStateOf<NoteRecord?>(null) }
    var neighbors by remember { mutableStateOf<List<Int>>(emptyList()) }
    var chapterVerses by remember { mutableStateOf<List<VerseText>>(emptyList()) }
    var versionNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var userVerses by remember { mutableStateOf<List<com.millerfamily.bible.data.StoredUserVerse>>(emptyList()) }
    var studyNotes by remember { mutableStateOf<List<StoredStudyNote>>(emptyList()) }
    var greekWords by remember { mutableStateOf<List<com.millerfamily.bible.data.WordToken>>(emptyList()) }
    var hebrewWords by remember { mutableStateOf<List<com.millerfamily.bible.data.WordToken>>(emptyList()) }
    var crossRefs by remember { mutableStateOf<List<com.millerfamily.bible.data.CrossRef>>(emptyList()) }
    var shareImage by remember { mutableStateOf(false) }
    var englishFallback by remember { mutableStateOf(false) }
    var showApparatus by remember { mutableStateOf(false) }
    val englishId = when (requestedVersion.uppercase()) {
        "KJV" -> "kjv"
        "WEB" -> "web"
        "BSB" -> "bsb"
        else -> bible.settings.translation
    }
    OnResume("$bookId-$chapter-$verse-$englishId-$requestedVersion-$endVerse") {
        val scriptureId = if (englishId == MillerText.ID) MillerText.FALLBACK else englishId
        val loaded = withContext(Dispatchers.IO) {
            LoadedVerse(
                english = bible.scripture.verse(scriptureId, bookId, chapter, verse),
                greek = if (book.testament == "NT") bible.scripture.original("grc", bookId, chapter, verse) else null,
                hebrew = if (book.testament == "OT") bible.scripture.original("heb", bookId, chapter, verse) else null,
                lxx = if (book.testament == "OT") bible.scripture.original("lxx", bookId, chapter, verse) else null,
                note = if (com.millerfamily.bible.BuildConfig.USER_EDITION) bible.builtin.get(bookId, chapter, verse) else bible.notes.get(bookId, chapter, verse),
                neighbors = bible.scripture.chapter(scriptureId, bookId, chapter).map { it.verse },
                chapterVerses = bible.scripture.chapter(scriptureId, bookId, chapter),
                versionNames = bible.notes.versionNames(),
                userVerses = bible.notes.userVersesAt(bookId, chapter, verse),
                studyNotes = if (bible.settings.showOthers) {
                    bible.notes.visibleStudyNotes(bookId, chapter, verse, bible.settings.hiddenAuthors)
                } else {
                    emptyList()
                },
            )
        }
        val resolvedEnglish = if (englishId == MillerText.ID) {
            MillerText.resolve(loaded.note?.englishTranslation, loaded.english)
        } else {
            loaded.english?.let { com.millerfamily.bible.model.ResolvedVerse(it, false) }
        }
        english = resolvedEnglish?.text
        englishFallback = resolvedEnglish?.fallback == true
        greek = loaded.greek
        hebrew = loaded.hebrew
        septuagint = loaded.lxx
        note = loaded.note
        neighbors = loaded.neighbors
        chapterVerses = loaded.chapterVerses
        versionNames = loaded.versionNames
        userVerses = loaded.userVerses
        studyNotes = loaded.studyNotes
        val studyBits = withContext(Dispatchers.IO) {
            Triple(
                if (book.testament == "NT") bible.study.words("grc", bookId, chapter, verse) else emptyList(),
                if (book.testament == "OT") bible.study.words("heb", bookId, chapter, verse) else emptyList(),
                bible.study.crossReferences(bookId, chapter, verse, 24),
            )
        }
        greekWords = studyBits.first
        hebrewWords = studyBits.second
        crossRefs = studyBits.third
        bible.settings.remember(bookId, chapter, verse)
    }
    if (shareImage) {
        AlertDialog(
            onDismissRequest = { shareImage = false },
            title = { Text("Share as a picture") },
            text = {
                Column {
                    listOf("leather" to "Antique cover", "parchment" to "Parchment", "sepia" to "Sepia", "night" to "Night").forEach { (id, label) ->
                        TextButton(onClick = {
                            val body = english.orEmpty()
                            shareVerseImage(context, book.cite(chapter, verse), body, id)
                            shareImage = false
                        }) { Text(label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { shareImage = false }) { Text("Close") } },
        )
    }
    val rangeEnd = endVerse.takeIf { it > verse } ?: verse
    val wantLxx = lxx || requestedVersion.equals("LXX", true) || requestedVersion.equals("Septuagint", true)
    val wantHebrew = requestedVersion.equals("Hebrew", true)
    val userMatch = userVerses.firstOrNull { it.version.equals(requestedVersion, true) }
        ?: userVerses.firstOrNull { wantLxx && (it.version.equals("LXX", true) || it.version.equals("Septuagint", true)) }
    val bundledLxx = septuagint?.text
    val requestedFound = when {
        requestedVersion.isBlank() -> true
        userMatch != null -> true
        wantLxx && !bundledLxx.isNullOrBlank() -> true
        wantHebrew && hebrew != null -> true
        englishId != bible.settings.translation && !english.isNullOrBlank() -> true
        else -> false
    }
    val index = neighbors.indexOf(verse)
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(book.cite(chapter, verse), style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(onClick = { nav.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                TextButton(
                    onClick = { shareImage = true },
                    modifier = Modifier.semantics { contentDescription = "Share this verse as a picture" },
                ) { Text("Picture") }
                if (FamilyExperience.showsImportTools(bible.settings.developerMode)) {
                    IconButton(onClick = { nav.navigate("editor/$bookId/$chapter/$verse") }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit notes")
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (rangeEnd > verse) {
                item {
                    SectionCard(book.cite(chapter, verse, rangeEnd)) {
                        Text(
                            "Opened at verse $verse. Verses $verse–$rangeEnd are highlighted.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        chapterVerses.filter { it.verse in verse..rangeEnd }.forEach { line ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                                    .background(
                                        MaterialTheme.colorScheme.secondary.copy(alpha = if (line.verse == verse) 0.28f else 0.12f),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .padding(8.dp),
                            ) {
                                Text(
                                    line.verse.toString(),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                                Text(line.text, style = scriptureStyle(), modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            if (requestedVersion.isNotBlank() && !requestedFound) {
                item {
                    Text(
                        "$requestedVersion doesn’t have this verse yet. Showing ${if (book.testament == "OT") "the Hebrew and the English" else "the Greek and the English"}.",
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            userMatch?.let { match ->
                item {
                    SectionCard("${match.version} (your text)") {
                        ScriptureBlock(match.text, rtl = match.text.isMostlyHebrew())
                    }
                }
            }
            if (wantLxx && userMatch == null) {
                item { OriginalCard("Septuagint (Swete)", septuagint, rtl = false, speak = "grc") }
            }
            greek?.let { text ->
                item {
                    SectionCard("SBL Greek New Testament") {
                        SpeakOriginalButton(text.text, "grc")
                        WordLine("grc", text.text, greekWords) { pos ->
                            nav.navigate("word/grc/$bookId/$chapter/$verse/$pos")
                        }
                    }
                    if (text.apparatus != null) {
                        TextButton(onClick = { showApparatus = !showApparatus }) {
                            Text(if (showApparatus) "Hide apparatus" else "SBLGNT apparatus")
                        }
                        if (showApparatus) {
                            Text(text.apparatus, style = scriptureStyle())
                        }
                    }
                }
            }
            hebrew?.let { text ->
                item {
                    SectionCard("Hebrew — Westminster Leningrad Codex") {
                        SpeakOriginalButton(text.text, "heb")
                        WordLine("heb", text.text, hebrewWords) { pos ->
                            nav.navigate("word/heb/$bookId/$chapter/$verse/$pos")
                        }
                        if (text.apparatus != null) {
                            Text(text.apparatus, modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (!wantLxx && book.testament == "OT") {
                item { OriginalCard("Septuagint (Swete)", septuagint, rtl = false, speak = "grc") }
            }
            item {
                SectionCard(translationName(englishId)) {
                    if (english.isNullOrBlank()) {
                        Text("This verse number is not in ${translationName(englishId)}.")
                    } else {
                        if (englishFallback && bible.settings.showFallbackMarker) {
                            Text(
                                "Public-domain text",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        SelectionContainer { ScriptureBlock(english.orEmpty()) }
                    }
                }
            }
            val otherUser = userVerses.filter { shown -> userMatch == null || !shown.version.equals(userMatch.version, true) }
            if (otherUser.isNotEmpty()) {
                item {
                    Text("Your texts", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    otherUser.forEach { extra ->
                        SectionCard(extra.version) {
                            ScriptureBlock(extra.text, rtl = extra.text.isMostlyHebrew())
                        }
                    }
                }
            }
            item {
                FamilyNotes(
                    note,
                    versionNames,
                    onEdit = { nav.navigate("editor/$bookId/$chapter/$verse") },
                    onOpen = { openScripture(nav, it) },
                )
                OthersNotes(studyNotes)
                if (crossRefs.isNotEmpty()) {
                    Text("Cross-references", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    crossRefs.forEach { ref ->
                        TextButton(onClick = {
                            VersePeek.open(ref.bookId, ref.chapter, ref.verse)
                        }) {
                            Text(Books.byId(ref.bookId).cite(ref.chapter, ref.verse))
                        }
                    }
                }
                TextButton(onClick = {
                    val today = todayYmd()
                    bible.notes.saveMemory(
                        com.millerfamily.bible.data.MemoryCard(
                            bookId, chapter, verse, verse, bible.settings.translation,
                            today, 0, 250, 0, 0,
                        ),
                    )
                    toast(context, "Added to memory.")
                }) { Text("Remember this verse") }
            }
            note?.crossRefs?.takeIf { it.isNotEmpty() }?.let { refs ->
                item {
                    Text("Cross-references", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        refs.forEach { label ->
                            OutlinedButton(onClick = {
                                val target = Books.scanLinks(label, versionNames).firstOrNull()?.ref
                                    ?: (Books.parseJump(label) as? JumpTarget.Verse)?.ref
                                if (target != null) openScripture(nav, target)
                            }) { Text(label) }
                        }
                    }
                }
            }
            if (FamilyExperience.showsImportTools(bible.settings.developerMode)) {
                item {
                    Button(onClick = { pasteInto(context, nav) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Paste notes from clipboard")
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(
                        enabled = index > 0,
                        onClick = {
                            val previous = neighbors[index - 1]
                            nav.navigate("verse/$bookId/$chapter/$previous?lxx=false")
                        },
                    ) { Text("Previous verse") }
                    TextButton(
                        enabled = index >= 0 && index < neighbors.lastIndex,
                        onClick = {
                            val next = neighbors[index + 1]
                            nav.navigate("verse/$bookId/$chapter/$next?lxx=false")
                        },
                    ) { Text("Next verse") }
                }
            }
        }
    }
}

private data class LoadedVerse(
    val english: String?,
    val greek: OriginalText?,
    val hebrew: OriginalText?,
    val lxx: OriginalText?,
    val note: NoteRecord?,
    val neighbors: List<Int>,
    val chapterVerses: List<VerseText>,
    val versionNames: List<String>,
    val userVerses: List<com.millerfamily.bible.data.StoredUserVerse>,
    val studyNotes: List<StoredStudyNote> = emptyList(),
)

private fun String.isMostlyHebrew(): Boolean {
    val letters = count { it in '\u0590'..'\u05FF' }
    return letters > 0 && letters * 2 >= count { it.isLetter() }
}

@Composable
private fun OriginalCard(title: String, text: OriginalText?, rtl: Boolean, speak: String? = null) {
    SectionCard(title) {
        if (text == null) {
            Text("No text is bundled for this verse.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            if (speak != null) SpeakOriginalButton(text.text, speak)
            SelectionContainer { ScriptureBlock(text.text, rtl = rtl) }
        }
    }
}

@Composable
private fun FamilyNotes(
    note: NoteRecord?,
    versionNames: List<String>,
    onEdit: () -> Unit,
    onOpen: (com.millerfamily.bible.model.ScriptureRef) -> Unit,
) {
    SectionCard("Family notes") {
        if (note == null || !note.hasContent()) {
            Text("No family notes on this verse yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (FamilyExperience.showsImportTools(app().settings.developerMode)) {
                TextButton(onClick = onEdit) { Text("Add notes") }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NoteBlock(
                    "Original-language text",
                    note.acceptedGreek,
                    versionNames,
                    onOpen,
                    rtl = note.acceptedGreek.isMostlyHebrew(),
                )
                NoteBlock("English translation", note.englishTranslation, versionNames, onOpen)
                NoteBlock("Notable textual variants", note.notableVariants, versionNames, onOpen)
                NoteBlock("Parallels", note.synoptic, versionNames, onOpen)
                NoteBlock("Original narrative / historical sense", note.narrative, versionNames, onOpen)
                NoteBlock("Notes", note.freeform, versionNames, onOpen)
            }
        }
    }
}

@Composable
private fun NoteBlock(
    title: String,
    body: String,
    versionNames: List<String>,
    onOpen: (com.millerfamily.bible.model.ScriptureRef) -> Unit,
    rtl: Boolean = false,
) {
    if (body.isBlank()) return
    Column {
        Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
        LinkedNoteText(body, versionNames, onOpen, rtl = rtl)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleBar(title: String, onBack: () -> Unit) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Start) },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

fun pasteInto(context: android.content.Context, nav: NavHostController) {
    ImportSession.beginClipboardRead()
    nav.navigate("import")
}

object SearchSession {
    var query: String = ""
}
