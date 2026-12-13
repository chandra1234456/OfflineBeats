package com.chandra.offlinebeats.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat

/** How the app chooses light or dark. Stored as [ordinal] in preferences. */
enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

/**
 * Accent colour families. [bright] is the accent on dark backgrounds, [base] fills buttons,
 * [deep] is the darkest shade, [ink] is the accent on light backgrounds, [mist] a pale wash.
 */
enum class AccentPalette(
    val label: String,
    val bright: Color,
    val base: Color,
    val deep: Color,
    val ink: Color,
    val mist: Color,
) {
    Teal("Teal", Color(0xFF4FD1D9), Color(0xFF06A0B5), Color(0xFF00505B), Color(0xFF00727F), Color(0xFFD5F3F5)),
    Violet("Violet", Color(0xFFB69CFF), Color(0xFF7C5CE6), Color(0xFF3A2780), Color(0xFF5B3FC4), Color(0xFFECE5FF)),
    Coral("Coral", Color(0xFFFF8A80), Color(0xFFE85D52), Color(0xFF7A1F1A), Color(0xFFB83227), Color(0xFFFFE3E0)),
    Amber("Amber", Color(0xFFFFC864), Color(0xFFE59A1F), Color(0xFF6B4500), Color(0xFF8F5B00), Color(0xFFFFF0D6)),
    Emerald("Emerald", Color(0xFF6EE7A8), Color(0xFF1FA968), Color(0xFF0D5A38), Color(0xFF137A4A), Color(0xFFDDF7EA)),
    Ocean("Ocean", Color(0xFF7CB8FF), Color(0xFF3B7BEA), Color(0xFF1E3A8A), Color(0xFF1D5FD1), Color(0xFFE0ECFF)),
    Rose("Rose", Color(0xFFFF8FC1), Color(0xFFE0508A), Color(0xFF7A1F47), Color(0xFFB0306A), Color(0xFFFFE1EE)),
}

/** Font styles built from the phone's own fonts (nothing downloaded). */
enum class AppFont(val label: String, val family: FontFamily) {
    Modern("Modern", FontFamily.SansSerif),
    Classic("Classic", FontFamily.Serif),
    Condensed("Condensed", deviceFamily("sans-serif-condensed")),
    Mono("Mono", FontFamily.Monospace),
}

enum class TextSize(val label: String, val scale: Float) {
    Small("Small", 0.9f),
    Default("Default", 1f),
    Large("Large", 1.12f),
    Huge("Extra large", 1.25f),
}

private fun deviceFamily(name: String) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)
        .map { Font(DeviceFontFamilyName(name), it) }
)

/** Everything the user can change about how the app looks. */
@Immutable
data class Appearance(
    val mode: ThemeMode = ThemeMode.Dark,
    val accent: AccentPalette = AccentPalette.Teal,
    val font: AppFont = AppFont.Modern,
    val textSize: TextSize = TextSize.Default,
)

private fun darkColors(a: AccentPalette) = darkColorScheme(
    primary = a.bright,
    onPrimary = a.deep,
    primaryContainer = a.base,
    onPrimaryContainer = Color.White,
    secondary = a.base,
    onSecondary = Color.White,
    secondaryContainer = a.deep,
    onSecondaryContainer = a.bright,
    tertiary = Color(0xFFB69CFF),
    background = Ink,
    onBackground = TextPrimary,
    surface = Ink,
    onSurface = TextPrimary,
    surfaceVariant = InkHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Color(0xFF0B0B0B),
    surfaceContainerLow = Color(0xFF181818),
    surfaceContainer = InkRaised,
    surfaceContainerHigh = InkHigh,
    surfaceContainerHighest = Color(0xFF333333),
    outline = InkOutline,
    outlineVariant = Color(0xFF2E2E2E),
    error = Color(0xFFFF8A80),
)

