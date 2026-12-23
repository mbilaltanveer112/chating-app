package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class ChatAccentOption(
    val wireKey: String,
    val label: String,
    val darkAccent: Color,
    val darkOnAccent: Color,
    val lightAccent: Color,
    val lightOnAccent: Color
) {
    DEFAULT(
        wireKey = "default",
        label = "Pulse Teal",
        darkAccent = ElectricTeal,
        darkOnAccent = DeepTealOnPrimary,
        lightAccent = DeepTealPrimary,
        lightOnAccent = CrispWhite
    ),
    CLASSIC(
        wireKey = "classic",
        label = "Classic Green",
        darkAccent = ChatAccentGreen,
        darkOnAccent = ChatInkDark,
        lightAccent = ChatAccentGreen,
        lightOnAccent = ChatInkDark
    ),
    COBALT(
        wireKey = "cobalt",
        label = "Work Cobalt",
        darkAccent = Color(0xFF2563EB),
        darkOnAccent = Color(0xFFFFFFFF),
        lightAccent = Color(0xFF1D4ED8),
        lightOnAccent = Color(0xFFFFFFFF)
    ),
    ROSE(
        wireKey = "rose",
        label = "Personal Rose",
        darkAccent = Color(0xFFE11D48),
        darkOnAccent = Color(0xFFFFFFFF),
        lightAccent = Color(0xFFBE123C),
        lightOnAccent = Color(0xFFFFFFFF)
    ),
    EMERALD(
        wireKey = "emerald",
        label = "Focus Emerald",
        darkAccent = Color(0xFF10B981),
        darkOnAccent = Color(0xFF042F2E),
        lightAccent = Color(0xFF047857),
        lightOnAccent = Color(0xFFFFFFFF)
    ),
    VIOLET(
        wireKey = "violet",
        label = "Creative Violet",
        darkAccent = Color(0xFF7C3AED),
        darkOnAccent = Color(0xFFFFFFFF),
        lightAccent = Color(0xFF6D28D9),
        lightOnAccent = Color(0xFFFFFFFF)
    ),
    AMBER(
        wireKey = "amber",
        label = "Priority Amber",
        darkAccent = Color(0xFFF59E0B),
        darkOnAccent = Color(0xFF1C1917),
        lightAccent = Color(0xFFB45309),
        lightOnAccent = Color(0xFFFFFFFF)
    );

    fun accentColor(isDarkTheme: Boolean): Color = if (isDarkTheme) darkAccent else lightAccent
    fun onAccentColor(isDarkTheme: Boolean): Color = if (isDarkTheme) darkOnAccent else lightOnAccent

    companion object {
        fun fromWire(value: String?): ChatAccentOption =
            entries.firstOrNull { it.wireKey == value } ?: DEFAULT
    }
}

enum class WallpaperCategory(val label: String) {
    ALL("All"),
    GALLERY("Gallery"),
    GRADIENT("Gradients"),
    PATTERN("Patterns"),
    SOLID("Classic")
}

enum class WallpaperIntensity(
    val wireKey: String,
    val label: String,
    val scaleFactor: Float
) {
    SUBTLE("subtle", "Subtle", 0.65f),
    BALANCED("balanced", "Balanced", 1.0f),
    VIVID("vivid", "Vivid", 1.4f);

    companion object {
        fun fromWire(value: String?): WallpaperIntensity =
            entries.firstOrNull { it.wireKey == value } ?: BALANCED
    }
}

enum class ChatBackgroundOption(
    val wireKey: String,
    val label: String,
    val subtitle: String,
    val category: WallpaperCategory
) {
    DEFAULT("default", "Clean", "Matches app theme", WallpaperCategory.SOLID),
    CLASSIC_DOODLE("classic_doodle", "Classic Beige", "Warm doodle canvas", WallpaperCategory.SOLID),
    CUSTOM_IMAGE("custom_image", "Gallery Photo", "From your device", WallpaperCategory.GALLERY),

    // Gradients
    SOFT_TINT("soft_tint", "Soft Tint", "Gentle accent wash", WallpaperCategory.GRADIENT),
    AURORA_GLOW("aurora_glow", "Aurora", "Dual radial glow", WallpaperCategory.GRADIENT),
    OCEAN_MIST("ocean_mist", "Ocean Mist", "Teal to deep indigo", WallpaperCategory.GRADIENT),
    SUNSET_WARMTH("sunset_warmth", "Sunset", "Coral, amber & plum", WallpaperCategory.GRADIENT),
    FOREST_DUSK("forest_dusk", "Forest", "Emerald to sage", WallpaperCategory.GRADIENT),
    MIDNIGHT_VELVET("midnight_velvet", "Midnight", "Twilight indigo haze", WallpaperCategory.GRADIENT),
    ROSE_QUARTZ("rose_quartz", "Rose Quartz", "Blush & soft mauve", WallpaperCategory.GRADIENT),
    SAND_DUNE("sand_dune", "Sand Dune", "Warm stone & clay", WallpaperCategory.GRADIENT),

    // Patterns
    WORK_GRID("work_grid", "Grid", "Crisp drafting lines", WallpaperCategory.PATTERN),
    PERSONAL_WAVES("personal_waves", "Waves", "Flowing sine ribbons", WallpaperCategory.PATTERN),
    DOT_MATRIX("dot_matrix", "Dots", "Staggered dot matrix", WallpaperCategory.PATTERN),
    HEX_MESH("hex_mesh", "Honeycomb", "Hexagonal lattice", WallpaperCategory.PATTERN),
    DIAGONAL_STRIPES("diagonal_stripes", "Pinstripe", "Angled fine lines", WallpaperCategory.PATTERN),
    CONTOUR_RINGS("contour_rings", "Topography", "Organic contour rings", WallpaperCategory.PATTERN),
    DIAMOND_LATTICE("diamond_lattice", "Diamonds", "Minimal crosshatch", WallpaperCategory.PATTERN),
    CONSTELLATION("constellation", "Starlight", "Linked star specks", WallpaperCategory.PATTERN);

    companion object {
        fun fromWire(value: String?): ChatBackgroundOption =
            entries.firstOrNull { it.wireKey == value } ?: DEFAULT
    }
}

