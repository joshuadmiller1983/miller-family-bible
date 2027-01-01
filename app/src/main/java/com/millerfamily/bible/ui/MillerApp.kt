package com.millerfamily.bible.ui

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.millerfamily.bible.ReadingService
import com.millerfamily.bible.ReadingSession
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import android.net.Uri
import com.millerfamily.bible.BibleApp
import com.millerfamily.bible.BuildConfig
import com.millerfamily.bible.model.ScriptureRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MillerApp(app: BibleApp, initialLink: ScriptureRef?, studyUri: Uri? = null) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val view = LocalView.current
    SideEffect {
        val window = (view.context as Activity).window
        val light = themeUsesLightBars(app.settings.theme, systemDark)
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = light
    }
    MillerTheme(app.settings.theme) {
        var ready by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) {
            try {
                withContext(Dispatchers.IO) {
                    app.scripture.open()
                    app.study.open()
                    if (BuildConfig.USER_EDITION) app.builtin.open() else app.notes.seedSampleIfNeeded()
                    com.millerfamily.bible.ReminderScheduler.schedule(app)
                    com.millerfamily.bible.VotdWidget.refresh(app)
                }
                ready = true
            } catch (e: Exception) {
                error = e.message ?: "The Bible text could not be opened."
            }
        }
        when {
            error != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(error ?: "", style = MaterialTheme.typography.bodyLarge)
            }
            !ready -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> AppScaffold(app, initialLink, studyUri)
        }
    }
}

