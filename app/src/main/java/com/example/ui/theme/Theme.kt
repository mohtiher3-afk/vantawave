package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeAccent(val displayName: String, val primary: Color, val secondary: Color) {
    NEON_PURPLE("Sunset Orange", VantaPrimary, VantaSecondary),
    NEON_CYAN("Coral Pink", VantaSecondary, VantaPrimary),
    ELECTRIC_LIME("Warm Amber", AccentElectricLime, VantaSecondary),
    SUNSET_ORANGE("Deep Sunset", AccentSunsetOrange, VantaTertiary)
}

// Squircle-leaning continuous corners, larger than Material defaults.
private val VantaShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(28.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun VantaWaveTheme(
    accent: ThemeAccent = ThemeAccent.NEON_PURPLE,
    content: @Composable () -> Unit
) {
    val colorScheme = lightColorScheme(
        primary = accent.primary,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE0C2),
        onPrimaryContainer = VantaTextPrimary,
        secondary = accent.secondary,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFFDCE6),
        onSecondaryContainer = VantaTextPrimary,
        tertiary = VantaTertiary,
        onTertiary = Color.White,
        background = VantaBackground,
        onBackground = VantaTextPrimary,
        surface = Color(0xFFFFFBF5),
        onSurface = VantaTextPrimary,
        surfaceVariant = Color(0xFFFFE9D6),
        onSurfaceVariant = VantaTextSecondary,
        outline = VantaHairline,
        outlineVariant = VantaCardBorder
    )
    MaterialTheme(colorScheme = colorScheme, typography = Typography, shapes = VantaShapes, content = content)
}
