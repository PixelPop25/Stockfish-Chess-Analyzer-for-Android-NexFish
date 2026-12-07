package com.pixelpop25.n64speedchess.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

// ---------- Shared board (classic wood) ----------
val BoardLightSquare = Color(0xFFE8D0A9)
val BoardDarkSquare = Color(0xFFB58863)
val BoardLastMove = Color(0x99C4A35A)
val BoardSelected = Color(0xAA8B7355)
val BoardLegalDot = Color(0x66000000)
val BoardCheckGlow = Color(0xCCB85C38)
val BoardCapture = Color(0x99B85C38)
val BoardCheckRed = Color(0xFFDC2626)
val BoardPremoveTint = Color(0x88EF4444)

// NAG colors
val BrilliantCyan = Color(0xFF1BADA6)
val GreatBlue = Color(0xFF5C8BB0)
val BestGreen = Color(0xFF96BC4B)
val ExcellentGreen = Color(0xFF7FA650)
val GoodGrey = Color(0xFF8E9AA0)
val InaccuracyYellow = Color(0xFFF7C631)
val MistakeOrange = Color(0xFFE6912C)
val BlunderRed = Color(0xFFCA3431)

/** Named palettes the user can pick in Settings. */
enum class AppThemeMode(val label: String) {
    NEXFISH_DARK("NexFish Dark"),
    ARCADE_NEON("Arcade Neon"),
    OCEAN_TEAL("Ocean Teal"),
    ROYAL_PURPLE("Royal Purple"),
    CALM_WALNUT("Calm Walnut"),
    ROYAL_LIGHT("Royal Light")
}

data class NexusColors(
    val bg: Color,
    val surface: Color,
    val card: Color,
    val border: Color,
    val accent: Color,
    val accentSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val success: Color,
    val danger: Color,
    val isDark: Boolean,
    val boardLight: Color = Color(0xFFE8D0A9),
    val boardDark: Color = Color(0xFFB58863)
)

val LocalNexusColors = compositionLocalOf {
    colorsFor(AppThemeMode.NEXFISH_DARK)
}

fun colorsFor(mode: AppThemeMode): NexusColors = when (mode) {
    AppThemeMode.NEXFISH_DARK -> NexusColors(
        bg = Color(0xFF0B1220),
        surface = Color(0xFF121A2B),
        card = Color(0xFF1A2438),
        border = Color(0xFF2A3A55),
        accent = Color(0xFF3DDC97),          // neon mint
        accentSoft = Color(0xFF2A9B6E),
        textPrimary = Color(0xFFE8F1FF),
        textSecondary = Color(0xFF9BB0C9),
        success = Color(0xFF3DDC97),
        danger = Color(0xFFFF5C7A),
        isDark = true
    )
    AppThemeMode.ARCADE_NEON -> NexusColors(
        bg = Color(0xFF0A0A12),
        surface = Color(0xFF14141F),
        card = Color(0xFF1C1C2A),
        border = Color(0xFF3A2A55),
        accent = Color(0xFFFF2BD6),          // hot pink
        accentSoft = Color(0xFF7B2BFF),
        textPrimary = Color(0xFFF5F0FF),
        textSecondary = Color(0xFFB8A8D8),
        success = Color(0xFF39FF14),
        danger = Color(0xFFFF3B3B),
        isDark = true
    )
    AppThemeMode.OCEAN_TEAL -> NexusColors(
        bg = Color(0xFF071A1C),
        surface = Color(0xFF0D2629),
        card = Color(0xFF123338),
        border = Color(0xFF1F4A50),
        accent = Color(0xFF2EC4B6),
        accentSoft = Color(0xFF1A8F85),
        textPrimary = Color(0xFFE6FBFA),
        textSecondary = Color(0xFF9BC9C6),
        success = Color(0xFF2EC4B6),
        danger = Color(0xFFE76F51),
        isDark = true
    )
    AppThemeMode.ROYAL_PURPLE -> NexusColors(
        bg = Color(0xFF140B1F),
        surface = Color(0xFF1E1230),
        card = Color(0xFF2A1A42),
        border = Color(0xFF3D2A5C),
        accent = Color(0xFFC77DFF),
        accentSoft = Color(0xFF9B5DE5),
        textPrimary = Color(0xFFF4ECFF),
        textSecondary = Color(0xFFC4B0E0),
        success = Color(0xFF80ED99),
        danger = Color(0xFFF72585),
        isDark = true
    )
    AppThemeMode.CALM_WALNUT -> NexusColors(
        bg = Color(0xFF1A1410),
        surface = Color(0xFF241C16),
        card = Color(0xFF2C231C),
        border = Color(0xFF3D3228),
        accent = Color(0xFFC4A35A),
        accentSoft = Color(0xFF8B7355),
        textPrimary = Color(0xFFF5F0E8),
        textSecondary = Color(0xFFB8A99A),
        success = Color(0xFF6B8E4E),
        danger = Color(0xFFB85C38),
        isDark = true
    )
    AppThemeMode.ROYAL_LIGHT -> NexusColors(
        bg = Color(0xFFF7F1E5),
        surface = Color(0xFFFFFBF5),
        card = Color(0xFFFFFFFF),
        border = Color(0xFFE8D9C0),
        accent = Color(0xFFB8860B),
        accentSoft = Color(0xFFD4AF37),
        textPrimary = Color(0xFF2C2416),
        textSecondary = Color(0xFF6B5B4B),
        success = Color(0xFF4A7C3F),
        danger = Color(0xFFA04030),
        isDark = false
    )
}

@Composable
fun N64SpeedchessTheme(
    themeMode: AppThemeMode = AppThemeMode.NEXFISH_DARK,
    content: @Composable () -> Unit
) {
    val colors = colorsFor(themeMode)
    val scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.accent,
            secondary = colors.accentSoft,
            background = colors.bg,
            surface = colors.surface,
            onPrimary = colors.bg,
            onSecondary = colors.textPrimary,
            onBackground = colors.textPrimary,
            onSurface = colors.textPrimary
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            secondary = colors.accentSoft,
            background = colors.bg,
            surface = colors.surface,
            onPrimary = Color.White,
            onSecondary = colors.textPrimary,
            onBackground = colors.textPrimary,
            onSurface = colors.textPrimary
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalNexusColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

// Legacy aliases
val DarkBg get() = colorsFor(AppThemeMode.NEXFISH_DARK).bg
val DarkSurface get() = colorsFor(AppThemeMode.NEXFISH_DARK).surface
val DarkCard get() = colorsFor(AppThemeMode.NEXFISH_DARK).card
val DarkBorder get() = colorsFor(AppThemeMode.NEXFISH_DARK).border
val DarkAccent get() = colorsFor(AppThemeMode.NEXFISH_DARK).accent
val DarkAccentSoft get() = colorsFor(AppThemeMode.NEXFISH_DARK).accentSoft
val DarkTextPrimary get() = colorsFor(AppThemeMode.NEXFISH_DARK).textPrimary
val DarkTextSecondary get() = colorsFor(AppThemeMode.NEXFISH_DARK).textSecondary
val DarkSuccess get() = colorsFor(AppThemeMode.NEXFISH_DARK).success
val DarkDanger get() = colorsFor(AppThemeMode.NEXFISH_DARK).danger
val MidnightBg get() = DarkBg
val DeepSlateSurface get() = DarkSurface
val GlassCardBg get() = DarkCard
val GlassBorder get() = DarkBorder
val ElectricBlue get() = DarkAccent
val CyanGlow get() = DarkAccent
val TextPrimary get() = DarkTextPrimary
val TextSecondary get() = DarkTextSecondary
