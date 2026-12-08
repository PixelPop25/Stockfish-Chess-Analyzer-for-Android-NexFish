package com.pixelpop25.n64speedchess.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Board square colours only — independent of the app chrome palette.
 * Names inspired by popular chess clients (Cappuccino, Greenwich, …).
 */
enum class BoardTheme(
    val label: String,
    val light: Color,
    val dark: Color
) {
    CAPPUCCINO("Cappuccino", Color(0xFFE8D0A9), Color(0xFFB58863)),
    GREENWICH("Greenwich", Color(0xFFEEF0C8), Color(0xFF769656)),
    RIVIERA("Riviera", Color(0xFFDEE3EF), Color(0xFF8CA2D0)),
    ICEBERG("Iceberg", Color(0xFFE8EEF2), Color(0xFFA0B0BC)),
    HONEYMOON("Honeymoon", Color(0xFFF5D9A8), Color(0xFFD0894A)),
    LAVENDER("Lavender", Color(0xFFEDE4F5), Color(0xFF9B7BB8)),
    CARRARA("Carrara", Color(0xFFF0F0F0), Color(0xFF9A9A9A)),
    MERINO("Merino", Color(0xFFE8C9A0), Color(0xFFA66B3A)),
    FOOTBALL("Football", Color(0xFFC8E6A0), Color(0xFF4A8F3C)),
    SUBMARINE("Submarine", Color(0xFFD4D0C8), Color(0xFF7A6E5E)),
    COTTON("Cotton Field", Color(0xFFE8E4DC), Color(0xFF9A9A92)),
    CORTEN("Corten", Color(0xFFE8C878), Color(0xFFB06030)),
    CONCRETE("Concrete", Color(0xFFE0E0E0), Color(0xFF808890)),
    WALNUT("Walnut", Color(0xFFF0D9B5), Color(0xFFB58863)),
    BLUE_STEEL("Blue Steel", Color(0xFFD0DCEC), Color(0xFF4A6A8A)),
    ROSE("Rose", Color(0xFFF5E0E8), Color(0xFFC07090));

    companion object {
        fun byName(name: String?): BoardTheme =
            entries.firstOrNull { it.name.equals(name, true) || it.label.equals(name, true) }
                ?: CAPPUCCINO
    }
}