enum class ChatCategoryTag(
    val wireKey: String,
    val label: String
) {
    NONE("none", "None"),
    PERSONAL("personal", "Personal"),
    WORK("work", "Work"),
    PRIORITY("priority", "Priority");

    companion object {
        fun fromWire(value: String?): ChatCategoryTag =
            entries.firstOrNull { it.wireKey == value } ?: NONE
    }
}

data class ChatThemePreference(
    val accent: ChatAccentOption = ChatAccentOption.DEFAULT,
    val background: ChatBackgroundOption = ChatBackgroundOption.DEFAULT,
    val tag: ChatCategoryTag = ChatCategoryTag.NONE,
    val intensity: WallpaperIntensity = WallpaperIntensity.BALANCED,
    val customImageKey: String? = null
) {
    val isDefault: Boolean
        get() = accent == ChatAccentOption.DEFAULT &&
            background == ChatBackgroundOption.DEFAULT &&
            tag == ChatCategoryTag.NONE &&
            intensity == WallpaperIntensity.BALANCED &&
            customImageKey.isNullOrBlank()

    fun toWireString(): String {
        if (isDefault) return ""
        return buildString {
            append("accent=${accent.wireKey};bg=${background.wireKey};tag=${tag.wireKey}")
            if (intensity != WallpaperIntensity.BALANCED) {
                append(";int=${intensity.wireKey}")
            }
            val img = customImageKey?.trim().orEmpty()
            if (background == ChatBackgroundOption.CUSTOM_IMAGE && img.isNotEmpty()) {
                append(";img=$img")
            }
        }
    }

    companion object {
        /** Key inside `users/{uid}.chatThemes` storing the global default chat wallpaper/theme. */
        const val GLOBAL_DEFAULT_CHAT_ID = "__default__"

        val Default = ChatThemePreference()

        val Presets: List<Pair<String, ChatThemePreference>> = listOf(
            "Pulse Teal" to Default,
            "Classic" to ChatThemePreference(
                accent = ChatAccentOption.CLASSIC,
                background = ChatBackgroundOption.CLASSIC_DOODLE,
                tag = ChatCategoryTag.NONE
            ),
            "Ocean" to ChatThemePreference(
                accent = ChatAccentOption.DEFAULT,
                background = ChatBackgroundOption.OCEAN_MIST,
                tag = ChatCategoryTag.NONE
            ),
            "Sunset" to ChatThemePreference(
                accent = ChatAccentOption.AMBER,
                background = ChatBackgroundOption.SUNSET_WARMTH,
                tag = ChatCategoryTag.NONE
            ),
            "Personal" to ChatThemePreference(
                accent = ChatAccentOption.ROSE,
                background = ChatBackgroundOption.PERSONAL_WAVES,
                tag = ChatCategoryTag.PERSONAL
            ),
            "Work" to ChatThemePreference(
                accent = ChatAccentOption.COBALT,
                background = ChatBackgroundOption.WORK_GRID,
                tag = ChatCategoryTag.WORK
            ),
            "Focus" to ChatThemePreference(
                accent = ChatAccentOption.EMERALD,
                background = ChatBackgroundOption.CONTOUR_RINGS,
                tag = ChatCategoryTag.WORK
            ),
            "Creative" to ChatThemePreference(
                accent = ChatAccentOption.VIOLET,
                background = ChatBackgroundOption.CONSTELLATION,
                tag = ChatCategoryTag.NONE
            )
        )

        fun fromWireString(raw: String?): ChatThemePreference {
            if (raw.isNullOrBlank()) return Default
            val parts = raw.split(";")
                .mapNotNull { segment ->
                    val idx = segment.indexOf('=')
                    if (idx <= 0) null
                    else segment.substring(0, idx).trim() to segment.substring(idx + 1).trim()
                }
                .toMap()
            val bg = ChatBackgroundOption.fromWire(parts["bg"])
            val img = parts["img"]?.takeIf {
                bg == ChatBackgroundOption.CUSTOM_IMAGE && it.isNotBlank() && !it.contains("..")
            }
            return ChatThemePreference(
                accent = ChatAccentOption.fromWire(parts["accent"]),
                background = if (bg == ChatBackgroundOption.CUSTOM_IMAGE && img == null) ChatBackgroundOption.DEFAULT else bg,
                tag = ChatCategoryTag.fromWire(parts["tag"]),
                intensity = WallpaperIntensity.fromWire(parts["int"]),
                customImageKey = img
            )
        }

        fun resolveForChat(chatThemes: Map<String, String>, chatId: String): ChatThemePreference {
            val perChatRaw = chatThemes[chatId]
            if (!perChatRaw.isNullOrBlank()) return fromWireString(perChatRaw)
            return fromWireString(chatThemes[GLOBAL_DEFAULT_CHAT_ID])
        }
    }
}
