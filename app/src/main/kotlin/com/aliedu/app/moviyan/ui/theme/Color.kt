package com.aliedu.app.moviyan.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

data class MoviyanPalette(
    val scheme: ColorScheme,
    val isDark: Boolean,
    val accent: Color,
    val secondaryAccent: Color,
    val heroGradient: List<Color>,
)

private fun dark(
    bg: Long,
    surface: Long,
    surfaceHigh: Long,
    primary: Long,
    onPrimary: Long,
    secondary: Long,
    tertiary: Long,
    onBg: Long = 0xFFF3F5F8,
    muted: Long = 0xFF98A0AF,
    outline: Long = 0xFF262B34,
) = darkColorScheme(
    primary = Color(primary),
    onPrimary = Color(onPrimary),
    primaryContainer = Color(primary).copy(alpha = 0.16f).compositeOver(Color(surfaceHigh)),
    onPrimaryContainer = Color(primary),
    secondary = Color(secondary),
    onSecondary = Color(onPrimary),
    secondaryContainer = Color(secondary).copy(alpha = 0.14f).compositeOver(Color(surfaceHigh)),
    onSecondaryContainer = Color(onBg),
    tertiary = Color(tertiary),
    onTertiary = Color(onPrimary),
    background = Color(bg),
    onBackground = Color(onBg),
    surface = Color(surface),
    onSurface = Color(onBg),
    surfaceVariant = Color(surfaceHigh),
    onSurfaceVariant = Color(muted),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(bg),
    surfaceContainerLow = Color(surface),
    surfaceContainer = Color(surfaceHigh),
    surfaceContainerHigh = Color(surfaceHigh),
    surfaceContainerHighest = Color(surfaceHigh),
    outline = Color(outline),
    outlineVariant = Color(outline).copy(alpha = 0.55f),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF1A0505),
    errorContainer = Color(0xFF3A1414),
    onErrorContainer = Color(0xFFFFC9C9),
    inverseSurface = Color(onBg),
    inverseOnSurface = Color(bg),
    scrim = Color(0xFF000000),
)

private fun light(
    bg: Long,
    surface: Long,
    surfaceHigh: Long,
    primary: Long,
    onPrimary: Long,
    secondary: Long,
    tertiary: Long,
    onBg: Long,
    muted: Long,
    outline: Long,
) = lightColorScheme(
    primary = Color(primary),
    onPrimary = Color(onPrimary),
    primaryContainer = Color(primary).copy(alpha = 0.10f).compositeOver(Color(surfaceHigh)),
    onPrimaryContainer = Color(primary),
    secondary = Color(secondary),
    onSecondary = Color(onPrimary),
    secondaryContainer = Color(secondary).copy(alpha = 0.10f).compositeOver(Color(surfaceHigh)),
    onSecondaryContainer = Color(onBg),
    tertiary = Color(tertiary),
    onTertiary = Color(onPrimary),
    background = Color(bg),
    onBackground = Color(onBg),
    surface = Color(surface),
    onSurface = Color(onBg),
    surfaceVariant = Color(surfaceHigh),
    onSurfaceVariant = Color(muted),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(bg),
    surfaceContainerLow = Color(surface),
    surfaceContainer = Color(surfaceHigh),
    surfaceContainerHigh = Color(surfaceHigh),
    surfaceContainerHighest = Color(surfaceHigh),
    outline = Color(outline),
    outlineVariant = Color(outline).copy(alpha = 0.5f),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    inverseSurface = Color(onBg),
    inverseOnSurface = Color(bg),
    scrim = Color(0xFF000000),
)

/* ------------------------------- dark ------------------------------- */

private val Midnight = MoviyanPalette(
    scheme = dark(0xFF060709, 0xFF0D0F14, 0xFF171A21, 0xFFCDFF4A, 0xFF0A1000, 0xFF8FB8FF, 0xFF74F0D0),
    isDark = true,
    accent = Color(0xFFCDFF4A),
    secondaryAccent = Color(0xFF8FB8FF),
    heroGradient = listOf(Color(0xFFCDFF4A), Color(0xFF3D8BFF)),
)

