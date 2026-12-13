package com.chandra.offlinebeats.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/*
 * Type system — built only from the phone's own font (Roboto / the system sans),
 * so nothing is downloaded. Character comes from weight, size and tracking:
 *  • Display & headlines: heavy (ExtraBold/Bold) with tight, slightly negative tracking — punchy like Musium.
 *  • Titles: SemiBold, neutral tracking — song names, section headers.
 *  • Body: Regular with generous line height for lists and lyrics.
 *  • Labels: Medium/SemiBold with open tracking — small caps-style captions ("PLAYING FROM").
 */

// Trims the extra space above the first line and below the last, so text sits evenly in rows.
private val Trimmed = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both,
)

/** Telugu, Hindi, Tamil and Kannada need taller lines and no letter tracking. */
private var roomy = false

private fun style(
    family: FontFamily,
    size: Int,
    line: Int,
    weight: FontWeight,
    tracking: TextUnit,
) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = if (roomy) (line * 1.3f).sp else line.sp,
    letterSpacing = if (roomy) 0.em else tracking,
    lineHeightStyle = if (roomy) LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None) else Trimmed,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/** The type scale for a font family; see [AppFont]. */
fun appTypography(family: FontFamily, roomyText: Boolean = false): Typography {
    roomy = roomyText
    return buildTypography(family)
}

private fun buildTypography(family: FontFamily) = Typography(
    displayLarge = style(family, 52, 58, FontWeight.ExtraBold, (-0.03).em),
    displayMedium = style(family, 44, 50, FontWeight.ExtraBold, (-0.025).em),
    displaySmall = style(family, 36, 42, FontWeight.Bold, (-0.02).em),

    headlineLarge = style(family, 32, 38, FontWeight.ExtraBold, (-0.02).em),
    headlineMedium = style(family, 27, 33, FontWeight.Bold, (-0.015).em),
    headlineSmall = style(family, 23, 29, FontWeight.Bold, (-0.01).em),

    titleLarge = style(family, 20, 26, FontWeight.Bold, (-0.005).em),
    titleMedium = style(family, 16, 22, FontWeight.SemiBold, 0.em),
    titleSmall = style(family, 14, 19, FontWeight.SemiBold, 0.005.em),

    bodyLarge = style(family, 16, 24, FontWeight.Normal, 0.01.em),
    bodyMedium = style(family, 14, 20, FontWeight.Normal, 0.012.em),
    bodySmall = style(family, 12, 17, FontWeight.Normal, 0.02.em),

    labelLarge = style(family, 14, 18, FontWeight.SemiBold, 0.02.em),
    labelMedium = style(family, 12, 16, FontWeight.SemiBold, 0.06.em),
    labelSmall = style(family, 11, 14, FontWeight.Medium, 0.09.em),
)

val Typography = appTypography(FontFamily.SansSerif)
