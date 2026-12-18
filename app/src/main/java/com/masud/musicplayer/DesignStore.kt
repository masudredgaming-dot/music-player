package com.masud.musicplayer

import android.content.Context
import android.graphics.Color

/**
 * User design values for one appearance mode.
 *
 *  accent    - ARGB colour used for buttons, highlights, progress and the notification accent
 *  bgShift   - -100..100, shifts the clay base tone of the page in this mode
 *  radiusDp  - 8..32, corner radius of cards, buttons, sheets and the mini player
 *  depth     - 1 soft, 2 medium, 3 deep (shadow softness and elevation)
 *  textStep  - 0 small, 1 normal, 2 large
 */
data class Design(
    val accent: Int,
    val bgShift: Int,
    val radiusDp: Int,
    val depth: Int,
    val textStep: Int,
    val preset: String = ThemePresets.NEON
)

/**
 * Persists design values with separate storage for the Light and the Dark mode.
 *
 * Values are written on every change, so a slider result survives a kill or a restart
 * even if the user leaves the Design Studio without pressing Save.
 */
object DesignStore {

    private const val PREFS = "design_studio_v20"

    private const val LIGHT_ACCENT = 0xFFE91E63.toInt()
    private const val DARK_ACCENT = 0xFFFF2D8A.toInt()

    // v2.0 neon family: pink, rose, magenta, coral, violet, amber, mint, sky.
    val presetAccents = intArrayOf(
        0xFFFF2D8A.toInt(), // neon pink
        0xFFFF5CA8.toInt(), // hot pink
        0xFFFF7AB8.toInt(), // rose pink
        0xFFE91E63.toInt(), // deep pink
        0xFFC2185B.toInt(), // cherry
        0xFFD946EF.toInt(), // magenta
        0xFFFF4D6D.toInt(), // coral
        0xFFFF8FB3.toInt()  // blush
    )

    fun defaults(dark: Boolean): Design = Design(
        accent = if (dark) DARK_ACCENT else LIGHT_ACCENT,
        bgShift = 0,
        radiusDp = 22,
        depth = 2,
        textStep = 1,
        preset = ThemePresets.NEON
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(dark: Boolean, name: String) = (if (dark) "dark_" else "light_") + name

    fun get(context: Context, dark: Boolean): Design {
        val p = prefs(context)
        val d = defaults(dark)
        return Design(
            accent = p.getInt(key(dark, "accent"), d.accent),
            bgShift = p.getInt(key(dark, "bg_shift"), d.bgShift).coerceIn(-100, 100),
            radiusDp = p.getInt(key(dark, "radius"), d.radiusDp).coerceIn(8, 32),
            depth = p.getInt(key(dark, "depth"), d.depth).coerceIn(1, 3),
            textStep = p.getInt(key(dark, "text"), d.textStep).coerceIn(0, 2),
            preset = p.getString(key(dark, "preset"), d.preset) ?: d.preset
        )
    }

    fun save(context: Context, dark: Boolean, design: Design) {
        prefs(context).edit()
            .putInt(key(dark, "accent"), design.accent)
            .putInt(key(dark, "bg_shift"), design.bgShift.coerceIn(-100, 100))
            .putInt(key(dark, "radius"), design.radiusDp.coerceIn(8, 32))
            .putInt(key(dark, "depth"), design.depth.coerceIn(1, 3))
            .putInt(key(dark, "text"), design.textStep.coerceIn(0, 2))
            .putString(key(dark, "preset"), design.preset)
            .apply()
    }

    fun reset(context: Context, dark: Boolean): Design {
        val d = defaults(dark)
        save(context, dark, d)
        return d
    }

    /** Accent for a custom hue, keeping a comfortable saturation for each mode. */
    fun accentFromHue(hue: Float, dark: Boolean): Int {
        val s = if (dark) 0.55f else 0.68f
        val v = if (dark) 0.96f else 0.82f
        return Color.HSVToColor(floatArrayOf(hue.coerceIn(0f, 359f), s, v))
    }

    fun hueOf(accent: Int): Float {
        val hsv = FloatArray(3)
        Color.colorToHSV(accent, hsv)
        return hsv[0]
    }

    /** Applies a theme preset to both Light and Dark designs and keeps the user's shape. */
    fun applyPreset(context: Context, presetId: String) {
        for (dark in booleanArrayOf(true, false)) {
            val old = get(context, dark)
            val fresh = old.copy(
                preset = presetId,
                accent = ThemePresets.accent(presetId, dark),
                bgShift = 0
            )
            save(context, dark, fresh)
        }
    }
}
