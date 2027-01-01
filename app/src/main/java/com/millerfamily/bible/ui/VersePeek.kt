package com.millerfamily.bible.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.MillerText
import com.millerfamily.bible.model.ScriptureRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VersePeek {
    var target by mutableStateOf<ScriptureRef?>(null)
        private set

    fun open(bookId: Int, chapter: Int, verse: Int) {
        target = ScriptureRef(bookId, chapter, verse)
    }

    fun close() {
        target = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersePeekHost(nav: NavHostController) {
    val target = VersePeek.target ?: return
    val context = LocalContext.current
    val bible = app()
    var text by remember(target) { mutableStateOf("") }
    var notes by remember(target) { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(target) {
        val loaded = withContext(Dispatchers.IO) {
            val base = bible.scripture.verse("bsb", target.bookId, target.chapter, target.verse)
            val stored = if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
                bible.builtin.get(target.bookId, target.chapter, target.verse)
            } else {
                bible.notes.get(target.bookId, target.chapter, target.verse)
            }
            val english = if (bible.settings.translation == MillerText.ID) {
                MillerText.resolve(stored?.englishTranslation, base)?.text
            } else {
                bible.scripture.verse(bible.settings.translation, target.bookId, target.chapter, target.verse)
            }.orEmpty()
            val body = listOf(stored?.narrative, stored?.notableVariants, stored?.synoptic, stored?.freeform)
                .filter { !it.isNullOrBlank() }
                .joinToString("\n\n")
            english to body
        }
        text = loaded.first
        notes = loaded.second
    }
    ModalBottomSheet(onDismissRequest = { VersePeek.close() }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(Books.byId(target.bookId).cite(target.chapter, target.verse), style = MaterialTheme.typography.headlineMedium)
            Text(text, style = scriptureStyle())
            if (notes.isNotBlank()) {
                Text("Notes", style = MaterialTheme.typography.titleMedium)
                Text(notes)
            }
            Button(onClick = {
                startListen(context, bible, target.bookId, target.chapter, target.verse, 0, false)
            }, modifier = Modifier.fillMaxWidth()) { Text("Play") }
            TextButton(onClick = {
                val bookId = target.bookId
                val chapter = target.chapter
                val verse = target.verse
                VersePeek.close()
                nav.navigate("read/$bookId/$chapter?verse=$verse")
            }) { Text("Go to chapter") }
        }
    }
}
