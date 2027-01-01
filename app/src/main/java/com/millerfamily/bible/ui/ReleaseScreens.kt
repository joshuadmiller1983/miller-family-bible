package com.millerfamily.bible.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.navigation.NavHostController
import com.millerfamily.bible.BibleApp
import com.millerfamily.bible.R
import com.millerfamily.bible.ReminderReceiver
import com.millerfamily.bible.ReminderScheduler
import com.millerfamily.bible.data.MemoryCard
import com.millerfamily.bible.data.WordToken
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.CardState
import com.millerfamily.bible.model.Dates
import com.millerfamily.bible.model.MemoryReview
import com.millerfamily.bible.model.MillerText
import com.millerfamily.bible.model.Morphology
import com.millerfamily.bible.model.ReadingDay
import com.millerfamily.bible.model.ReadingPlans
import com.millerfamily.bible.model.VerseOfTheDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

fun currentPlan(app: BibleApp): List<ReadingDay> = ReminderReceiver.planFor(app)

fun todayYmd(): Int = Dates.ymd(LocalDate.now())

@Composable
fun PlansScreen(nav: NavHostController) {
    val context = LocalContext.current
    val bible = app()
    val scope = rememberCoroutineScope()
    var done by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var hour by remember { mutableStateOf(formatMinute(bible.settings.planMinute)) }
    val plan = currentPlan(bible)
    OnResume(bible.settings.activePlan + bible.settings.customPlan) {
        done = withContext(Dispatchers.IO) { bible.notes.planDays(bible.settings.activePlan) }
    }
    val finished = done.size
    val next = plan.firstOrNull { it.index !in done.keys }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SimpleBar("Reading plans") { nav.popBackStack() }
        Text("Guided studies", style = MaterialTheme.typography.titleMedium)
        Text(
            "The God Who Comes Looking",
            modifier = Modifier.fillMaxWidth().clickable { nav.navigate("guided/guided-braid") }.padding(vertical = 6.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            "The Gift We Keep Trying to Own",
            modifier = Modifier.fillMaxWidth().clickable { nav.navigate("guided/guided-gift") }.padding(vertical = 6.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            "God and the Nations · Advanced, optional",
            modifier = Modifier.fillMaxWidth().clickable { nav.navigate("guided/guided-nations") }.padding(vertical = 6.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        Text("${planTitle(bible.settings.activePlan)} · $finished of ${plan.size} days")
        LinearProgressIndicator(progress = { if (plan.isEmpty()) 0f else finished.toFloat() / plan.size }, modifier = Modifier.fillMaxWidth())
        Text("Streak ${ReadingPlans.streak(done.values.toSet(), todayYmd())} days")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("bible-year" to "Year", "nt-90" to "NT 90", "gospels-30" to "Gospels", "psalms-proverbs" to "Psalms", "custom" to "Custom").forEach { (id, label) ->
                FilterChip(selected = bible.settings.activePlan == id, onClick = { bible.settings.chooseActivePlan(id) }, label = { Text(label) })
            }
        }
        if (bible.settings.activePlan == "custom") {
            CustomPlanEditor(bible.settings.customPlan) { first, last, days ->
                bible.settings.chooseCustomPlan(first, last, days)
            }
        }
        next?.let { day ->
            SectionCard("Day ${day.index + 1}") {
                Column {
                    Text(day.label(), style = MaterialTheme.typography.titleMedium)
                    day.slices.forEach { slice ->
                        TextButton(onClick = { nav.navigate("read/${slice.bookId}/${slice.chapter}") }) {
                            Text(Books.byId(slice.bookId).name + " " + slice.chapter)
                        }
                    }
                    Button(onClick = {
                        scope.launch(Dispatchers.IO) { bible.notes.markPlanDay(bible.settings.activePlan, day.index, todayYmd()) }
                        done = done + (day.index to todayYmd())
                    }) { Text("Mark this day read") }
                }
            }
        } ?: Text("This plan is finished.")
        Text("Recent days", style = MaterialTheme.typography.titleMedium)
        plan.drop((next?.index ?: plan.size).coerceAtLeast(3) - 3).take(8).forEach { day ->
            val checked = day.index in done
            Text(
                "Day ${day.index + 1}: ${day.label()}",
                modifier = Modifier.clickable {
                    scope.launch(Dispatchers.IO) {
                        if (checked) bible.notes.clearPlanDay(bible.settings.activePlan, day.index)
                        else bible.notes.markPlanDay(bible.settings.activePlan, day.index, todayYmd())
                    }
                    done = if (checked) done - day.index else done + (day.index to todayYmd())
                }.padding(vertical = 4.dp),
                color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Daily reminder", modifier = Modifier.weight(1f))
            Switch(checked = bible.settings.planReminder, onCheckedChange = {
                bible.settings.choosePlanReminder(it, parseMinute(hour) ?: bible.settings.planMinute)
                ReminderScheduler.schedule(context)
            })
        }
        ReminderTimeButton(bible.settings.planMinute) { minute ->
            bible.settings.choosePlanReminder(bible.settings.planReminder, minute)
            ReminderScheduler.schedule(context)
            toast(context, "Reminder saved.")
        }
        SavedPlans()
    }
}

@Composable
private fun CustomPlanEditor(spec: String, onSave: (Int, Int, Int) -> Unit) {
    val parts = spec.split(",").mapNotNull { it.toIntOrNull() }
    var first by remember { mutableStateOf((parts.getOrNull(0) ?: 1).toString()) }
    var last by remember { mutableStateOf((parts.getOrNull(1) ?: 66).toString()) }
    var days by remember { mutableStateOf((parts.getOrNull(2) ?: 90).toString()) }
    Text("Custom plan uses book numbers 1–66. Genesis is 1, Matthew is 40, Revelation is 66.")
    OutlinedTextField(first, { first = it.filter { ch -> ch.isDigit() } }, label = { Text("First book") })
    OutlinedTextField(last, { last = it.filter { ch -> ch.isDigit() } }, label = { Text("Last book") })
    OutlinedTextField(days, { days = it.filter { ch -> ch.isDigit() } }, label = { Text("Days") })
    Button(onClick = {
        val a = first.toIntOrNull() ?: return@Button
        val b = last.toIntOrNull() ?: return@Button
        val d = days.toIntOrNull() ?: return@Button
        if (a in 1..66 && b in 1..66 && d in 1..1000) onSave(a, b, d)
    }) { Text("Build this plan") }
}

private fun planTitle(id: String) = when (id) {
    "nt-90" -> "New Testament in 90 days"
    "gospels-30" -> "Gospels in 30 days"
    "psalms-proverbs" -> "Psalms and Proverbs"
    "custom" -> "Custom plan"
    else -> if (id.startsWith("study-") || id.startsWith("shared-")) "Saved plan" else "Bible in a year"
}

@Composable
fun ReminderTimeButton(minute: Int, onSave: (Int) -> Unit) {
    val context = LocalContext.current
    val hour = minute / 60
    val min = minute % 60
    val label = android.text.format.DateFormat.getTimeFormat(context).format(
        java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, min)
        }.time,
    )
    TextButton(onClick = {
        android.app.TimePickerDialog(context, { _, pickedHour, pickedMinute ->
            onSave(pickedHour * 60 + pickedMinute)
        }, hour, min, android.text.format.DateFormat.is24HourFormat(context)).show()
    }) { Text(label) }
}

@Composable
private fun SavedPlans() {
    val bible = app()
    var plans by remember { mutableStateOf(bible.notes.savedPlans()) }
    if (plans.isEmpty()) return
    Text("Saved plans", style = MaterialTheme.typography.titleMedium)
    plans.forEach { (id, name, _) ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, modifier = Modifier.clickable { bible.settings.chooseActivePlan(id) }.padding(vertical = 6.dp))
            TextButton(onClick = {
                bible.notes.deletePlan(id)
                plans = bible.notes.savedPlans()
                if (bible.settings.activePlan == id) bible.settings.chooseActivePlan("bible-year")
            }) { Text("Delete") }
        }
    }
}

