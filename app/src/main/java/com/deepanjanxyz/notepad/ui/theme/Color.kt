package com.deepanjanxyz.notepad.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

// Light Theme Palette
val PrimaryLight = Color(0xFF1E5BB5)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFD8E2FF)
val OnPrimaryContainerLight = Color(0xFF001A41)

val SecondaryLight = Color(0xFF565E71)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFDAE2F9)
val OnSecondaryContainerLight = Color(0xFF131C2C)

val TertiaryLight = Color(0xFF705574)
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFFBD7FC)
val OnTertiaryContainerLight = Color(0xFF29132E)

val BackgroundLight = Color(0xFFF8F9FF)
val OnBackgroundLight = Color(0xFF191C20)
val SurfaceLight = Color(0xFFFAF9FD)
val OnSurfaceLight = Color(0xFF191C20)
val SurfaceVariantLight = Color(0xFFE1E2EC)
val OnSurfaceVariantLight = Color(0xFF44474F)
val OutlineLight = Color(0xFF74777F)

// Dark Theme Palette - Deep Modern Midnight
val PrimaryDark = Color(0xFF9ECAFF)
val OnPrimaryDark = Color(0xFF003258)
val PrimaryContainerDark = Color(0xFF1A3B66)
val OnPrimaryContainerDark = Color(0xFFD1E4FF)

val SecondaryDark = Color(0xFFBBC7DB)
val OnSecondaryDark = Color(0xFF253140)
val SecondaryContainerDark = Color(0xFF2E3D50)
val OnSecondaryContainerDark = Color(0xFFD7E3F7)

val TertiaryDark = Color(0xFFD6BEE4)
val OnTertiaryDark = Color(0xFF3B2948)
val TertiaryContainerDark = Color(0xFF4A3456)
val OnTertiaryContainerDark = Color(0xFFF2DAFF)

val BackgroundDark = Color(0xFF0E1116)
val OnBackgroundDark = Color(0xFFE2E2E9)
val SurfaceDark = Color(0xFF151821)
val OnSurfaceDark = Color(0xFFE4E5EC)
val SurfaceVariantDark = Color(0xFF202533)
val OnSurfaceVariantDark = Color(0xFFC4C7D4)
val OutlineDark = Color(0xFF8D92A0)

// Swipe-to-archive feedback palette
val ArchiveGreenMuted = Color(0xFF1F4D2E)
val ArchiveGreen = Color(0xFF2E7D32)
val ArchiveGreenAccent = Color(0xFF81C784)
val OnArchiveGreen = Color(0xFFFFFFFF)

// Rich, High-Contrast Google Keep-style Dark Palette
val NoteColorOptions = listOf(
    Color(0x00000000), // 0: Default / None
    Color(0xFF85222E), // 1: Crimson Red
    Color(0xFF803926), // 2: Rust Terracotta
    Color(0xFF8A5E19), // 3: Ochre Mustard
    Color(0xFF2C5535), // 4: Sage Olive Green
    Color(0xFF146252), // 5: Emerald Teal
    Color(0xFF4C3529), // 6: Umber Brown
    Color(0xFF1F4C68), // 7: Steel Blue
    Color(0xFF4B2354), // 8: Plum Purple
    Color(0xFF232B5C), // 9: Deep Indigo
    Color(0xFF4A1E36), // 10: Berry Wine
    Color(0xFF2C3440)  // 11: Slate Dark
)

val NoteColorNames = listOf(
    "Default",
    "Red",
    "Terracotta",
    "Mustard",
    "Olive",
    "Teal",
    "Brown",
    "Blue",
    "Purple",
    "Indigo",
    "Berry",
    "Slate"
)

private val PlaceholderCrimson = Color(0xFFFFFFFF).copy(alpha = 0.84f)
private val PlaceholderRust = Color(0xFFFFFFFF).copy(alpha = 0.86f)
private val PlaceholderOchre = Color(0xFFFFFFFF).copy(alpha = 0.92f)
private val PlaceholderSage = Color(0xFFFFFFFF).copy(alpha = 0.84f)
private val PlaceholderTeal = Color(0xFFFFFFFF).copy(alpha = 0.86f)
private val PlaceholderUmber = Color(0xFFFFFFFF).copy(alpha = 0.78f)
private val PlaceholderSteel = Color(0xFFFFFFFF).copy(alpha = 0.84f)
private val PlaceholderPlum = Color(0xFFFFFFFF).copy(alpha = 0.78f)
private val PlaceholderIndigo = Color(0xFFFFFFFF).copy(alpha = 0.76f)
private val PlaceholderBerry = Color(0xFFFFFFFF).copy(alpha = 0.76f)
private val PlaceholderSlate = Color(0xFFFFFFFF).copy(alpha = 0.78f)

/** Per-swatch placeholder foreground colours aligned with [NoteColorOptions]. */
val NotePlaceholderColors = listOf(
    Color.Unspecified,
    PlaceholderCrimson,
    PlaceholderRust,
    PlaceholderOchre,
    PlaceholderSage,
    PlaceholderTeal,
    PlaceholderUmber,
    PlaceholderSteel,
    PlaceholderPlum,
    PlaceholderIndigo,
    PlaceholderBerry,
    PlaceholderSlate
)

/** Returns a WCAG-readable placeholder colour for [colorIndex], or [fallback] for the default background. */
fun notePlaceholderColor(colorIndex: Int, fallback: Color): Color =
    if (colorIndex in 1 until NotePlaceholderColors.size) {
        NotePlaceholderColors[colorIndex]
    } else {
        fallback
    }

private const val CONTRAST_LUMINANCE_OFFSET = 0.05

/** Computes the WCAG contrast ratio of [foreground] composited over opaque [background]. */
fun contrastRatioOver(foreground: Color, background: Color): Double {
    val composited = foreground.compositeOver(background)
    val fgLum = composited.luminance().toDouble()
    val bgLum = background.luminance().toDouble()
    val lighter = maxOf(fgLum, bgLum)
    val darker = minOf(fgLum, bgLum)
    return (lighter + CONTRAST_LUMINANCE_OFFSET) / (darker + CONTRAST_LUMINANCE_OFFSET)
}
