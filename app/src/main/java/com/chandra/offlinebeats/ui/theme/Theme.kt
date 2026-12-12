package com.chandra.offlinebeats.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ColorScheme = darkColorScheme(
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
)

/** OfflineBeats is a dark-only app, like the Musium design it follows. */
@Composable
fun OfflineBeatsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ColorScheme,
        typography = Typography,
        content = content,
    )
}
