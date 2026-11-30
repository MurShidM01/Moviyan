package com.aliedu.app.moviyan.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aliedu.app.moviyan.R

/**
 * Space Grotesk — the whole app speaks in one voice. Static instances are
 * shipped so every API level (24+) gets the real weight, not a synthesised one.
 */
val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk_light, FontWeight.Light),
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

private fun style(
    size: Float,
    line: Float,
    weight: FontWeight,
    spacing: Float = 0f,
) = TextStyle(
    fontFamily = SpaceGrotesk,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp,
)

/**
 * Editorial cinema type scale on Space Grotesk.
 * Big, tight display sizes; tiny wide-tracked uppercase labels.
 */
val Typography = Typography(
    displayLarge = style(46f, 48f, FontWeight.Bold, -1.8f),
    displayMedium = style(37f, 41f, FontWeight.Bold, -1.3f),
    displaySmall = style(29f, 34f, FontWeight.Bold, -0.9f),
    headlineLarge = style(25f, 30f, FontWeight.SemiBold, -0.6f),
    headlineMedium = style(21f, 26f, FontWeight.SemiBold, -0.4f),
    headlineSmall = style(18f, 23f, FontWeight.SemiBold, -0.2f),
    titleLarge = style(16.5f, 22f, FontWeight.SemiBold, -0.1f),
    titleMedium = style(14.5f, 20f, FontWeight.Medium, 0f),
    titleSmall = style(13f, 18f, FontWeight.Medium, 0.1f),
    bodyLarge = style(14.5f, 22f, FontWeight.Normal, 0.1f),
    bodyMedium = style(13f, 20f, FontWeight.Normal, 0.15f),
    bodySmall = style(11.5f, 17f, FontWeight.Normal, 0.2f),
    labelLarge = style(12.5f, 17f, FontWeight.Medium, 0.2f),
    labelMedium = style(10.5f, 14f, FontWeight.Medium, 0.5f),
    labelSmall = style(9f, 12f, FontWeight.SemiBold, 1.5f),
)