private fun lightColors(a: AccentPalette) = lightColorScheme(
    primary = a.ink,
    onPrimary = Color.White,
    primaryContainer = a.base,
    onPrimaryContainer = Color.White,
    secondary = a.base,
    onSecondary = Color.White,
    secondaryContainer = a.mist,
    onSecondaryContainer = a.deep,
    tertiary = Color(0xFF6B4FD8),
    background = Porcelain,
    onBackground = Graphite,
    surface = Porcelain,
    onSurface = Graphite,
    surfaceVariant = Mist,
    onSurfaceVariant = Slate,
    surfaceContainerLowest = PaperWhite,
    surfaceContainerLow = Color(0xFFF9FBFB),
    surfaceContainer = PaperWhite,
    surfaceContainerHigh = PaperWhite,
    surfaceContainerHighest = Mist,
    outline = Hairline,
    outlineVariant = Color(0xFFE1E8EA),
    error = Color(0xFFC62828),
)

/** Brand colours Material's scheme has no slot for (gradients, scrims, fields). */
@Immutable
data class BrandColors(
    val isDark: Boolean,
    /** Text/icons placed on the accent or on photo-like gradients. */
    val onAccent: Color,
    val accentGradient: List<Color>,
    /** Backdrop of full-screen moments (sleep timer, new playlist). */
    val stageGradient: List<Color>,
    /** Tile behind the logo mark. */
    val logoTile: Color,
    val searchField: Color,
    val searchFieldContent: Color,
    val folderIcon: Color,
    /** Neutral button next to an accent one (e.g. Cancel). */
    val quietButton: Color,
    val onQuietButton: Color,
    /** Slider thumb and knob face in the equalizer. */
    val thumb: Color,
    val knobFace: List<Color>,
)

private fun brand(dark: Boolean, a: AccentPalette) = if (dark) BrandColors(
    isDark = true,
    onAccent = Color.White,
    accentGradient = listOf(a.bright, a.base),
    stageGradient = listOf(Color(0xFF2A2A2A), Color.Black),
    logoTile = Color.Black,
    searchField = Color(0xFFE6E6E6),
    searchFieldContent = Color(0xFF5A5A5A),
    folderIcon = Color(0xFFBDBDBD),
    quietButton = Color(0xFF3A3A3A),
    onQuietButton = Color.White,
    thumb = Color.White,
    knobFace = listOf(lerp(a.deep, Color.Black, 0.3f), Color(0xFF111111)),
) else BrandColors(
    isDark = false,
    onAccent = Color.White,
    accentGradient = listOf(a.bright, a.base),
    stageGradient = listOf(a.mist, Porcelain),
    logoTile = Graphite,
    searchField = PaperWhite,
    searchFieldContent = Slate,
    folderIcon = Color(0xFF8FA3A9),
    quietButton = MistHigh,
    onQuietButton = Graphite,
    thumb = a.base,
    knobFace = listOf(a.mist, PaperWhite),
)

private val LocalBrandColors = staticCompositionLocalOf { brand(true, AccentPalette.Teal) }

/** Access with `Brand.colors` from any composable. */
object Brand {
    val colors: BrandColors
        @Composable @ReadOnlyComposable get() = LocalBrandColors.current
}

@Composable
fun OfflineBeatsTheme(appearance: Appearance = Appearance(), roomyText: Boolean = false, content: @Composable () -> Unit) {
    val dark = when (appearance.mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    // Status / navigation bar icons follow the app theme, not the phone's.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    val scheme = remember(dark, appearance.accent) { if (dark) darkColors(appearance.accent) else lightColors(appearance.accent) }
    val brandColors = remember(dark, appearance.accent) { brand(dark, appearance.accent) }
    val typography = remember(appearance.font, roomyText) { appTypography(appearance.font.family, roomyText) }
    val density = LocalDensity.current

    CompositionLocalProvider(
        LocalBrandColors provides brandColors,
        // The app's text size setting stacks on top of the phone's own font size.
        LocalDensity provides Density(density.density, density.fontScale * appearance.textSize.scale),
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography) {
            CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
        }
    }
}
