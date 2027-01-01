package com.millerfamily.bible.ui

import android.Manifest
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.FamilyExperience
import java.time.LocalDate

@Composable
fun HomeScreen(nav: NavHostController) {
    val bible = app()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val votd = com.millerfamily.bible.model.VerseOfTheDay.reference(LocalDate.now().dayOfYear)
        if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
            UserHome(nav, votd)
            return@Column
        }
        Text("Miller Family Bible", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text("Joshua Miller and family", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Button(
            onClick = { nav.navigate("contents") },
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp).semantics { contentDescription = "Read" },
        ) { Text("Read", style = MaterialTheme.typography.titleLarge) }
        Button(
            onClick = { nav.navigate("listen") },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Listen" },
        ) { Text("Listen", style = MaterialTheme.typography.titleLarge) }
        TextButton(onClick = {
            nav.navigate("read/${votd.first}/${votd.second}?verse=${votd.third}")
        }) { Text("Verse of the day · ${Books.byId(votd.first).cite(votd.second, votd.third)}") }
        TextButton(onClick = { nav.navigate("search") }) { Text("Search") }
        TextButton(onClick = { nav.navigate("more") }) { Text("Settings") }
        if (FamilyExperience.showsImportTools(bible.settings.developerMode)) {
            TextButton(onClick = { nav.navigate("notes") }) { Text("Notes") }
        }
    }
}

@Composable
private fun HomeChoice(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun UserHome(nav: NavHostController, votd: Triple<Int, Int, Int>) {
    val bible = app()
    var verseText by remember { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(votd) {
        verseText = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val english = bible.builtin.get(votd.first, votd.second, votd.third)?.englishTranslation
            val fallback = bible.scripture.verse("bsb", votd.first, votd.second, votd.third)
            com.millerfamily.bible.model.VerseDisplay.text("mft", english, fallback).orEmpty()
        }
    }
    Column(
        Modifier.fillMaxWidth().clickable { nav.navigate("read/${votd.first}/${votd.second}?verse=${votd.third}") },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            verseText,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
            ),
            textAlign = TextAlign.Center,
        )
        Text(
            Books.byId(votd.first).cite(votd.second, votd.third),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    HomeChoice("Read") { nav.navigate("contents") }
    HomeChoice("Listen") { nav.navigate("listen") }
    HomeChoice("More") { nav.navigate("hub") }
    Text(
        "The Miller Family Bible",
        color = androidx.compose.ui.graphics.Color(0xFFD4AF67),
        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Serif),
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 28.dp, bottom = 12.dp),
    )
}