@Composable
private fun AppScaffold(app: BibleApp, initialLink: ScriptureRef?, studyUri: Uri?) {
    val nav = rememberNavController()
    val context = androidx.compose.ui.platform.LocalContext.current
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route?.substringBefore("?")?.substringBefore("/")
    val topLevel = route in setOf("search", "notes", "more")
    LaunchedEffect(initialLink) {
        val link = initialLink ?: return@LaunchedEffect
        nav.navigate("verse/${link.bookId}/${link.chapter}/${link.verse}?lxx=${link.lxx}")
    }
    LaunchedEffect(Unit) {
        if (app.settings.seenVersion != BuildConfig.VERSION_NAME) nav.navigate("whatsnew")
    }
    LaunchedEffect(studyUri) {
        val uri = studyUri ?: return@LaunchedEffect
        val message = withContext(Dispatchers.IO) { importOpenedFile(context, uri) }
        toast(context, message)
        nav.navigate(if (message.contains("plan", ignoreCase = true)) "plans" else "studies")
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (topLevel) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavItem("Read", route == "home", Icons.Filled.Home) {
                        if (BuildConfig.USER_EDITION) {
                            nav.navigate("home") {
                                popUpTo(nav.graph.findStartDestination().id) { inclusive = false }
                                launchSingleTop = true
                            }
                        } else {
                            nav.navigate("home") { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
                        }
                    }
                    NavItem("Search", route == "search", Icons.Filled.Search) {
                        nav.navigate("search") { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
                    }
                    NavItem("Notes", route == "notes", Icons.Filled.Edit) {
                        nav.navigate("notes") { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
                    }
                    NavItem("More", route == "more", Icons.Filled.Settings) {
                        nav.navigate("more") { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
        if (com.millerfamily.bible.model.PlaybackStop.visible(ReadingSession.playing || ReadingSession.bookId != 0, ReadingSession.originalSpeaking)) {
            Button(
                onClick = {
                    ReadingService.stop(context)
                    ReadingSession.stopOriginal?.invoke()
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics { contentDescription = "Stop reading aloud" },
            ) { Text("Stop") }
        }
        if (ReadingSession.notice.isNotBlank()) {
            Text(ReadingSession.notice, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.primary)
        }
        ListenFailureDialog(onEnglish = {
            val book = ReadingSession.bookId.takeIf { it > 0 } ?: 1
            val chapter = ReadingSession.chapter.takeIf { it > 0 } ?: 1
            startListen(context, app, book, chapter, 1, 0, false, original = false)
        })
        VersePeekHost(nav)
        NavHost(navController = nav, startDestination = "home", modifier = Modifier.weight(1f)) {
            composable("home") { HomeScreen(nav) }
            composable("contents") { ContentsScreen(nav, listen = false) }
            composable("listen") { ContentsScreen(nav, listen = true) }
            composable("library") { ContentsScreen(nav, listen = false) }
            composable(
                "chapters/{bookId}",
                arguments = listOf(navArgument("bookId") { type = NavType.IntType }),
            ) { back ->
                ChapterScreen(nav, back.arguments?.getInt("bookId") ?: 1)
            }
            composable(
                "read/{bookId}/{chapter}?verse={verse}",
                arguments = listOf(
                    navArgument("bookId") { type = NavType.IntType },
                    navArgument("chapter") { type = NavType.IntType },
                    navArgument("verse") { type = NavType.IntType; defaultValue = 0 },
                ),
            ) { back ->
                ReaderScreen(
                    nav,
                    back.arguments?.getInt("bookId") ?: 1,
                    back.arguments?.getInt("chapter") ?: 1,
                    back.arguments?.getInt("verse") ?: 0,
                )
            }
            composable(
                "verse/{bookId}/{chapter}/{verse}?lxx={lxx}&end={end}&version={version}",
                arguments = listOf(
                    navArgument("bookId") { type = NavType.IntType },
                    navArgument("chapter") { type = NavType.IntType },
                    navArgument("verse") { type = NavType.IntType },
                    navArgument("lxx") { type = NavType.BoolType; defaultValue = false },
                    navArgument("end") { type = NavType.IntType; defaultValue = 0 },
                    navArgument("version") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { back ->
                VerseScreen(
                    nav,
                    back.arguments?.getInt("bookId") ?: 1,
                    back.arguments?.getInt("chapter") ?: 1,
                    back.arguments?.getInt("verse") ?: 1,
                    back.arguments?.getBoolean("lxx") ?: false,
                    back.arguments?.getInt("end") ?: 0,
                    back.arguments?.getString("version").orEmpty(),
                )
            }
            composable("importText") { TextImportScreen(nav) }
            composable("search") { SearchScreen(nav) }
            composable("notes") { NotesScreen(nav) }
            composable("import") { ImportScreen(nav) }
            composable(
                "editor/{bookId}/{chapter}/{verse}",
                arguments = listOf(
                    navArgument("bookId") { type = NavType.IntType },
                    navArgument("chapter") { type = NavType.IntType },
                    navArgument("verse") { type = NavType.IntType },
                ),
            ) { back ->
                EditorScreen(
                    nav,
                    back.arguments?.getInt("bookId") ?: 1,
                    back.arguments?.getInt("chapter") ?: 1,
                    back.arguments?.getInt("verse") ?: 1,
                )
            }
            composable("more") { MoreScreen(nav) }
            composable("help") { HelpScreen(nav) }
            composable("about") { AboutScreen(nav) }
            composable("credits") { CreditsScreen(nav) }
            composable("marks") { MarksScreen(nav) }
            composable("studies") { StudiesScreen(nav) }
            composable("study/{id}") { back -> StudyScreen(nav, back.arguments?.getString("id").orEmpty()) }
            composable("sermons") { SermonsScreen(nav) }
            composable("sermon/{id}") { back -> SermonScreen(nav, back.arguments?.getString("id").orEmpty()) }
            composable("whatsnew") { WhatsNewScreen(nav) }
            composable("plans") { PlansScreen(nav) }
            composable("reference") { ReferenceIndexScreen(nav) }
            composable(
                "reference/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { back -> ReferenceScreen(nav, back.arguments?.getString("id").orEmpty()) }
            composable(
                "guided/{planId}",
                arguments = listOf(navArgument("planId") { type = NavType.StringType }),
            ) { back -> GuidedStudyScreen(nav, back.arguments?.getString("planId").orEmpty()) }
            composable(
                "guided/{planId}/{session}",
                arguments = listOf(
                    navArgument("planId") { type = NavType.StringType },
                    navArgument("session") { type = NavType.IntType },
                ),
            ) { back ->
                GuidedSessionScreen(nav, back.arguments?.getString("planId").orEmpty(), back.arguments?.getInt("session") ?: 1)
            }
            composable("hub") { UserHubScreen(nav) }
            composable("listen-help") { ListenHelpScreen(nav) }
            composable("memory") { MemoryScreen(nav) }
            composable(
                "parallel/{bookId}/{chapter}",
                arguments = listOf(
                    navArgument("bookId") { type = NavType.IntType },
                    navArgument("chapter") { type = NavType.IntType },
                ),
            ) { back ->
                ParallelScreen(nav, back.arguments?.getInt("bookId") ?: 1, back.arguments?.getInt("chapter") ?: 1)
            }
            composable(
                "word/{lang}/{bookId}/{chapter}/{verse}/{pos}",
                arguments = listOf(
                    navArgument("lang") { type = NavType.StringType },
                    navArgument("bookId") { type = NavType.IntType },
                    navArgument("chapter") { type = NavType.IntType },
                    navArgument("verse") { type = NavType.IntType },
                    navArgument("pos") { type = NavType.IntType },
                ),
            ) { back ->
                WordScreen(
                    nav,
                    back.arguments?.getString("lang").orEmpty(),
                    back.arguments?.getInt("bookId") ?: 1,
                    back.arguments?.getInt("chapter") ?: 1,
                    back.arguments?.getInt("verse") ?: 1,
                    back.arguments?.getInt("pos") ?: 0,
                )
            }
        }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = label) },
        label = { Text(label) },
    )
}
