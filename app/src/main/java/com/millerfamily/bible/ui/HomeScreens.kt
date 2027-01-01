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
        Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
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
        val votd = com.millerfamily.bible.model.VerseOfTheDay.reference(LocalDate.now().dayOfYear)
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
fun UserHubScreen(nav: NavHostController) {
    MoreScreen(nav)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ContentsScreen(nav: NavHostController, listen: Boolean) {
    val context = LocalContext.current
    val bible = app()
    var openBook by remember { mutableStateOf<Int?>(null) }
    var pendingListen by remember { mutableStateOf<(() -> Unit)?>(null) }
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
                        if (listen) startListen(context, bible, last.id, bible.settings.lastChapter, verse, 0, false)
                        nav.navigate("read/${last.id}/${bible.settings.lastChapter}")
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
                        if (listen) startListen(context, bible, book.id, chapter, 1, 0, false)
                        nav.navigate("read/${book.id}/$chapter")
                    }
                }
            }
            item { Text("New Testament", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp)) }
            items(Books.all.filter { it.testament == "NT" }, key = { it.id }) { book ->
                BookBlock(book.name, book.chapters, openBook == book.id, { openBook = if (openBook == book.id) null else book.id }) { chapter ->
                    listenThen {
                        if (listen) startListen(context, bible, book.id, chapter, 1, 0, false)
                        nav.navigate("read/${book.id}/$chapter")
                    }
                }
            }
        }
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
        if (open) {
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