private val Indigo = MoviyanPalette(
    scheme = dark(0xFF07070F, 0xFF0E0F1C, 0xFF191B33, 0xFFA9B6FF, 0xFF080A22, 0xFFCFBBFF, 0xFF6EE7F9),
    isDark = true,
    accent = Color(0xFFA9B6FF),
    secondaryAccent = Color(0xFFCFBBFF),
    heroGradient = listOf(Color(0xFFA9B6FF), Color(0xFFCFBBFF), Color(0xFF6EE7F9)),
)

private val Ocean = MoviyanPalette(
    scheme = dark(0xFF03090D, 0xFF07151C, 0xFF0D2430, 0xFF43E8D4, 0xFF00201C, 0xFF6FBEFF, 0xFFA5F2CD),
    isDark = true,
    accent = Color(0xFF43E8D4),
    secondaryAccent = Color(0xFF6FBEFF),
    heroGradient = listOf(Color(0xFF43E8D4), Color(0xFF6FBEFF)),
)

private val Forest = MoviyanPalette(
    scheme = dark(0xFF050C07, 0xFF0A1710, 0xFF10261A, 0xFF6EE7A0, 0xFF04200F, 0xFFBEE88A, 0xFF7FD8FF),
    isDark = true,
    accent = Color(0xFF6EE7A0),
    secondaryAccent = Color(0xFFBEE88A),
    heroGradient = listOf(Color(0xFF6EE7A0), Color(0xFF2E9E6B)),
)

private val Plum = MoviyanPalette(
    scheme = dark(0xFF0B0710, 0xFF140D1C, 0xFF1F1430, 0xFFCBA6FF, 0xFF150726, 0xFFFFA6D9, 0xFF8FE3FF),
    isDark = true,
    accent = Color(0xFFCBA6FF),
    secondaryAccent = Color(0xFFFFA6D9),
    heroGradient = listOf(Color(0xFFCBA6FF), Color(0xFFFFA6D9)),
)

private val Crimson = MoviyanPalette(
    scheme = dark(0xFF0D0507, 0xFF180A0D, 0xFF241016, 0xFFFF7A8A, 0xFF200407, 0xFFFFB07A, 0xFF9FD0FF),
    isDark = true,
    accent = Color(0xFFFF7A8A),
    secondaryAccent = Color(0xFFFFB07A),
    heroGradient = listOf(Color(0xFFFF7A8A), Color(0xFFE23E57)),
)

private val Desert = MoviyanPalette(
    scheme = dark(0xFF100B06, 0xFF1A120B, 0xFF26190F, 0xFFF5A85C, 0xFF180B00, 0xFFEBC57E, 0xFFE2725B),
    isDark = true,
    accent = Color(0xFFF5A85C),
    secondaryAccent = Color(0xFFEBC57E),
    heroGradient = listOf(Color(0xFFF5A85C), Color(0xFFE2725B)),
)

private val Rose = MoviyanPalette(
    scheme = dark(0xFF100609, 0xFF1A0A12, 0xFF26101C, 0xFFFF87BE, 0xFF21000E, 0xFFFFBE74, 0xFFBEA4FF),
    isDark = true,
    accent = Color(0xFFFF87BE),
    secondaryAccent = Color(0xFFFFBE74),
    heroGradient = listOf(Color(0xFFFF87BE), Color(0xFFBEA4FF)),
)

private val Slate = MoviyanPalette(
    scheme = dark(0xFF07090C, 0xFF0E1217, 0xFF161C24, 0xFF7FC6FF, 0xFF001827, 0xFF9AA6B8, 0xFFD6E2F2),
    isDark = true,
    accent = Color(0xFF7FC6FF),
    secondaryAccent = Color(0xFFD6E2F2),
    heroGradient = listOf(Color(0xFF7FC6FF), Color(0xFF4A6C8F)),
)

private val Graphite = MoviyanPalette(
    scheme = dark(0xFF080808, 0xFF111111, 0xFF1B1B1B, 0xFFF2F2F2, 0xFF080808, 0xFFC2C2C2, 0xFF8E8E8E, 0xFFF2F2F2, 0xFF9E9E9E, 0xFF2C2C2C),
    isDark = true,
    accent = Color(0xFFF2F2F2),
    secondaryAccent = Color(0xFFC2C2C2),
    heroGradient = listOf(Color(0xFFF2F2F2), Color(0xFF7A7A7A)),
)

