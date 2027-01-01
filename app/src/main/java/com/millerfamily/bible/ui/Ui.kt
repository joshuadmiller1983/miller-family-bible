package com.millerfamily.bible.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.millerfamily.bible.BibleApp
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.ScriptureRef

@Composable
fun app(): BibleApp = LocalContext.current.applicationContext as BibleApp

@Composable
fun scriptureStyle(): TextStyle {
    val settings = app().settings
    val size = 20f * settings.fontScale
    val family = when (settings.fontFamily) {
        "serif" -> FontFamily.Serif
        "sans" -> FontFamily.SansSerif
        else -> ScriptureFont
    }
    return TextStyle(
        fontFamily = family,
        fontSize = size.sp,
        lineHeight = (size * settings.lineSpacing).sp,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
fun OnResume(key: Any?, block: suspend () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var generation by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) generation++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(generation, key) { block() }
}

@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
fun LinkedNoteText(
    text: String,
    versionNames: List<String>,
    onOpen: (ScriptureRef) -> Unit,
    rtl: Boolean = false,
) {
    val direction = if (rtl) TextDirection.Rtl else TextDirection.Ltr
    val links = remember(text, versionNames) { Books.scanLinks(text, versionNames) }
    if (links.isEmpty()) {
        Text(text, style = scriptureStyle().copy(textDirection = direction))
        return
    }
    val color = MaterialTheme.colorScheme.primary
    val annotated = buildAnnotatedString {
        var cursor = 0
        links.forEach { link ->
            if (link.start > cursor) append(text.substring(cursor, link.start.coerceAtMost(text.length)))
            val slice = text.substring(link.start.coerceAtMost(text.length), link.end.coerceAtMost(text.length))
            val target = link.ref
            withLink(
                LinkAnnotation.Clickable(
                    tag = "ref-${link.start}",
                    styles = TextLinkStyles(SpanStyle(color = color, textDecoration = TextDecoration.Underline)),
                    linkInteractionListener = { onOpen(target) },
                ),
            ) {
                append(slice)
            }
            cursor = link.end
        }
        if (cursor < text.length) append(text.substring(cursor))
    }
    Text(annotated, style = scriptureStyle().copy(textDirection = direction))
}

@Composable
fun ScriptureBlock(text: String, rtl: Boolean = false) {
    Text(
        text = text,
        style = scriptureStyle().copy(
            textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun ScreenHeader(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        if (subtitle != null) {
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
fun LabeledRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, color = MaterialTheme.colorScheme.onSurface)
    }
}
