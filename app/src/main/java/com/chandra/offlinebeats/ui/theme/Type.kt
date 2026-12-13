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
private val Sans = FontFamily.SansSerif

// Trims the extra space above the first line and below the last, so text sits evenly in rows.
private val Trimmed = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both,
)

private fun style(
    size: Int,
    line: Int,
    weight: FontWeight,
    tracking: TextUnit,
) = TextStyle(
    fontFamily = Sans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking,
    lineHeightStyle = Trimmed,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

val Typography = Typography(
    displayLarge = style(52, 58, FontWeight.ExtraBold, (-0.03).em),
    displayMedium = style(44, 50, FontWeight.ExtraBold, (-0.025).em),
    displaySmall = style(36, 42, FontWeight.Bold, (-0.02).em),

    headlineLarge = style(32, 38, FontWeight.ExtraBold, (-0.02).em),
    headlineMedium = style(27, 33, FontWeight.Bold, (-0.015).em),
    headlineSmall = style(23, 29, FontWeight.Bold, (-0.01).em),

    titleLarge = style(20, 26, FontWeight.Bold, (-0.005).em),
    titleMedium = style(16, 22, FontWeight.SemiBold, 0.em),
    titleSmall = style(14, 19, FontWeight.SemiBold, 0.005.em),

    bodyLarge = style(16, 24, FontWeight.Normal, 0.01.em),
    bodyMedium = style(14, 20, FontWeight.Normal, 0.012.em),
    bodySmall = style(12, 17, FontWeight.Normal, 0.02.em),

    labelLarge = style(14, 18, FontWeight.SemiBold, 0.02.em),
    labelMedium = style(12, 16, FontWeight.SemiBold, 0.06.em),
    labelSmall = style(11, 14, FontWeight.Medium, 0.09.em),
)