@Composable
fun UserHubScreen(nav: NavHostController) {
    val votd = com.millerfamily.bible.model.VerseOfTheDay.reference(LocalDate.now().dayOfYear)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SimpleBar("More") { nav.popBackStack() }
        HomeChoice("Reference") { nav.navigate("reference") }
        HomeChoice("Verse of the day") { nav.navigate("read/${votd.first}/${votd.second}?verse=${votd.third}") }
        HomeChoice("Search") { nav.navigate("search") }
        HomeChoice("Reading plans") { nav.navigate("plans") }
        HomeChoice("Memory verses") { nav.navigate("memory") }
        HomeChoice("Highlights\nand bookmarks") { nav.navigate("marks") }
        HomeChoice("Shared Notes") { nav.navigate("studies") }
        HomeChoice("Sermons") { nav.navigate("sermons") }
        HomeChoice("Listen help") { nav.navigate("listen-help") }
        HomeChoice("Settings") { nav.navigate("more") }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ContentsScreen(nav: NavHostController, listen: Boolean) {
    val context = LocalContext.current
    val bible = app()
    var openBook by remember { mutableStateOf<Int?>(null) }
    var pendingListen by remember { mutableStateOf<(() -> Unit)?>(null) }
    var listenBook by remember { mutableStateOf<Int?>(null) }
    var listenChapter by remember { mutableStateOf(1) }
    var listenVerses by remember { mutableStateOf<List<Int>>(emptyList()) }
    var listenVerse by remember { mutableStateOf<Int?>(null) }
    val userListen = listen && com.millerfamily.bible.BuildConfig.USER_EDITION
    androidx.compose.runtime.LaunchedEffect(listenBook, listenChapter) {
        val bookId = listenBook ?: return@LaunchedEffect
        listenVerses = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            bible.scripture.chapter("kjv", bookId, listenChapter).map { it.verse }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingListen?.invoke()
        pendingListen = null
    }
    fun listenThen(block: () -> Unit) {
        val needs = listen && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needs) {
            pendingListen = {
                com.millerfamily.bible.ReadingSession.notice = "Lock-screen controls need notification permission."
                block()
            }
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            block()
        }
    }
    val last = Books.byId(bible.settings.lastBook)
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(if (listen) "Listen" else "Read", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(onClick = { nav.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                TextButton(onClick = {
                    val verse = bible.settings.lastVerse.coerceAtLeast(1)
                    listenThen {
                        if (userListen) {
                            listenBook = last.id
                            listenChapter = bible.settings.lastChapter
                            listenVerse = verse
                        } else {
                            if (listen) startListen(context, bible, last.id, bible.settings.lastChapter, verse, 0, false)
                            nav.navigate("read/${last.id}/${bible.settings.lastChapter}")
                        }
                    }
                }) {
                    Text(
                        if (listen) "Continue listening in ${last.name} ${bible.settings.lastChapter}"
                        else "Continue reading ${last.name} ${bible.settings.lastChapter}",
                    )
                }
            }
            item { Text("Old Testament", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp)) }
            items(Books.all.filter { it.testament == "OT" }, key = { it.id }) { book ->
                BookBlock(book.name, book.chapters, openBook == book.id, { openBook = if (openBook == book.id) null else book.id }) { chapter ->
                    listenThen {
                        if (userListen) {
                            listenBook = book.id
                            listenChapter = chapter
                            listenVerse = null
                        } else if (listen) {
                            startListen(context, bible, book.id, chapter, 1, 0, false)
                            nav.navigate("read/${book.id}/$chapter")
                        } else if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
                            listenBook = book.id
                            listenChapter = chapter
                            listenVerse = null
                        } else {
                            nav.navigate("read/${book.id}/$chapter")
                        }
                    }
                }
            }
            item { Text("New Testament", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp)) }
            items(Books.all.filter { it.testament == "NT" }, key = { it.id }) { book ->
                BookBlock(book.name, book.chapters, openBook == book.id, { openBook = if (openBook == book.id) null else book.id }) { chapter ->
                    listenThen {
                        if (userListen) {
                            listenBook = book.id
                            listenChapter = chapter
                            listenVerse = null
                        } else if (listen) {
                            startListen(context, bible, book.id, chapter, 1, 0, false)
                            nav.navigate("read/${book.id}/$chapter")
                        } else if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
                            listenBook = book.id
                            listenChapter = chapter
                            listenVerse = null
                        } else {
                            nav.navigate("read/${book.id}/$chapter")
                        }
                    }
                }
            }
        }
    }
    val pickingVerse = listenBook != null && listenVerse == null && (userListen || (!listen && com.millerfamily.bible.BuildConfig.USER_EDITION))
    if (pickingVerse) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { listenBook = null },
            title = { Text("Start at a verse") },
            text = {
                LazyColumn {
                    items(listenVerses.ifEmpty { listOf(1) }) { verse ->
                        Text(
                            com.millerfamily.bible.model.ChapterWords.verse(verse),
                            modifier = Modifier.fillMaxWidth().clickable { listenVerse = verse }.padding(vertical = 8.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { listenVerse = listenVerses.firstOrNull() ?: 1 }) { Text("Verse One") }
            },
            dismissButton = { TextButton(onClick = { listenBook = null }) { Text("Cancel") } },
        )
    }
    if (!listen && listenBook != null && listenVerse != null) {
        val bookId = listenBook ?: 1
        val verse = listenVerse ?: 1
        androidx.compose.runtime.LaunchedEffect(bookId, listenChapter, verse) {
            nav.navigate("read/$bookId/$listenChapter?verse=$verse")
            listenBook = null
            listenVerse = null
        }
    }
    if (userListen && listenBook != null && listenVerse != null) {
        val bookId = listenBook ?: 1
        val verse = listenVerse ?: 1
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { listenVerse = null; listenBook = null },
            title = { Text("Listen in") },
            text = { Text("Choose the original language or English.") },
            confirmButton = {
                TextButton(onClick = {
                    startListen(context, bible, bookId, listenChapter, verse, 0, false, original = false)
                    nav.navigate("read/$bookId/$listenChapter?verse=$verse")
                    listenBook = null
                    listenVerse = null
                }) { Text("English") }
            },
            dismissButton = {
                TextButton(onClick = {
                    startListen(context, bible, bookId, listenChapter, verse, 0, false, original = true)
                    nav.navigate("read/$bookId/$listenChapter?verse=$verse")
                    listenBook = null
                    listenVerse = null
                }) { Text("Original Language") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookBlock(name: String, chapters: Int, open: Boolean, onToggle: () -> Unit, onChapter: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            name,
            style = MaterialTheme.typography.titleLarge,
            color = if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .semantics { contentDescription = if (open) "Hide $name chapters" else "Show $name chapters" }
                .padding(vertical = 10.dp),
        )
        if (open && com.millerfamily.bible.BuildConfig.USER_EDITION) {
            Column(Modifier.padding(bottom = 8.dp)) {
                for (chapter in 1..chapters) {
                    Text(
                        com.millerfamily.bible.model.ChapterWords.chapter(chapter),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onChapter(chapter) }
                            .semantics { contentDescription = "$name ${com.millerfamily.bible.model.ChapterWords.chapter(chapter)}" }
                            .padding(vertical = 10.dp),
                    )
                }
            }
        } else if (open) {
            FlowRow(
                modifier = Modifier.padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (chapter in 1..chapters) {
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                            .clickable { onChapter(chapter) }
                            .semantics { contentDescription = "$name chapter $chapter" }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(chapter.toString(), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
