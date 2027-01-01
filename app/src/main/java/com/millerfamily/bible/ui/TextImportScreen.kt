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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.UserTextParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TextImportScreen(nav: NavHostController) {
    val context = LocalContext.current
    val bible = app()
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var parsed by remember { mutableStateOf(UserTextParser.parse("")) }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = readUri(context, uri)
            if (text.isBlank()) toast(context, "That file was empty.")
            else {
                TextImportSession.set(text, "File")
            }
        }
    }
    LaunchedEffect(TextImportSession.generation) {
        val result = withContext(Dispatchers.Default) { UserTextParser.parse(TextImportSession.raw) }
        parsed = result
        if (name.isBlank() && !result.suggestedName.isNullOrBlank()) name = result.suggestedName
    }
    Column(Modifier.fillMaxSize()) {
        SimpleBar("Import a text") { nav.popBackStack() }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    "Name the version, then paste lines like “Gen 18:14 …” or import CSV or JSON. Later imports add to the same name, so you can fill it in gradually.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    singleLine = true,
                    label = { Text("Version name, such as LXX") },
                )
                Button(
                    onClick = {
                        val text = readClipboard(context)
                        if (text.isBlank()) toast(context, "The clipboard is empty.")
                        else TextImportSession.set(text, "Clipboard")
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text("Paste from clipboard") }
                Button(
                    onClick = { openFile.launch(arrayOf("text/*", "application/json", "text/comma-separated-values", "application/octet-stream")) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Choose a file") }
                Text(
                    if (TextImportSession.raw.isBlank()) "Nothing loaded yet."
                    else "Loaded ${TextImportSession.label}. ${parsed.verses.size} verse${if (parsed.verses.size == 1) "" else "s"} recognized.",
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (parsed.warnings.isNotEmpty()) {
                item {
                    parsed.warnings.take(8).forEach { warning ->
                        Text(warning, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = !replace, onClick = { replace = false })
                    Text("Add these verses to the version")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = replace, onClick = { replace = true })
                    Text("Replace every verse already stored under this name")
                }
            }
            items(parsed.verses.take(12)) { verse ->
                val book = Books.byId(verse.bookId)
                Text("${book.cite(verse.chapter, verse.verse)}  ${verse.text.take(140)}", style = scriptureStyle())
            }
            if (parsed.verses.size > 12) {
                item { Text("And ${parsed.verses.size - 12} more.") }
            }
            item {
                Button(
                    enabled = name.isNotBlank() && parsed.verses.isNotEmpty() && !saving,
                    onClick = {
                        saving = true
                        val versionName = name.trim()
                        scope.launch {
                            val count = withContext(Dispatchers.IO) {
                                bible.notes.importUserText(versionName, parsed.verses, replace)
                            }
                            toast(context, "Saved $count verse${if (count == 1) "" else "s"} in $versionName.")
                            nav.popBackStack()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (saving) "Saving…" else "Save version") }
            }
        }
    }
}

private fun readUri(context: android.content.Context, uri: Uri): String {
    return context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
}