fun formatMinute(minute: Int) = "%d:%02d".format(minute / 60, minute % 60)

fun parseMinute(text: String): Int? {
    val parts = text.trim().split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}

@Composable
fun MemoryScreen(nav: NavHostController) {
    val bible = app()
    val scope = rememberCoroutineScope()
    var cards by remember { mutableStateOf<List<MemoryCard>>(emptyList()) }
    var mode by remember { mutableStateOf("ref") }
    var revealed by remember { mutableStateOf(false) }
    var index by remember { mutableIntStateOf(0) }
    OnResume("memory") { cards = withContext(Dispatchers.IO) { bible.notes.memoryCards() } }
    val today = todayYmd()
    val due = cards.filter { it.dueOn <= today }
    val card = due.getOrNull(index.coerceAtMost((due.size - 1).coerceAtLeast(0)))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SimpleBar("Memory") { nav.popBackStack() }
        Text("${due.size} due · ${cards.size} saved")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == "ref", onClick = { mode = "ref"; revealed = false }, label = { Text("Reference") })
            FilterChip(selected = mode == "text", onClick = { mode = "text"; revealed = false }, label = { Text("Text") })
            FilterChip(selected = mode == "letters", onClick = { mode = "letters"; revealed = false }, label = { Text("First letters") })
        }
        if (card == null) {
            Text("Nothing is due. Add a verse from its page with Remember.")
        } else {
            val text = remember(card) { mutableStateOf("") }
            OnResume(card) {
                text.value = withContext(Dispatchers.IO) {
                    val bundledId = if (card.translation == MillerText.ID) MillerText.FALLBACK else card.translation
                    val bundled = bible.scripture.verse(bundledId, card.bookId, card.chapter, card.verse)
                    val noteEnglish = if (card.translation == MillerText.ID) {
                        if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
                            bible.builtin.get(card.bookId, card.chapter, card.verse)?.englishTranslation
                        } else {
                            bible.notes.get(card.bookId, card.chapter, card.verse)?.englishTranslation
                        }
                    } else {
                        null
                    }
                    com.millerfamily.bible.model.VerseDisplay.text(card.translation, noteEnglish, bundled).orEmpty()
                }
            }
            val reference = Books.byId(card.bookId).cite(card.chapter, card.verse, card.endVerse)
            SectionCard(if (revealed) "Answer" else "Card") {
                Column {
                    when {
                        revealed && mode == "text" -> Text(reference, style = MaterialTheme.typography.headlineMedium)
                        revealed -> Text(text.value, style = scriptureStyle())
                        mode == "text" -> Text(text.value, style = scriptureStyle())
                        mode == "letters" -> Text(firstLetters(text.value), style = scriptureStyle())
                        else -> Text(reference, style = MaterialTheme.typography.headlineMedium)
                    }
                    if (!revealed) TextButton(onClick = { revealed = true }) { Text("Show the answer") }
                }
            }
            if (revealed) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Again", 1 to "Good", 2 to "Easy").forEach { (grade, label) ->
                        Button(onClick = {
                            val next = MemoryReview.review(CardState(card.ease, card.interval, card.reps, card.dueOn), grade, today)
                            val saved = card.copy(dueOn = next.due, interval = next.interval, ease = next.ease, reps = next.reps, lapses = card.lapses + if (grade == 0) 1 else 0)
                            cards = cards.map { if (it.sameVerse(card)) saved else it }
                            revealed = false
                            scope.launch(Dispatchers.IO) { bible.notes.saveMemory(saved) }
                        }) { Text(label) }
                    }
                }
            }
            TextButton(onClick = { nav.navigate("verse/${card.bookId}/${card.chapter}/${card.verse}?lxx=false") }) { Text("Open this verse") }
            TextButton(onClick = {
                bible.notes.deleteMemory(card.bookId, card.chapter, card.verse, card.translation)
                cards = cards.filterNot { it.sameVerse(card) }
            }) { Text("Delete memory verse") }
        }
    }
}

