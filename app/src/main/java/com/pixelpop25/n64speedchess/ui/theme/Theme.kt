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
    CALM_WALNUT("Calm Walnut"),
    NEXFISH_DARK("NexFish Dark"),
    ARCADE_NEON("Arcade Neon"),
    OCEAN_TEAL("Ocean Teal"),
    ROYAL_PURPLE("Royal Purple"),
    FOREST_GREEN("Forest Green"),
    CRIMSON_NIGHT("Crimson Night"),
    SLATE_BLUE("Slate Blue"),
    SANDSTONE("Sandstone"),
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
        isDark = true,
        boardLight = Color(0xFFB8E0C8),
        boardDark = Color(0xFF2A4A3A)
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
        isDark = true,
        boardLight = Color(0xFFE0B8F0),
        boardDark = Color(0xFF3A2A50)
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
        isDark = true,
        boardLight = Color(0xFFB8E0DC),
        boardDark = Color(0xFF1A4A48)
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
        isDark = true,
        boardLight = Color(0xFFE0D0F0),
        boardDark = Color(0xFF3A2A55)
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
        isDark = true,
        boardLight = Color(0xFFE8D0A9),
        boardDark = Color(0xFFB58863)
    )

    AppThemeMode.FOREST_GREEN -> NexusColors(
        bg = Color(0xFF0C1610), surface = Color(0xFF142018), card = Color(0xFF1C2A20),
        border = Color(0xFF2E4034), accent = Color(0xFF7CB342), accentSoft = Color(0xFF558B2F),
        textPrimary = Color(0xFFE8F5E9), textSecondary = Color(0xFFA5D6A7),
        success = Color(0xFF7CB342), danger = Color(0xFFE57373), isDark = true,
        boardLight = Color(0xFFC8E6C9), boardDark = Color(0xFF2E5A3A)
    )
    AppThemeMode.CRIMSON_NIGHT -> NexusColors(
        bg = Color(0xFF1A0A0C), surface = Color(0xFF241014), card = Color(0xFF2E161A),
        border = Color(0xFF4A2028), accent = Color(0xFFEF5350), accentSoft = Color(0xFFC62828),
        textPrimary = Color(0xFFFFEBEE), textSecondary = Color(0xFFEF9A9A),
        success = Color(0xFF81C784), danger = Color(0xFFEF5350), isDark = true,
        boardLight = Color(0xFFFFCDD2), boardDark = Color(0xFF5D2A30)
    )
    AppThemeMode.SLATE_BLUE -> NexusColors(
        bg = Color(0xFF0D1117), surface = Color(0xFF161B22), card = Color(0xFF1C2330),
        border = Color(0xFF30363D), accent = Color(0xFF58A6FF), accentSoft = Color(0xFF1F6FEB),
        textPrimary = Color(0xFFE6EDF3), textSecondary = Color(0xFF8B949E),
        success = Color(0xFF3FB950), danger = Color(0xFFF85149), isDark = true,
        boardLight = Color(0xFFC9D1D9), boardDark = Color(0xFF2D4A6F)
    )
    AppThemeMode.SANDSTONE -> NexusColors(
        bg = Color(0xFF1C1814), surface = Color(0xFF26201A), card = Color(0xFF302820),
        border = Color(0xFF4A3E32), accent = Color(0xFFD4A574), accentSoft = Color(0xFFA67C52),
        textPrimary = Color(0xFFF5EDE4), textSecondary = Color(0xFFC4B5A0),
        success = Color(0xFF8FBC8F), danger = Color(0xFFCD5C5C), isDark = true,
        boardLight = Color(0xFFE8D5B7), boardDark = Color(0xFF8B6914)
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
        isDark = false,
        boardLight = Color(0xFFF0E6D0),
        boardDark = Color(0xFFB58863)
    )
}

@Composable
fun N64SpeedchessTheme(
    themeMode: AppThemeMode = AppThemeMode.CALM_WALNUT,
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
