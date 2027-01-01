package com.millerfamily.bible.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.millerfamily.bible.R

val ScriptureFont = FontFamily(
    Font(R.font.cardo_regular, FontWeight.Normal),
    Font(R.font.cardo_bold, FontWeight.Bold),
    Font(R.font.cardo_italic, FontWeight.Normal, FontStyle.Italic),
)

private val Wine = Color(0xFF6E2B3A)
private val WineDark = Color(0xFF8C3A4C)
private val Ink = Color(0xFF1E1A16)
private val Paper = Color(0xFFF6F1E7)
private val PaperCard = Color(0xFFFFFBF4)
private val Line = Color(0xFFE4D9C6)
private val Moss = Color(0xFF1F4A3A)
private val Night = Color(0xFF141210)
private val NightCard = Color(0xFF221E1A)
private val Cream = Color(0xFFF3EBDD)
private val Gold = Color(0xFFE0B07A)
private val NightLine = Color(0xFF3A342C)

private val LightColors = lightColorScheme(
    primary = Wine,
    onPrimary = Color(0xFFFFF8F4),
    secondary = Moss,
    onSecondary = Color(0xFFF4FFF8),
    background = Paper,
    onBackground = Ink,
    surface = PaperCard,
    onSurface = Ink,
    surfaceVariant = Color(0xFFEFE6D6),
    onSurfaceVariant = Color(0xFF5C5348),
    outline = Line,
)

private val DarkColors = darkColorScheme(
    primary = Gold,
    onPrimary = Color(0xFF2A2116),
    secondary = Color(0xFF8FCBB0),
    onSecondary = Color(0xFF10241C),
    background = Night,
    onBackground = Cream,
    surface = NightCard,
    onSurface = Cream,
    surfaceVariant = Color(0xFF2C2823),
    onSurfaceVariant = Color(0xFFC9BBA8),
    outline = NightLine,
)

private val SepiaColors = lightColorScheme(
    primary = Color(0xFF8A4B2F),
    onPrimary = Color(0xFFFFF8F0),
    secondary = Color(0xFF6B5344),
    onSecondary = Color(0xFFFFF8F0),
    background = Color(0xFFF3E6D0),
    onBackground = Color(0xFF3A2A1A),
    surface = Color(0xFFF8EEDD),
    onSurface = Color(0xFF3A2A1A),
    surfaceVariant = Color(0xFFE7D3B4),
    onSurfaceVariant = Color(0xFF5C4636),
    outline = Color(0xFFD2B48C),
)

private val BlackColors = darkColorScheme(
    primary = Gold,
    onPrimary = Color(0xFF1A140C),
    secondary = Color(0xFF8FCBB0),
    onSecondary = Color(0xFF04110C),
    background = Color(0xFF000000),
    onBackground = Color(0xFFE8E0D4),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFE8E0D4),
    surfaceVariant = Color(0xFF161616),
    onSurfaceVariant = Color(0xFFC9BBA8),
    outline = Color(0xFF2A2A2A),
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontFamily = ScriptureFont, fontWeight = FontWeight.Normal, fontSize = 28.sp),
    titleLarge = TextStyle(fontFamily = ScriptureFont, fontWeight = FontWeight.Normal, fontSize = 22.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = ScriptureFont, fontSize = 18.sp, lineHeight = 28.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
)

@Composable
fun MillerTheme(themeName: String, content: @Composable () -> Unit) {
    val darkSystem = androidx.compose.foundation.isSystemInDarkTheme()
    val colors = when (themeName) {
        "light" -> LightColors
        "sepia" -> SepiaColors
        "dark" -> DarkColors
        "black" -> BlackColors
        else -> if (darkSystem) DarkColors else LightColors
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        content = content,
    )
}

fun themeUsesLightBars(themeName: String, systemDark: Boolean): Boolean = when (themeName) {
    "light", "sepia" -> true
    "dark", "black" -> false
    else -> !systemDark
}
