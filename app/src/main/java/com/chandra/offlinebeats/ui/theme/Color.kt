package com.chandra.offlinebeats.ui.theme

import androidx.compose.ui.graphics.Color

// ── Brand teal (shared by both themes) ───────────────────────────────
val Teal = Color(0xFF06A0B5)
val TealBright = Color(0xFF4FD1D9)
val TealDeep = Color(0xFF00505B)
val TealInk = Color(0xFF00727F)      // teal dark enough for text on light backgrounds
val TealMist = Color(0xFFD5F3F5)     // pale teal wash for light-theme containers

// ── Dark theme: the Musium look, teal on near-black ──────────────────
val Ink = Color(0xFF121212)        // app background
val InkRaised = Color(0xFF1E1E1E)  // cards, rows
val InkHigh = Color(0xFF2A2A2A)    // chips, sheets
val InkOutline = Color(0xFF3A3A3A)

val TextPrimary = Color(0xFFF5F5F5)
val TextSecondary = Color(0xFFA6A6A6)

// ── Light theme: "daylight" — soft porcelain with deep-teal ink ───────
val Porcelain = Color(0xFFF4F7F8)      // app background, faintly cool
val PaperWhite = Color(0xFFFFFFFF)     // cards
val Mist = Color(0xFFEAF0F2)           // chips, fields
val MistHigh = Color(0xFFDDE6E9)       // pressed / higher containers
val Hairline = Color(0xFFCBD6DA)       // outlines and dividers

val Graphite = Color(0xFF10191C)       // primary text
val Slate = Color(0xFF55666C)          // secondary text

// Accent strips for mix cards (bright enough for dark, rich enough for light).
val MixColors = listOf(
    Color(0xFFF56B6B), // coral
    Color(0xFFF2C94C), // amber
    Color(0xFF4FD18B), // green
    Color(0xFFA48BFF), // violet
    Color(0xFF5BB8F0), // sky
)