private fun MemoryCard.sameVerse(other: MemoryCard) =
    bookId == other.bookId && chapter == other.chapter && verse == other.verse && translation == other.translation

fun firstLetters(text: String): String = text.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ") { word ->
    word.firstOrNull { it.isLetter() }?.toString() ?: ""
}

@Composable
fun ParallelScreen(nav: NavHostController, bookId: Int, chapter: Int) {
    val bible = app()
    val book = Books.byId(bookId)
    var left by remember { mutableStateOf(bible.settings.translation) }
    var right by remember { mutableStateOf(bible.settings.parallelRight) }
    var rows by remember { mutableStateOf<List<Triple<Int, String, String>>>(emptyList()) }
    OnResume("$bookId-$chapter-$left-$right") {
        rows = withContext(Dispatchers.IO) { aligned(bible, bookId, chapter, left, right) }
    }
    Column(Modifier.fillMaxSize()) {
        SimpleBar("${book.name} $chapter") { nav.popBackStack() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Left")
            ChoiceRow(left) { left = it }
            Text("Right")
            ChoiceRow(right) {
                right = it
                bible.settings.chooseParallelRight(it)
            }
            rows.forEach { (verse, a, b) ->
                Column(
                    Modifier.fillMaxWidth().clickable {
                        nav.navigate("verse/$bookId/$chapter/$verse?lxx=${left == "lxx" || right == "lxx"}")
                    }.padding(vertical = 6.dp),
                ) {
                    Text(verse.toString(), color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(a, modifier = Modifier.weight(1f), style = scriptureStyle().let { style ->
                            if (left == "heb") style.copy(textDirection = TextDirection.Rtl) else style
                        })
                        Text(b, modifier = Modifier.weight(1f), style = scriptureStyle().let { style ->
                            if (right == "heb") style.copy(textDirection = TextDirection.Rtl) else style
                        })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRow(selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("mft" to "Miller", "bsb" to "BSB", "web" to "WEB", "kjv" to "KJV", "grc" to "Greek", "heb" to "Hebrew", "lxx" to "LXX").forEach { (id, label) ->
            FilterChip(selected = selected == id, onClick = { onSelect(id) }, label = { Text(label) })
        }
    }
}

private fun aligned(bible: BibleApp, bookId: Int, chapter: Int, left: String, right: String): List<Triple<Int, String, String>> {
    val a = column(bible, bookId, chapter, left)
    val b = column(bible, bookId, chapter, right)
    return (a.keys + b.keys).sorted().map { verse -> Triple(verse, a[verse].orEmpty(), b[verse].orEmpty()) }
}

private fun column(bible: BibleApp, bookId: Int, chapter: Int, id: String): Map<Int, String> {
    return when (id) {
        "mft" -> {
            val own = if (com.millerfamily.bible.BuildConfig.USER_EDITION) bible.builtin.englishForChapter(bookId, chapter) else bible.notes.englishForChapter(bookId, chapter)
            bible.scripture.chapter(MillerText.FALLBACK, bookId, chapter).mapNotNull { verse ->
                MillerText.resolve(own[verse.verse], verse.text)?.let { verse.verse to it.text }
            }.toMap()
        }
        "grc" -> bible.scripture.chapterOriginal("grc", bookId, chapter)
        "heb" -> bible.scripture.chapterOriginal("heb", bookId, chapter)
        "lxx" -> bible.scripture.chapterOriginal("lxx", bookId, chapter)
        else -> bible.scripture.chapter(id, bookId, chapter).associate { it.verse to it.text }
    }
}

@Composable
fun WordScreen(nav: NavHostController, lang: String, bookId: Int, chapter: Int, verse: Int, pos: Int) {
    val bible = app()
    var token by remember { mutableStateOf<WordToken?>(null) }
    var gloss by remember { mutableStateOf("") }
    var definition by remember { mutableStateOf("") }
    var total by remember { mutableIntStateOf(0) }
    var hits by remember { mutableStateOf<List<String>>(emptyList()) }
    OnResume("$lang-$bookId-$chapter-$verse-$pos") {
        val loaded = withContext(Dispatchers.IO) {
            val words = bible.study.words(lang, bookId, chapter, verse)
            val word = words.getOrNull(pos)
            val lex = word?.let { bible.study.lexeme(if (lang == "heb") "H" else "G", it.strong) }
            val found = word?.let { bible.study.concordance(lang, it.lemmaId, 80) }
            Triple(word, lex, found)
        }
        token = loaded.first
        gloss = loaded.second?.gloss.orEmpty()
        definition = loaded.second?.definition.orEmpty()
        total = loaded.third?.first ?: 0
        hits = loaded.third?.second.orEmpty().map { hit ->
            val line = bible.scripture.verse("bsb", hit.bookId, hit.chapter, hit.verse).orEmpty()
            "${Books.byId(hit.bookId).cite(hit.chapter, hit.verse)} — $line"
        }
    }
    val word = token
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SimpleBar("Word") { nav.popBackStack() }
        if (word == null) {
            Text("This word is not in the morphology.")
        } else {
            Text(word.lemma, style = MaterialTheme.typography.headlineMedium)
            val strong = if (word.strong > 0) "${if (lang == "heb") "H" else "G"}${word.strong}" else "Strong’s number is shared by more than one lemma"
            Text(strong, color = MaterialTheme.colorScheme.primary)
            Text(Morphology.explain(word.morph))
            if (gloss.isNotBlank()) Text(gloss, style = MaterialTheme.typography.titleMedium)
            if (definition.isNotBlank()) Text(definition)
            Text("$total occurrence${if (total == 1) "" else "s"}", style = MaterialTheme.typography.titleMedium)
            hits.forEach { line ->
                val cite = line.substringBefore(" —")
                Text(line, modifier = Modifier.clickable {
                    val jump = Books.parseJump(cite)
                    val ref = (jump as? com.millerfamily.bible.model.JumpTarget.Verse)?.ref ?: return@clickable
                    nav.navigate("verse/${ref.bookId}/${ref.chapter}/${ref.verse}?lxx=false")
                }.padding(vertical = 4.dp))
            }
        }
    }
}

fun shareVerseImage(context: android.content.Context, reference: String, text: String, style: String) {
    val width = 1080
    val height = 1350
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val light = style == "parchment" || style == "sepia"
    if (style == "leather") {
        val cover = android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.bible_cover)
        canvas.drawBitmap(cover, null, Rect(0, 0, width, height), null)
        canvas.drawColor(0x88000000.toInt())
    } else {
        canvas.drawColor(when (style) {
            "night" -> 0xFF000000.toInt()
            "sepia" -> 0xFFF3E6D0.toInt()
            else -> 0xFFF6F1E7.toInt()
        })
    }
    val ink = if (light) 0xFF3A2A1A.toInt() else 0xFFF3E6C8.toInt()
    val typeface = ResourcesCompat.getFont(context, R.font.cardo_regular) ?: Typeface.SERIF
    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 54f; this.typeface = typeface }
    val title = Paint(body).apply { textSize = 40f; color = if (light) 0xFF8A4B2F.toInt() else 0xFFE0B07A.toInt() }
    var y = 180f
    canvas.drawText(reference, 90f, y, title)
    y += 80f
    wrap(text, body, width - 180).forEach { line ->
        canvas.drawText(line, 90f, y, body)
        y += 72f
    }
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, "verse.png")
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share verse"))
}

private fun wrap(text: String, paint: Paint, width: Int): List<String> {
    val out = mutableListOf<String>()
    text.split(Regex("\\s+")).filter { it.isNotEmpty() }.let { words ->
        var line = ""
        words.forEach { word ->
            val trial = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(trial) > width && line.isNotEmpty()) {
                out += line
                line = word
            } else {
                line = trial
            }
        }
        if (line.isNotEmpty()) out += line
    }
    return out
}

fun hebrewTokens(text: String): List<String> = text.split(Regex("[\\s־]+")).filter { it.isNotEmpty() }

fun greekTokens(text: String): List<String> = Regex("[\\u0370-\\u03FF\\u1F00-\\u1FFF]+").findAll(text).map { it.value }.toList()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordLine(
    lang: String,
    text: String,
    words: List<WordToken>,
    onWord: (Int) -> Unit,
) {
    val tokens = if (lang == "heb") hebrewTokens(text) else greekTokens(text)
    if (tokens.size != words.size || words.isEmpty()) {
        ScriptureBlock(text, rtl = lang == "heb")
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tokens.forEachIndexed { index, token ->
            Text(
                token,
                modifier = Modifier.clickable { onWord(index) }.padding(vertical = 2.dp),
                style = scriptureStyle().let { style ->
                    if (lang == "heb") style.copy(textDirection = TextDirection.Rtl) else style
                },
            )
        }
    }
}