/* ------------------------------- light ------------------------------ */

private val Paper = MoviyanPalette(
    scheme = light(0xFFF5F3EE, 0xFFFFFFFF, 0xFFEDE9DF, 0xFF136B52, 0xFFFFFFFF, 0xFF2F5BD0, 0xFFB45309, 0xFF12141A, 0xFF5E626C, 0xFFD8D2C4),
    isDark = false,
    accent = Color(0xFF136B52),
    secondaryAccent = Color(0xFF2F5BD0),
    heroGradient = listOf(Color(0xFF136B52), Color(0xFF2F5BD0)),
)

private val Sand = MoviyanPalette(
    scheme = light(0xFFF4EEE2, 0xFFFDFAF3, 0xFFEDE3D1, 0xFF95561F, 0xFFFFFFFF, 0xFF5F6E33, 0xFFAC4E28, 0xFF241C14, 0xFF665C4F, 0xFFD9CDB8),
    isDark = false,
    accent = Color(0xFF95561F),
    secondaryAccent = Color(0xFF5F6E33),
    heroGradient = listOf(Color(0xFF95561F), Color(0xFFAC4E28)),
)

private val Sky = MoviyanPalette(
    scheme = light(0xFFEEF3FA, 0xFFFFFFFF, 0xFFE1E9F5, 0xFF1F5FD0, 0xFFFFFFFF, 0xFF0E8A8A, 0xFF7A4DD6, 0xFF0F1620, 0xFF5A6474, 0xFFCCD8E8),
    isDark = false,
    accent = Color(0xFF1F5FD0),
    secondaryAccent = Color(0xFF0E8A8A),
    heroGradient = listOf(Color(0xFF1F5FD0), Color(0xFF5AA6FF)),
)

private val Mint = MoviyanPalette(
    scheme = light(0xFFEDF6F2, 0xFFFFFFFF, 0xFFDCEBE4, 0xFF16735A, 0xFFFFFFFF, 0xFF2F6BB0, 0xFF9A6A17, 0xFF10201A, 0xFF5A6A63, 0xFFC9DED4),
    isDark = false,
    accent = Color(0xFF16735A),
    secondaryAccent = Color(0xFF2F6BB0),
    heroGradient = listOf(Color(0xFF16735A), Color(0xFF2F6BB0)),
)

private val Blush = MoviyanPalette(
    scheme = light(0xFFFAF0F2, 0xFFFFFFFF, 0xFFF4E3E7, 0xFFB03055, 0xFFFFFFFF, 0xFF8A4DB5, 0xFFB4772F, 0xFF1F1418, 0xFF6C5A61, 0xFFE8D3D9),
    isDark = false,
    accent = Color(0xFFB03055),
    secondaryAccent = Color(0xFF8A4DB5),
    heroGradient = listOf(Color(0xFFB03055), Color(0xFF8A4DB5)),
)

val themeOptions = listOf(
    "system" to "System",
    "dark" to "Midnight",
    "light" to "Paper",
    "indigo" to "Indigo",
    "ocean" to "Ocean",
    "forest" to "Forest",
    "plum" to "Plum",
    "crimson" to "Crimson",
    "desert" to "Desert",
    "rose" to "Rose",
    "slate" to "Slate",
    "graphite" to "Graphite",
    "sand" to "Sand",
    "sky" to "Sky",
    "mint" to "Mint",
    "blush" to "Blush",
)

fun paletteFor(theme: String, systemDark: Boolean): MoviyanPalette = when (theme) {
    "system" -> if (systemDark) Midnight else Paper
    "light" -> Paper
    "dark" -> Midnight
    "indigo" -> Indigo
    "ocean" -> Ocean
    "forest" -> Forest
    "plum" -> Plum
    "crimson" -> Crimson
    "desert" -> Desert
    "rose" -> Rose
    "slate" -> Slate
    "graphite" -> Graphite
    "sand" -> Sand
    "sky" -> Sky
    "mint" -> Mint
    "blush" -> Blush
    else -> Midnight
}
