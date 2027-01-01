package com.deepanjanxyz.notepad.desktop.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.deepanjanxyz.notepad.domain.model.ThemeMode

// Light Theme Palette (1:1 match with Android app/ui/theme/Color.kt)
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

// Dark Theme Palette - Deep Modern Midnight (1:1 match with Android app/ui/theme/Color.kt)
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

val ArchiveGreen = Color(0xFF2E7D32)
val ArchiveGreenAccent = Color(0xFF81C784)
val DangerRed = Color(0xFFEF5350)

// Exact 12 note card swatches from Android app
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

fun noteCardBackground(colorIndex: Int, fallback: Color): Color =
    if (colorIndex in 1 until NoteColorOptions.size) NoteColorOptions[colorIndex] else fallback

fun noteCardForeground(colorIndex: Int, fallback: Color): Color =
    if (colorIndex in 1 until NoteColorOptions.size) Color(0xFFF5F6FA) else fallback

fun noteCardMutedForeground(colorIndex: Int, fallback: Color): Color =
    if (colorIndex in 1 until NoteColorOptions.size) Color(0xFFD5D9E4) else fallback

private val LightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = OnSecondaryLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight
)

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark
)

val EliteMemoTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
)

@Composable
fun EliteMemoDesktopTheme(
    themeMode: String = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = EliteMemoTypography,
        content = content
    )
}
