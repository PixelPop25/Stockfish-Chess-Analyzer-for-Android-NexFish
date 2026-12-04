package com.pixelpop25.n64speedchess.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val MidnightBg = Color(0xFF070B14)
val DeepSlateSurface = Color(0xFF0F172A)
val GlassCardBg = Color(0xCC162033)
val GlassBorder = Color(0x3338BDF8)
val ElectricBlue = Color(0xFF3B82F6)
val CyanGlow = Color(0xFF00D2FF)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

// NAG Move Classification Colors
val BrilliantCyan = Color(0xFF1BADA6)
val GreatBlue = Color(0xFF5C8BB0)
val BestGreen = Color(0xFF96BC4B)
val InaccuracyYellow = Color(0xFFF7C631)
val MistakeOrange = Color(0xFFE6912C)
val BlunderRed = Color(0xFFCA3431)

// Board Colors (Sleek Slate & Midnight Blue)
val BoardLightSquare = Color(0xFFCBD5E1)
val BoardDarkSquare = Color(0xFF1E3A5F)
val BoardHighlight = Color(0x6600D2FF)

private val N64DarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    secondary = CyanGlow,
    background = MidnightBg,
    surface = DeepSlateSurface,
    onPrimary = Color.White,
    onSecondary = MidnightBg,
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

@Composable
fun N64SpeedchessTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = N64DarkColorScheme,
        content = content
    )
}
