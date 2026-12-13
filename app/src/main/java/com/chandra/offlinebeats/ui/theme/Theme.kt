package com.chandra.offlinebeats.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** How the app chooses its colours. Stored as [ordinal] in preferences. */
enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

private val DarkColors = darkColorScheme(
    primary = TealBright,
    onPrimary = Color(0xFF002A30),
    primaryContainer = Teal,
    onPrimaryContainer = Color.White,
    secondary = Teal,
    onSecondary = Color.White,
    secondaryContainer = TealDeep,
    onSecondaryContainer = TealBright,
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

private val LightColors = lightColorScheme(
    primary = TealInk,
    onPrimary = Color.White,
    primaryContainer = Teal,
    onPrimaryContainer = Color.White,
    secondary = Teal,
    onSecondary = Color.White,
    secondaryContainer = TealMist,
    onSecondaryContainer = TealDeep,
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
    /** Text/icons placed on teal or on photo-like gradients. */
    val onAccent: Color,
    val accentGradient: List<Color>,
    /** Backdrop of full-screen moments (sleep timer, new playlist). */
    val stageGradient: List<Color>,
    /** Tile behind the logo mark. */
    val logoTile: Color,
    val searchField: Color,
    val searchFieldContent: Color,
    val folderIcon: Color,
    /** Neutral button next to a teal one (e.g. Cancel). */
    val quietButton: Color,
    val onQuietButton: Color,
    /** Slider thumb and knob face in the equalizer. */
    val thumb: Color,
    val knobFace: List<Color>,
)

private val DarkBrand = BrandColors(
    isDark = true,
    onAccent = Color.White,
    accentGradient = listOf(TealBright, Teal),
    stageGradient = listOf(Color(0xFF2A2A2A), Color.Black),
    logoTile = Color.Black,
    searchField = Color(0xFFE6E6E6),
    searchFieldContent = Color(0xFF5A5A5A),
    folderIcon = Color(0xFFBDBDBD),
    quietButton = Color(0xFF3A3A3A),
    onQuietButton = Color.White,
    thumb = Color.White,
    knobFace = listOf(Color(0xFF0D3A40), Color(0xFF111111)),
)

private val LightBrand = BrandColors(
    isDark = false,
    onAccent = Color.White,
    accentGradient = listOf(TealBright, Teal),
    stageGradient = listOf(Color(0xFFE3F6F7), Porcelain),
    logoTile = Graphite,
    searchField = PaperWhite,
    searchFieldContent = Slate,
    folderIcon = Color(0xFF8FA3A9),
    quietButton = MistHigh,
    onQuietButton = Graphite,
    thumb = Teal,
    knobFace = listOf(TealMist, PaperWhite),
)

private val LocalBrandColors = staticCompositionLocalOf { DarkBrand }

/** Access with `Brand.colors` from any composable. */
object Brand {
    val colors: BrandColors
        @Composable @ReadOnlyComposable get() = LocalBrandColors.current
}

@Composable
fun OfflineBeatsTheme(mode: ThemeMode = ThemeMode.Dark, content: @Composable () -> Unit) {
    val dark = when (mode) {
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

    androidx.compose.runtime.CompositionLocalProvider(LocalBrandColors provides if (dark) DarkBrand else LightBrand) {
        val scheme = if (dark) DarkColors else LightColors
        MaterialTheme(colorScheme = scheme, typography = Typography) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides scheme.onBackground,
                content = content,
            )
        }
    }
}
