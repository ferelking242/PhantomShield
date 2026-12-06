package com.phantomshield.app.ui.theme

import androidx.compose.ui.graphics.Color

// One accent, everything else neutral. The interface stays quiet so the red marks that matter -
// the ghost touches - are the only thing that draws the eye.
val Indigo = Color(0xFF8B7BFF)
val IndigoDeep = Color(0xFF5B4BD6)
val Cyan = Color(0xFF8B7BFF)
val Mint = Color(0xFF8B7BFF)
val Amber = Color(0xFFC9A227)
val Coral = Color(0xFFE5484D)

// Surfaces (dark first)
val Ink = Color(0xFF08070C)
val InkElevated = Color(0xFF101018)
val InkSurface = Color(0xFF17171F)
val InkOutline = Color(0xFF26262F)

// Surfaces (light)
val Paper = Color(0xFFF6F6F8)
val PaperElevated = Color(0xFFFFFFFF)
val PaperSurface = Color(0xFFEDEDF1)
val PaperOutline = Color(0xFFD6D6DE)

val TextPrimaryDark = Color(0xFFEDEDF2)
val TextSecondaryDark = Color(0xFF9A9AA8)
val TextPrimaryLight = Color(0xFF14141A)
val TextSecondaryLight = Color(0xFF5A5A66)

// Status
val StatusActive = Indigo
val StatusPaused = Amber
val StatusStopped = Coral
val StatusGhost = Color(0xFFE5484D)

// Dead zones / overlays
val DeadZoneOverlay = Color(0x1FE5484D)
val DeadZoneBorder = Color(0xFFE5484D)
val DrawingZone = Color(0x1F8B7BFF)
val DrawingBorder = Color(0xFF8B7BFF)

// Heatmap ramp: a single hue, dark to light. No rainbow.
val HeatLow = Color(0xFF2A2440)
val HeatMid = Color(0xFF5B4BD6)
val HeatHigh = Color(0xFFE9E5FF)
