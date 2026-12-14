package com.chandra.offlinebeats.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.annotation.FontRes
import androidx.compose.ui.text.font.FontVariation
import android.app.Activity
import androidx.annotation.StringRes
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
import com.chandra.offlinebeats.R

/** How the app chooses light or dark. Stored as [ordinal] in preferences. */
enum class ThemeMode(val label: String, @StringRes val labelRes: Int) {
    System("System", R.string.core_theme_system),
    Light("Light", R.string.core_theme_light),
    Dark("Dark", R.string.core_theme_dark),
}

/**
 * Accent colour families. [bright] is the accent on dark backgrounds, [base] fills buttons,
 * [deep] is the darkest shade, [ink] is the accent on light backgrounds, [mist] a pale wash.
 */
enum class AccentPalette(
    val label: String,
    @StringRes val labelRes: Int,
    val bright: Color,
    val base: Color,
    val deep: Color,
    val ink: Color,
    val mist: Color,
) {
    Teal("Teal", R.string.core_accent_teal, Color(0xFF4FD1D9), Color(0xFF06A0B5), Color(0xFF00505B), Color(0xFF00727F), Color(0xFFD5F3F5)),
    Violet("Violet", R.string.core_accent_violet, Color(0xFFB69CFF), Color(0xFF7C5CE6), Color(0xFF3A2780), Color(0xFF5B3FC4), Color(0xFFECE5FF)),
    Coral("Coral", R.string.core_accent_coral, Color(0xFFFF8A80), Color(0xFFE85D52), Color(0xFF7A1F1A), Color(0xFFB83227), Color(0xFFFFE3E0)),
    Amber("Amber", R.string.core_accent_amber, Color(0xFFFFC864), Color(0xFFE59A1F), Color(0xFF6B4500), Color(0xFF8F5B00), Color(0xFFFFF0D6)),
    Emerald("Emerald", R.string.core_accent_emerald, Color(0xFF6EE7A8), Color(0xFF1FA968), Color(0xFF0D5A38), Color(0xFF137A4A), Color(0xFFDDF7EA)),
    Ocean("Ocean", R.string.core_accent_ocean, Color(0xFF7CB8FF), Color(0xFF3B7BEA), Color(0xFF1E3A8A), Color(0xFF1D5FD1), Color(0xFFE0ECFF)),
    Rose("Rose", R.string.core_accent_rose, Color(0xFFFF8FC1), Color(0xFFE0508A), Color(0xFF7A1F47), Color(0xFFB0306A), Color(0xFFFFE1EE)),
    Indigo("Indigo", R.string.core_accent_indigo, Color(0xFF9FA8FF), Color(0xFF5C6BC0), Color(0xFF283593), Color(0xFF3F51B5), Color(0xFFE6E9FF)),
    Lavender("Lavender", R.string.core_accent_lavender, Color(0xFFD7B8FF), Color(0xFFA77BE0), Color(0xFF4E2F7A), Color(0xFF7A4FB3), Color(0xFFF3EAFF)),
    Crimson("Crimson", R.string.core_accent_crimson, Color(0xFFFF6B7D), Color(0xFFD62845), Color(0xFF6E0F1F), Color(0xFFA81C34), Color(0xFFFFE0E5)),
    Tangerine("Tangerine", R.string.core_accent_tangerine, Color(0xFFFFA866), Color(0xFFF07A1A), Color(0xFF7A3500), Color(0xFFB35200), Color(0xFFFFEBD9)),
    Lime("Lime", R.string.core_accent_lime, Color(0xFFC6EF6B), Color(0xFF8BBF1F), Color(0xFF3F5A00), Color(0xFF5A7F00), Color(0xFFF0F9D9)),
    Mint("Mint", R.string.core_accent_mint, Color(0xFF8AF5D6), Color(0xFF2EC4A0), Color(0xFF0B5C4A), Color(0xFF128068), Color(0xFFDDFAF1)),
    Sky("Sky", R.string.core_accent_sky, Color(0xFF8FDDFF), Color(0xFF29A9E0), Color(0xFF0B4F70), Color(0xFF0F76A6), Color(0xFFDFF4FF)),
    Gold("Gold", R.string.core_accent_gold, Color(0xFFFFE27A), Color(0xFFD4AF37), Color(0xFF5E4A00), Color(0xFF8A6D00), Color(0xFFFFF6D6)),
    Magenta("Magenta", R.string.core_accent_magenta, Color(0xFFF08CFF), Color(0xFFC03FD6), Color(0xFF5A1466), Color(0xFF8E2AA0), Color(0xFFFBE3FF)),
    Silver("Silver", R.string.core_accent_slate, Color(0xFFC9D3DE), Color(0xFF7A8B9C), Color(0xFF334150), Color(0xFF4F6072), Color(0xFFEEF2F6)),
}

/**
 * Font styles: the phone's own fonts plus open-licence fonts bundled in res/font (OFL, licences in
 * assets/licenses). Stored by position, so new fonts are only ever added at the end.
 */
enum class AppFont(val label: String, @StringRes val labelRes: Int, val family: FontFamily) {
    Modern("Modern", R.string.core_font_modern, FontFamily.SansSerif),
    Classic("Classic", R.string.core_font_classic, FontFamily.Serif),
    Condensed("Condensed", R.string.core_font_condensed, deviceFamily("sans-serif-condensed")),
    Mono("Mono", R.string.core_font_mono, FontFamily.Monospace),
    Merriweather("Merriweather", R.string.font_merriweather, variableFamily(R.font.merriweather)),
    NunitoSans("Nunito Sans", R.string.font_nunito_sans, variableFamily(R.font.nunito_sans)),
    Roboto("Roboto", R.string.font_roboto, FontFamily.SansSerif),
    Inter("Inter", R.string.font_inter, variableFamily(R.font.inter)),
    Lato("Lato", R.string.font_lato, FontFamily(
        Font(R.font.lato_regular, FontWeight.Normal),
        Font(R.font.lato_medium, FontWeight.Medium),
        Font(R.font.lato_semibold, FontWeight.SemiBold),
        Font(R.font.lato_bold, FontWeight.Bold),
    )),
}

/** One variable font file used at the weights the type scale needs (Android 8+; older phones show the default weight). */
@OptIn(ExperimentalTextApi::class)
private fun variableFamily(@FontRes res: Int) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { w ->
        Font(res, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
    }
)

enum class TextSize(val label: String, @StringRes val labelRes: Int, val scale: Float) {
    Small("Small", R.string.core_text_small, 0.9f),
    Default("Default", R.string.core_text_default, 1f),
    Large("Large", R.string.core_text_large, 1.12f),
    Huge("Extra large", R.string.core_text_extra_large, 1.25f),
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
