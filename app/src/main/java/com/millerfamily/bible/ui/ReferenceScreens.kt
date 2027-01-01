package com.millerfamily.bible.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.millerfamily.bible.model.Books
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private data class ReferenceBook(val id: String, val title: String, val asset: String)

private val referenceBooks = listOf(
    ReferenceBook("words", "Words of Christ", "references/words-of-christ.json"),
    ReferenceBook("beings", "Spiritual Beings in the Bible", "references/spiritual-beings.json"),
    ReferenceBook("realms", "Spiritual Realms in the Bible", "references/spiritual-realms.json"),
    ReferenceBook("festivals", "Festivals and Celebrations of the Bible", "references/festivals.json"),
    ReferenceBook("timeline", "Gospel Timeline: The Four Witness Statements", "references/gospel-timeline.json"),
)

@Composable
fun ReferenceIndexScreen(nav: NavHostController) {
    Column(Modifier.fillMaxSize()) {
        SimpleBar("Reference") { nav.popBackStack() }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "These pages sit at the back of the Bible. A scripture reference opens that verse.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            referenceBooks.forEach { book ->
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.fillMaxWidth().clickable { nav.navigate("reference/${book.id}") }.padding(vertical = 10.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReferenceScreen(nav: NavHostController, id: String) {
    val context = LocalContext.current
    val book = referenceBooks.first { it.id == id }
    val json = remember(id) {
        JSONObject(context.assets.open(book.asset).bufferedReader().use { it.readText() })
    }
    val links = remember(id) {
        if (id != "timeline") emptyMap()
        else {
            val raw = JSONObject(context.assets.open("references/words-of-christ-timeline-links.json").bufferedReader().use { it.readText() })
            val array = raw.getJSONArray("links")
            buildMap {
                for (i in 0 until array.length()) {
                    val link = array.getJSONObject(i)
                    val events = link.getJSONArray("events")
                    for (e in 0 until events.length()) {
                        val order = events.getJSONObject(e).getInt("order")
                        put(order, (get(order) ?: emptyList<String>()) + link.getString("title"))
                    }
                }
            }
        }
    }
    val sections = remember(json) { sectionTitles(id, json) }
    var section by remember { mutableStateOf(sections.firstOrNull().orEmpty()) }
    var sectionsOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        SimpleBar(book.title) { nav.popBackStack() }
        FilterChip(
            selected = true,
            onClick = { sectionsOpen = !sectionsOpen },
            label = { Text(if (sectionsOpen) "$section ▴" else "$section ▾") },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        if (sectionsOpen) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                sections.forEach { title ->
                    FilterChip(
                        selected = section == title,
                        onClick = {
                            section = title
                            sectionsOpen = false
                            scope.launch { listState.scrollToItem(0) }
                        },
                        label = { Text(title) },
                    )
                }
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { ReferenceBody(nav, id, json, links, section) }
        }
    }
}

@Composable
private fun ReferenceBody(nav: NavHostController, id: String, json: JSONObject, links: Map<Int, List<String>>, section: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        json.optString("divineNameNote").takeIf { it.isNotBlank() }?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when (id) {
            "words" -> wordsBody(nav, json, section)
            "beings" -> beingsBody(nav, json, section)
            "realms" -> realmsBody(nav, json, section)
            "festivals" -> festivalsBody(nav, json, section)
            else -> timelineBody(nav, json, links, section)
        }
    }
}

@Composable
private fun wordsBody(nav: NavHostController, json: JSONObject, section: String) {
    val sections = json.getJSONArray("sections")
    for (i in 0 until sections.length()) {
        val block = sections.getJSONObject(i)
        if (block.getString("title") != section) continue
        val entries = block.getJSONArray("entries")
        for (e in 0 until entries.length()) {
            val entry = entries.getJSONObject(e)
            Text(entry.getString("title"), style = MaterialTheme.typography.titleMedium)
            ScriptureLine(nav, entry.optString("reference"))
            entry.optString("setting").takeIf { it.isNotBlank() }?.let { Text(it) }
            val quotes = entry.optJSONArray("quotes") ?: JSONArray()
            for (q in 0 until quotes.length()) {
                val quote = quotes.getJSONObject(q)
                Text(quote.optString("quote"), style = scriptureStyle())
            }
        }
    }
}

@Composable
private fun beingsBody(nav: NavHostController, json: JSONObject, section: String) {
    if (section == "God") {
        val god = json.getJSONObject("god")
        Text(god.optString("note"))
        points(nav, god.optJSONArray("points"))
        return
    }
    val list = if (section == "Named beings") json.getJSONArray("namedBeings") else json.getJSONArray("types")
    for (i in 0 until list.length()) {
        val item = list.getJSONObject(i)
        if (section != "Named beings" && item.optString("group") != section) continue
        entryBlock(nav, item)
    }
}

@Composable
private fun realmsBody(nav: NavHostController, json: JSONObject, section: String) {
    val realms = json.getJSONArray("realms")
    for (i in 0 until realms.length()) {
        val item = realms.getJSONObject(i)
        if (item.optString("group") != section) continue
        entryBlock(nav, item)
    }
}

@Composable
private fun festivalsBody(nav: NavHostController, json: JSONObject, section: String) {
    if (section == "Introduction") {
        val intro = json.getJSONObject("intro")
        Text(intro.optString("note"))
        points(nav, intro.optJSONArray("points"))
        return
    }
    val entries = json.getJSONArray("entries")
    for (i in 0 until entries.length()) {
        val item = entries.getJSONObject(i)
        if (item.optString("group") != section) continue
        Text(item.getString("name"), style = MaterialTheme.typography.titleMedium)
        Text(item.optString("description"))
        item.optString("when").takeIf { it.isNotBlank() }?.let { Text("When: $it") }
        item.optString("whatWasDone").takeIf { it.isNotBlank() }?.let { Text(it) }
        item.optString("meaning").takeIf { it.isNotBlank() }?.let { Text(it) }
        item.optString("jesusAndNT").takeIf { it.isNotBlank() }?.let { LinkedProse(nav, it) }
        refs(nav, item.optJSONArray("refs") ?: item.optJSONArray("keyPassages"))
    }
}

@Composable
private fun timelineBody(nav: NavHostController, json: JSONObject, links: Map<Int, List<String>>, section: String) {
    if (section == "Witness statements") {
        val discrepancies = json.getJSONArray("discrepancies")
        for (i in 0 until discrepancies.length()) {
            val item = discrepancies.getJSONObject(i)
            Text(item.getString("title"), style = MaterialTheme.typography.titleMedium)
            Text(item.optString("issue"))
            val statements = item.optJSONArray("statements") ?: JSONArray()
            for (s in 0 until statements.length()) {
                val statement = statements.getJSONObject(s)
                Text(statement.optString("witness"), color = MaterialTheme.colorScheme.secondary)
                val refs = statement.optJSONArray("references") ?: JSONArray()
                for (r in 0 until refs.length()) ScriptureLine(nav, refs.getJSONObject(r).optString("reference"))
            }
        }
        return
    }
    val events = json.getJSONArray("events")
    for (i in 0 until events.length()) {
        val event = events.getJSONObject(i)
        if (event.optString("phaseTitle") != section) continue
        Text("${event.getInt("order")}. ${event.getString("title")}", style = MaterialTheme.typography.titleMedium)
        val witnesses = event.optJSONArray("witnesses") ?: JSONArray()
        for (w in 0 until witnesses.length()) {
            ScriptureLine(nav, witnesses.getJSONObject(w).optString("reference"))
        }
        event.optString("note").takeIf { it.isNotBlank() }?.let { LinkedProse(nav, it) }
        links[event.getInt("order")].orEmpty().forEach { title ->
            Text("Words of Christ: $title", color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun entryBlock(nav: NavHostController, item: JSONObject) {
    Text(item.getString("name"), style = MaterialTheme.typography.titleMedium)
    Text(item.optString("description"))
    item.optString("notes").takeIf { it.isNotBlank() }?.let { LinkedProse(nav, it) }
    refs(nav, item.optJSONArray("refs"))
}

@Composable
private fun refs(nav: NavHostController, array: JSONArray?) {
    if (array == null) return
    for (i in 0 until array.length()) {
        val ref = array.optJSONObject(i) ?: continue
        ScriptureLine(nav, ref.optString("reference"), ref.optString("quote"))
    }
}

@Composable
private fun points(nav: NavHostController, array: JSONArray?) {
    if (array == null) return
    for (i in 0 until array.length()) LinkedProse(nav, array.optString(i))
}

@Composable
private fun ScriptureLine(nav: NavHostController, reference: String, quote: String = "") {
    if (reference.isBlank()) return
    TextButton(onClick = {
        val hit = Books.findAll(reference).firstOrNull { it.verse != null }
        if (hit != null) VersePeek.open(hit.bookId, hit.chapter, hit.verse ?: 1)
    }) { Text(reference) }
    if (quote.isNotBlank()) Text(quote, style = scriptureStyle())
}

@Composable
private fun LinkedProse(nav: NavHostController, text: String) {
    val hits = remember(text) { Books.findAll(text).filter { it.verse != null } }
    Text(text)
    hits.take(6).forEach { hit ->
        TextButton(onClick = { VersePeek.open(hit.bookId, hit.chapter, hit.verse ?: 1) }) {
            Text(Books.byId(hit.bookId).cite(hit.chapter, hit.verse ?: 1, hit.endVerse))
        }
    }
}

private fun openReference(nav: NavHostController, reference: String) {
    val hit = Books.findAll(reference).firstOrNull { it.verse != null } ?: return
    nav.navigate("read/${hit.bookId}/${hit.chapter}?verse=${hit.verse}")
}

// Kept so scripture buttons can open the reader from a written reference.

private fun sectionTitles(id: String, json: JSONObject): List<String> = when (id) {
    "words" -> json.getJSONArray("sections").objects().map { it.getString("title") }
    "beings" -> listOf("God") + json.getJSONArray("types").objects().map { it.optString("group") }.distinct() + "Named beings"
    "realms" -> json.getJSONArray("groups").objects().map { it.getString("title") }
    "festivals" -> listOf("Introduction") + json.getJSONArray("groups").objects().map { it.getString("title") }
    else -> json.getJSONArray("phases").objects().map { it.getString("title") } + "Witness statements"
}

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
