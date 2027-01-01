package com.millerfamily.bible.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import com.millerfamily.bible.BuildConfig
import com.millerfamily.bible.model.MillerText
import com.millerfamily.bible.model.VerseDisplay
import org.json.JSONObject

@Composable
fun GuidedStudyScreen(nav: NavHostController, planId: String) {
    val context = LocalContext.current
    val bible = app()
    val plan = remember(planId) {
        JSONObject(context.assets.open("studies/$planId.json").bufferedReader().use { it.readText() })
    }
    var done by remember { mutableStateOf(bible.notes.planDays(planId)) }
    val sessions = plan.getJSONArray("sessions")
    Column(Modifier.fillMaxSize()) {
        SimpleBar(plan.getString("title")) { nav.popBackStack() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(plan.optString("subtitle"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (plan.optBoolean("advanced")) Text("Advanced · optional", color = MaterialTheme.colorScheme.primary)
            Text(plan.optString("description"))
            Text(plan.optString("howToUse"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${done.size} of ${sessions.length()} sessions marked", style = MaterialTheme.typography.titleMedium)
            for (i in 0 until sessions.length()) {
                val session = sessions.getJSONObject(i)
                val number = session.getInt("session")
                Text(
                    "Session $number · ${session.getString("title")}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (number in done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.fillMaxWidth().clickable { nav.navigate("guided/$planId/$number") }.padding(vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
fun GuidedSessionScreen(nav: NavHostController, planId: String, sessionNumber: Int) {
    val context = LocalContext.current
    val bible = app()
    val plan = remember(planId) {
        JSONObject(context.assets.open("studies/$planId.json").bufferedReader().use { it.readText() })
    }
    val session = remember(planId, sessionNumber) {
        val sessions = plan.getJSONArray("sessions")
        (0 until sessions.length()).map { sessions.getJSONObject(it) }.first { it.getInt("session") == sessionNumber }
    }
    var done by remember { mutableStateOf(sessionNumber in bible.notes.planDays(planId)) }
    Column(Modifier.fillMaxSize()) {
        SimpleBar(session.getString("title")) { nav.popBackStack() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(session.optString("focus"))
            val passages = session.getJSONArray("passages")
            for (i in 0 until passages.length()) {
                val passage = passages.getJSONObject(i)
                PassageBlock(nav, passage)
            }
            Text("Connection", style = MaterialTheme.typography.titleMedium)
            Text(session.optString("connection"))
            Text("Questions", style = MaterialTheme.typography.titleMedium)
            val questions = session.optJSONArray("questions")
            if (questions != null) for (q in 0 until questions.length()) Text("• ${questions.getString(q)}")
            session.optJSONObject("testItHardest")?.let { hard ->
                Text("Test it at the hardest place", style = MaterialTheme.typography.titleMedium)
                PassageBlock(nav, hard)
                Text(hard.optString("note"))
            }
            Text(session.optString("closing"), style = MaterialTheme.typography.titleMedium)
            session.optString("interpretationNote").takeIf { it.isNotBlank() }?.let {
                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = {
                if (done) bible.notes.clearPlanDay(planId, sessionNumber) else bible.notes.markPlanDay(planId, sessionNumber, todayYmd())
                done = !done
            }, modifier = Modifier.fillMaxWidth()) {
                Text(if (done) "Marked read" else "Mark this session read")
            }
        }
    }
}

@Composable
private fun PassageBlock(nav: NavHostController, passage: JSONObject) {
    val bible = app()
    val bookId = passage.getInt("bookId")
    val chapter = passage.getInt("chapter")
    val start = passage.optInt("verseStart", passage.optInt("verse", 1))
    val end = passage.optInt("verseEnd", start)
    TextButton(onClick = { nav.navigate("read/$bookId/$chapter?verse=$start") }) {
        Text(passage.optString("reference"))
    }
    val text = remember(passage.toString()) {
        (start..end).mapNotNull { verse ->
            val english = if (BuildConfig.USER_EDITION) {
                bible.builtin.get(bookId, chapter, verse)?.englishTranslation
            } else {
                bible.notes.get(bookId, chapter, verse)?.englishTranslation
            }
            val fallback = bible.scripture.verse(MillerText.FALLBACK, bookId, chapter, verse)
            VerseDisplay.text(MillerText.ID, english, fallback)?.let { "$verse $it" }
        }.joinToString("\n")
    }
    Text(text, style = scriptureStyle())
}
