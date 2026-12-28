package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Apple-inspired "Liquid Glass" over a living warm sunset (2027 direction).
// Light warm foundation; token names kept so every screen restyles together.
val VantaBackground = Color(0xFFFFF3E6)       // Warm cream
val VantaSurface = Color(0xB8FFFFFF)          // Translucent frosted glass
val VantaSurfaceVariant = Color(0x8CFFFFFF)   // Lighter glass
val VantaSurfaceElevated = Color(0xD9FFFFFF)  // Raised glass
val VantaGlassSurface = Color(0x66FFFFFF)     // Clear glass over gradient

val VantaPrimary = Color(0xFFFF6A00)          // Vivid sunset orange
val VantaSecondary = Color(0xFFFF4D7E)        // Coral pink
val VantaTertiary = Color(0xFFFF9500)         // Warm amber
val VantaFocusBlack = Color(0xFF14100E)       // The one solid black focus element

val VantaTextPrimary = Color(0xFF221812)      // Warm charcoal (readable on glass)
val VantaTextSecondary = Color(0xFF6E5748)
val VantaTextMuted = Color(0xFF9A7E6B)

val VantaCardBorder = Color(0x59FFFFFF)       // Specular glass edge
val VantaHairline = Color(0x1F3A2415)         // Grouped-list hairline separator
val VantaGlow = Color(0x40FF6A00)

val VantaAccent = Color(0xFFFF6A00)
val AccentNeonCyan = Color(0xFFFF4D7E)        // remapped warm (name kept for compat)
val AccentElectricLime = Color(0xFFFF9500)
val AccentSunsetOrange = Color(0xFFFF6A00)

val NeonPurpleGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFFF6A00), Color(0xFFFF4D7E))
)
val SunsetGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFFF9500), Color(0xFFFF6A00), Color(0xFFFF4D7E))
)
val DarkVoidGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFFFFE3C7), Color(0xFFFFF3E6))
)
