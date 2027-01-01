package com.millerfamily.bible.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.JumpTarget

@Composable
fun JumpDialog(nav: NavHostController, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var bookId by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Go to") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("John 3:16 or Rom 8") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                val chosen = bookId
                if (chosen == null) {
                    Books.all.forEach { book ->
                        Text(
                            book.name,
                            modifier = Modifier.fillMaxWidth().clickable { bookId = book.id }.padding(vertical = 8.dp),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                } else {
                    val book = Books.byId(chosen)
                    Text(book.name, style = MaterialTheme.typography.titleMedium)
                    for (chapter in 1..book.chapters) {
                        Text(
                            chapter.toString(),
                            modifier = Modifier.fillMaxWidth().clickable {
                                onClose()
                                nav.navigate("read/$chosen/$chapter")
                            }.padding(vertical = 6.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val jump = Books.parseJump(query) ?: return@TextButton
                onClose()
                when (jump) {
                    is JumpTarget.Chapter -> nav.navigate("read/${jump.bookId}/${jump.chapter}")
                    is JumpTarget.Verse -> nav.navigate("read/${jump.ref.bookId}/${jump.ref.chapter}?verse=${jump.ref.verse}")
                }
            }) { Text("Go") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
