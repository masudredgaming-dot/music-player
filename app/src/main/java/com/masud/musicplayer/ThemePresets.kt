package com.masud.musicplayer

/** Theme presets for v2.4. Each preset has its own accent and background mood. */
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
