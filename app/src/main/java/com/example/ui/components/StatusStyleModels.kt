package com.example.ui.components

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

data class StatusGradientPreset(
    val code: String,
    val label: String,
    val colors: List<Color>
) {
    fun brush(): Brush = Brush.linearGradient(colors = colors)
}

enum class StatusFontStyle(
    val code: String,
    val label: String,
    val family: FontFamily,
    val weight: FontWeight
) {
    CLEAN("n", "Clean", FontFamily.SansSerif, FontWeight.Medium),
    BOLD("b", "Bold", FontFamily.SansSerif, FontWeight.Bold),
    SERIF("s", "Serif", FontFamily.Serif, FontWeight.SemiBold),
    MONO("m", "Mono", FontFamily.Monospace, FontWeight.Medium);

    companion object {
        fun fromCode(code: String?): StatusFontStyle =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: BOLD
    }
}

object StatusStyleCodec {
    val GRADIENTS: List<StatusGradientPreset> = listOf(
        StatusGradientPreset("G1", "Teal", listOf(Color(0xFF044E46), Color(0xFF0E8E7D), Color(0xFF14B8A6))),
        StatusGradientPreset("G2", "Midnight", listOf(Color(0xFF0F172A), Color(0xFF1E3A8A), Color(0xFF38BDF8))),
        StatusGradientPreset("G3", "Sunset", listOf(Color(0xFF9A3412), Color(0xFFEA580C), Color(0xFFF59E0B))),
        StatusGradientPreset("G4", "Berry", listOf(Color(0xFF581C87), Color(0xFF9D174D), Color(0xFFF43F5E))),
        StatusGradientPreset("G5", "Aurora", listOf(Color(0xFF064E3B), Color(0xFF0F766E), Color(0xFF6366F1))),
        StatusGradientPreset("G6", "Velvet", listOf(Color(0xFF312E81), Color(0xFF6D28D9), Color(0xFFEC4899)))
    )

    /**
     * Compactly encodes gradient + font style within Firestore's 16-char limit
     * on `backgroundColorHex` (e.g. "G1|s" = 4 chars).
     */
    fun encode(gradientCode: String, fontStyle: StatusFontStyle): String =
        "$gradientCode|${fontStyle.code}"

    fun decode(raw: String): Pair<Brush, StatusFontStyle> {
        val trimmed = raw.trim()
        if (trimmed.contains("|")) {
            val parts = trimmed.split("|")
            val gradCode = parts.getOrNull(0).orEmpty()
            val fontCode = parts.getOrNull(1).orEmpty()
            val gradient = GRADIENTS.firstOrNull { it.code.equals(gradCode, ignoreCase = true) }
                ?: GRADIENTS.first()
            return gradient.brush() to StatusFontStyle.fromCode(fontCode)
        }
        val legacyColor = runCatching {
            Color(android.graphics.Color.parseColor(trimmed))
        }.getOrDefault(Color(0xFF075E54))
        val softBrush = Brush.linearGradient(
            listOf(legacyColor, legacyColor.copy(alpha = 0.86f))
        )
        return softBrush to StatusFontStyle.BOLD
    }
}
