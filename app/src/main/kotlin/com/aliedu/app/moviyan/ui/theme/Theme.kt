package com.aliedu.app.moviyan.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val LocalMoviyanPalette = staticCompositionLocalOf<MoviyanPalette> {
    error("MoviyanTheme not applied")
}

val MoviyanShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

/** Floating action button shape: a squircle with one tucked corner. */
val FabShape = RoundedCornerShape(
    topStart = 28.dp,
    topEnd = 28.dp,
    bottomEnd = 28.dp,
    bottomStart = 9.dp,
)

/** A 1dp rule that reads correctly on every palette. */
val ColorScheme.hairline: Color
    get() = onSurface.copy(alpha = 0.10f)

/** Slightly stronger border used on interactive surfaces. */
val ColorScheme.border: Color
    get() = onSurface.copy(alpha = 0.16f)

/** The colour used on top of the accent for text and icons. */
val MoviyanPalette.onAccent: Color
    get() = if (isDark) Color(0xFF0A0C02) else Color.White

@Composable
fun MoviyanTheme(
    theme: String = "system",
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val palette = paletteFor(theme, systemDark)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            // The composition's view context can be a ContextWrapper (theme
            // wrapper, preview host), so an unchecked cast to Activity would
            // crash. Walk the wrappers and simply skip theming if there is no
            // window to tint.
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.setDecorFitsSystemWindows(window, false)
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.Transparent.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.Transparent.toArgb()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !palette.isDark
                isAppearanceLightNavigationBars = !palette.isDark
            }
        }
    }

    CompositionLocalProvider(
        LocalMoviyanPalette provides palette,
        // MaterialTheme alone does not publish a content colour, so bare Text()
        // would fall back to the framework default of black and vanish on dark
        // palettes. Publishing onBackground here keeps every unstyled label legible.
        LocalContentColor provides palette.scheme.onBackground,
    ) {
        MaterialTheme(
            colorScheme = palette.scheme,
            typography = Typography,
            shapes = MoviyanShapes,
            content = content,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
