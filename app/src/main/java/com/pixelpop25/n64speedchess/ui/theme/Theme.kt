package com.pixelpop25.n64speedchess.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

// ---------- Calm Dark (default) ----------
val DarkBg = Color(0xFF1A1410)           // deep walnut
val DarkSurface = Color(0xFF241C16)
val DarkCard = Color(0xFF2C231C)
val DarkBorder = Color(0xFF3D3228)
val DarkAccent = Color(0xFFC4A35A)       // muted gold
val DarkAccentSoft = Color(0xFF8B7355)
val DarkTextPrimary = Color(0xFFF5F0E8)
val DarkTextSecondary = Color(0xFFB8A99A)
val DarkSuccess = Color(0xFF6B8E4E)
val DarkDanger = Color(0xFFB85C38)

// ---------- Royal Light ----------
val LightBg = Color(0xFFF7F1E5)          // soft ivory
val LightSurface = Color(0xFFFFFBF5)
val LightCard = Color(0xFFFFFFFF)
val LightBorder = Color(0xFFE8D9C0)
val LightAccent = Color(0xFFB8860B)      // dark goldenrod
val LightAccentSoft = Color(0xFFD4AF37)
val LightTextPrimary = Color(0xFF2C2416)
val LightTextSecondary = Color(0xFF6B5B4B)
val LightSuccess = Color(0xFF4A7C3F)
val LightDanger = Color(0xFFA04030)

// ---------- Shared board (classic wood) ----------
val BoardLightSquare = Color(0xFFE8D0A9) // maple
val BoardDarkSquare = Color(0xFFB58863)  // walnut
val BoardLastMove = Color(0x99C4A35A)
val BoardSelected = Color(0xAA8B7355)
val BoardLegalDot = Color(0x66000000)
val BoardCheckGlow = Color(0xCCB85C38)
val BoardCapture = Color(0x99B85C38)
/** Bright red fill for the king in check (spec: #DC2626). */
val BoardCheckRed = Color(0xFFDC2626)
/** Translucent red tint for both squares of a queued pre-move (spec: #88EF4444). */
val BoardPremoveTint = Color(0x88EF4444)

// NAG colors (work on both themes)
val BrilliantCyan = Color(0xFF1BADA6)
val GreatBlue = Color(0xFF5C8BB0)
val BestGreen = Color(0xFF96BC4B)
val ExcellentGreen = Color(0xFF7FA650)
val GoodGrey = Color(0xFF8E9AA0)
val InaccuracyYellow = Color(0xFFF7C631)
val MistakeOrange = Color(0xFFE6912C)
val BlunderRed = Color(0xFFCA3431)

// Theme mode
enum class AppThemeMode { CALM_DARK, ROYAL_LIGHT }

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
    val isDark: Boolean
)

val LocalNexusColors = compositionLocalOf {
    NexusColors(
        bg = DarkBg,
        surface = DarkSurface,
        card = DarkCard,
        border = DarkBorder,
        accent = DarkAccent,
        accentSoft = DarkAccentSoft,
        textPrimary = DarkTextPrimary,
        textSecondary = DarkTextSecondary,
        success = DarkSuccess,
        danger = DarkDanger,
        isDark = true
    )
}

fun colorsFor(mode: AppThemeMode): NexusColors = when (mode) {
    AppThemeMode.CALM_DARK -> NexusColors(
        bg = DarkBg,
        surface = DarkSurface,
        card = DarkCard,
        border = DarkBorder,
        accent = DarkAccent,
        accentSoft = DarkAccentSoft,
        textPrimary = DarkTextPrimary,
        textSecondary = DarkTextSecondary,
        success = DarkSuccess,
        danger = DarkDanger,
        isDark = true
    )
    AppThemeMode.ROYAL_LIGHT -> NexusColors(
        bg = LightBg,
        surface = LightSurface,
        card = LightCard,
        border = LightBorder,
        accent = LightAccent,
        accentSoft = LightAccentSoft,
        textPrimary = LightTextPrimary,
        textSecondary = LightTextSecondary,
        success = LightSuccess,
        danger = LightDanger,
        isDark = false
    )
}

private val DarkScheme = darkColorScheme(
    primary = DarkAccent,
    secondary = DarkAccentSoft,
    background = DarkBg,
    surface = DarkSurface,
    onPrimary = DarkBg,
    onSecondary = DarkTextPrimary,
    onBackground = DarkTextPrimary,
    onSurface = DarkTextPrimary
)

private val LightScheme = lightColorScheme(
    primary = LightAccent,
    secondary = LightAccentSoft,
    background = LightBg,
    surface = LightSurface,
    onPrimary = Color.White,
    onSecondary = LightTextPrimary,
    onBackground = LightTextPrimary,
    onSurface = LightTextPrimary
)

@Composable
fun N64SpeedchessTheme(
    themeMode: AppThemeMode = AppThemeMode.CALM_DARK,
    content: @Composable () -> Unit
) {
    val colors = colorsFor(themeMode)
    val scheme = if (themeMode == AppThemeMode.CALM_DARK) DarkScheme else LightScheme

    androidx.compose.runtime.CompositionLocalProvider(LocalNexusColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            content = content
        )
    }
}

// Legacy aliases so existing code compiles while we migrate
val MidnightBg get() = DarkBg
val DeepSlateSurface get() = DarkSurface
val GlassCardBg get() = DarkCard
val GlassBorder get() = DarkBorder
val ElectricBlue get() = DarkAccent
val CyanGlow get() = DarkAccent
val TextPrimary get() = DarkTextPrimary
val TextSecondary get() = DarkTextSecondary
