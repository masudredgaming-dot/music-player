package com.masud.musicplayer

/** Theme presets: v2.4 added 4, v3.0.0 added 4, v4.0.0 adds 4 more (12 colourful presets in total). */
data class ThemePreset(
    val id: String,
    val label: String,
    val blurb: String,
    val darkAccent: Int,
    val lightAccent: Int
)

object ThemePresets {
    const val NEON = "neon"
    const val SUNSET = "sunset"
    const val OCEAN = "ocean"
    const val MONO = "mono"
    const val GALAXY = "galaxy"
    const val FOREST = "forest"
    const val CANDY = "candy"
    const val GOLD = "gold"
    const val CRIMSON = "crimson"
    const val ROSE = "rose"
    const val LIME = "lime"
    const val COBALT = "cobalt"

    val all: List<ThemePreset> = listOf(
        ThemePreset(
            NEON, "Midnight Neon", "Deep black with hot neon pink and violet glow",
            0xFFFF2D8A.toInt(), 0xFFE91E63.toInt()
        ),
        ThemePreset(
            SUNSET, "Sunset Glow", "Warm ember orange and rose on a dark plum night",
            0xFFFF6B3D.toInt(), 0xFFE84A1C.toInt()
        ),
        ThemePreset(
            OCEAN, "Deep Ocean", "Cool aqua and teal on a deep sea blue",
            0xFF22D3EE.toInt(), 0xFF0284C7.toInt()
        ),
        ThemePreset(
            MONO, "Mono Steel", "Clean silver and graphite, calm and sharp",
            0xFFE2E8F0.toInt(), 0xFF2A2A30.toInt()
        ),
        ThemePreset(
            GALAXY, "Galaxy Violet", "Starry violet and indigo with a blue glow",
            0xFF9D6BFF.toInt(), 0xFF6C3FD1.toInt()
        ),
        ThemePreset(
            FOREST, "Forest Mint", "Fresh mint and emerald on a deep forest night",
            0xFF2EE6A8.toInt(), 0xFF0E8F6E.toInt()
        ),
        ThemePreset(
            CANDY, "Candy Rose", "Sweet rose and peach with a playful pink glow",
            0xFFFF5CA8.toInt(), 0xFFD81B60.toInt()
        ),
        ThemePreset(
            GOLD, "Golden Amber", "Warm amber and honey gold on a dark brown night",
            0xFFFFB020.toInt(), 0xFFB26A00.toInt()
        ),
        // v4.0.0 premium presets
        ThemePreset(
            CRIMSON, "Royal Crimson", "Bold ruby red with velvet depth and a warm glow",
            0xFFFF3B5C.toInt(), 0xFFC8102E.toInt()
        ),
        ThemePreset(
            ROSE, "Rose Gold", "Soft rose gold with a warm blush shimmer",
            0xFFFF8FA3.toInt(), 0xFFC94F6D.toInt()
        ),
        ThemePreset(
            LIME, "Cyber Lime", "Electric lime with a dark neon edge",
            0xFFB6F23A.toInt(), 0xFF4D7C0F.toInt()
        ),
        ThemePreset(
            COBALT, "Electric Cobalt", "Crisp electric blue with a cool deep glow",
            0xFF5B8CFF.toInt(), 0xFF1D4ED8.toInt()
        )
    )

    fun find(id: String?): ThemePreset =
        all.firstOrNull { it.id == id } ?: all[0]

    fun label(id: String?): String = find(id).label

    fun accent(id: String?, dark: Boolean): Int {
        val p = find(id)
        return if (dark) p.darkAccent else p.lightAccent
    }

    fun next(id: String?): ThemePreset {
        val i = all.indexOfFirst { it.id == id }
        return all[(i + 1 + all.size) % all.size]
    }
}
