package com.masud.musicplayer

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.util.StateSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView

/**
 * Claymorphism theme engine driven by the user's Design Studio values plus an optional
 * runtime accent taken from the current album cover.
 *
 * v1.9 makes the clay system much stronger: a live layered backdrop on every screen, real
 * clay cards (dark bottom shadow + light top rim + gradient body + inner gloss), gradient
 * pill buttons in primary / secondary / icon styles with press states, a hero play button
 * with rings and glow, and clay seek bars.
 */
object ThemeManager {
    private const val PREFS = "appearance"
    private const val KEY_DARK = "dark"

    /** Accent extracted from the current album cover when that option is on. */
    @Volatile
    var albumAccent: Int? = null
        private set

    fun setAlbumAccent(color: Int?) {
        albumAccent = color
    }

    class Palette(
        val dark: Boolean,
        val bgTop: Int, val bgBottom: Int,
        val cardTop: Int, val cardBottom: Int,
        val cardStroke: Int,
        val raisedTop: Int, val raisedBottom: Int,
        val textPrimary: Int, val textSecondary: Int, val textMuted: Int,
        val accent: Int, val accentDeep: Int, val accentSoft: Int,
        val accent2: Int, val accent3: Int, val accent4: Int,
        val iconSecondary: Int,
        val ripple: Int,
        val inputBg: Int,
        val vinylTop: Int, val vinylBottom: Int, val vinylRing: Int,
        val lightBars: Boolean,
        val radiusDp: Float,
        val elevation: Float,
        val textScale: Float,
        val highlight: Int,
        val shadow: Int,
        val glow: Int
    )

    fun isDark(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_DARK, true)

    fun setDark(context: Context, dark: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DARK, dark).apply()
    }

    /** Saved design, with the runtime album accent applied when that option is on. */
    fun design(context: Context): Design {
        val base = DesignStore.get(context, isDark(context))
        val art = albumAccent
        if (art != null && UserData.optBool(context, UserData.OPT_DYNAMIC_ACCENT, true)) {
            return base.copy(accent = art)
        }
        return base
    }

    fun palette(context: Context): Palette = paletteFor(design(context), isDark(context))

    /** Builds a palette from explicit design values; used by the live preview too. */
    fun paletteFor(design: Design, dark: Boolean): Palette {
        val accent = design.accent
        val shift = (design.bgShift / 100f * 18f).toInt()
        val preset = ThemePresets.find(design.preset).id
        // v2.6 colour family: accent (cover / preset), purple-blue partner, cool partner, gold.
        val hsv = FloatArray(3)
        Color.colorToHSV(accent, hsv)
        val mutedAccent = hsv[1] < 0.28f
        val partnerVal = if (dark) 0.96f else 0.80f
        val partnerSat = if (dark) 0.78f else 0.74f
        val goldVal = if (dark) 1.0f else 0.86f
        val accent2: Int
        val accent3: Int
        var accent4: Int
        if (mutedAccent) {
            accent2 = Color.HSVToColor(floatArrayOf(262f, partnerSat, partnerVal))
            accent3 = Color.HSVToColor(floatArrayOf(199f, partnerSat, partnerVal))
            accent4 = Color.HSVToColor(floatArrayOf(40f, 0.84f, goldVal))
        } else {
            accent2 = Color.HSVToColor(floatArrayOf((hsv[0] - 52f + 360f) % 360f, partnerSat, partnerVal))
            accent3 = Color.HSVToColor(floatArrayOf((hsv[0] - 105f + 360f) % 360f, partnerSat, partnerVal))
            accent4 = Color.HSVToColor(floatArrayOf(42f, 0.84f, goldVal))
        }
        val textScale = when (design.textStep) {
            0 -> 0.88f
            2 -> 1.15f
            else -> 1f
        }
        val elevation = when (design.depth) {
            1 -> 2.5f
            3 -> 9f
            else -> 5.5f
        }
        if (dark) {
            // v2.4 colour boost: each theme preset has its own deep gradient base.
            var baseTop = rgb(8, 6, 12)
            var baseBottom = rgb(22, 10, 18)
            var cardBaseTop = rgb(32, 18, 30)
            var cardBaseBottom = rgb(15, 9, 16)
            var raisedBaseTop = rgb(46, 24, 40)
            var raisedBaseBottom = rgb(24, 14, 22)
            var inputBase = rgb(30, 18, 28)
            var vinylBaseTop = rgb(46, 28, 42)
            var vinylBaseBottom = rgb(8, 6, 10)
            var secondary = rgb(232, 207, 221)
            var muted = rgb(179, 150, 168)
            var iconSecondary = rgb(214, 176, 200)
            when (preset) {
                ThemePresets.SUNSET -> {
                    baseTop = rgb(24, 10, 16); baseBottom = rgb(46, 16, 20)
                    cardBaseTop = rgb(50, 22, 28); cardBaseBottom = rgb(24, 12, 17)
                    raisedBaseTop = rgb(64, 30, 32); raisedBaseBottom = rgb(34, 17, 21)
                    inputBase = rgb(48, 22, 26); vinylBaseTop = rgb(62, 32, 34); vinylBaseBottom = rgb(12, 7, 9)
                    secondary = rgb(246, 216, 200); muted = rgb(198, 160, 148); iconSecondary = rgb(236, 186, 160)
                }
                ThemePresets.OCEAN -> {
                    baseTop = rgb(4, 15, 27); baseBottom = rgb(5, 34, 45)
                    cardBaseTop = rgb(12, 34, 48); cardBaseBottom = rgb(7, 20, 30)
                    raisedBaseTop = rgb(18, 52, 66); raisedBaseBottom = rgb(10, 28, 38)
                    inputBase = rgb(12, 34, 46); vinylBaseTop = rgb(20, 54, 68); vinylBaseBottom = rgb(4, 10, 16)
                    secondary = rgb(200, 232, 240); muted = rgb(150, 188, 200); iconSecondary = rgb(172, 216, 228)
                }
                ThemePresets.MONO -> {
                    baseTop = rgb(10, 10, 13); baseBottom = rgb(24, 24, 30)
                    cardBaseTop = rgb(32, 32, 40); cardBaseBottom = rgb(16, 16, 21)
                    raisedBaseTop = rgb(52, 52, 62); raisedBaseBottom = rgb(26, 26, 33)
                    inputBase = rgb(30, 30, 38); vinylBaseTop = rgb(48, 48, 58); vinylBaseBottom = rgb(10, 10, 14)
                    secondary = rgb(224, 224, 232); muted = rgb(170, 170, 182); iconSecondary = rgb(202, 202, 214)
                }
                ThemePresets.GALAXY -> {
                    baseTop = rgb(12, 8, 30); baseBottom = rgb(30, 16, 62)
                    cardBaseTop = rgb(34, 24, 64); cardBaseBottom = rgb(17, 11, 34)
                    raisedBaseTop = rgb(50, 36, 86); raisedBaseBottom = rgb(26, 17, 48)
                    inputBase = rgb(32, 22, 58); vinylBaseTop = rgb(48, 36, 82); vinylBaseBottom = rgb(9, 6, 20)
                    secondary = rgb(220, 212, 255); muted = rgb(170, 160, 214); iconSecondary = rgb(196, 180, 250)
                }
                ThemePresets.FOREST -> {
                    baseTop = rgb(5, 20, 16); baseBottom = rgb(10, 42, 32)
                    cardBaseTop = rgb(16, 46, 38); cardBaseBottom = rgb(8, 24, 19)
                    raisedBaseTop = rgb(24, 64, 52); raisedBaseBottom = rgb(12, 34, 27)
                    inputBase = rgb(14, 42, 34); vinylBaseTop = rgb(24, 62, 52); vinylBaseBottom = rgb(4, 14, 11)
                    secondary = rgb(204, 240, 226); muted = rgb(148, 190, 172); iconSecondary = rgb(168, 224, 200)
                }
                ThemePresets.CANDY -> {
                    baseTop = rgb(22, 8, 18); baseBottom = rgb(48, 16, 34)
                    cardBaseTop = rgb(50, 22, 38); cardBaseBottom = rgb(24, 11, 19)
                    raisedBaseTop = rgb(66, 30, 50); raisedBaseBottom = rgb(34, 16, 26)
                    inputBase = rgb(46, 20, 34); vinylBaseTop = rgb(60, 30, 46); vinylBaseBottom = rgb(12, 6, 10)
                    secondary = rgb(252, 214, 232); muted = rgb(206, 158, 180); iconSecondary = rgb(244, 180, 208)
                }
                ThemePresets.GOLD -> {
                    baseTop = rgb(20, 13, 6); baseBottom = rgb(42, 28, 10)
                    cardBaseTop = rgb(46, 34, 16); cardBaseBottom = rgb(22, 15, 8)
                    raisedBaseTop = rgb(62, 46, 22); raisedBaseBottom = rgb(32, 22, 11)
                    inputBase = rgb(42, 30, 14); vinylBaseTop = rgb(58, 44, 22); vinylBaseBottom = rgb(12, 8, 4)
                    secondary = rgb(248, 228, 190); muted = rgb(200, 172, 124); iconSecondary = rgb(238, 204, 140)
                }
                // v4.0.0 premium presets
                ThemePresets.CRIMSON -> {
                    baseTop = rgb(26, 6, 12); baseBottom = rgb(58, 10, 20)
                    cardBaseTop = rgb(58, 16, 26); cardBaseBottom = rgb(28, 8, 13)
                    raisedBaseTop = rgb(76, 22, 34); raisedBaseBottom = rgb(38, 11, 18)
                    inputBase = rgb(54, 16, 24); vinylBaseTop = rgb(68, 24, 34); vinylBaseBottom = rgb(12, 4, 6)
                    secondary = rgb(250, 214, 219); muted = rgb(206, 150, 158); iconSecondary = rgb(244, 168, 176)
                }
                ThemePresets.ROSE -> {
                    baseTop = rgb(26, 14, 18); baseBottom = rgb(54, 28, 36)
                    cardBaseTop = rgb(56, 32, 40); cardBaseBottom = rgb(28, 15, 20)
                    raisedBaseTop = rgb(74, 44, 54); raisedBaseBottom = rgb(38, 20, 26)
                    inputBase = rgb(52, 30, 38); vinylBaseTop = rgb(66, 40, 48); vinylBaseBottom = rgb(12, 6, 8)
                    secondary = rgb(250, 226, 230); muted = rgb(206, 166, 174); iconSecondary = rgb(246, 186, 196)
                }
                ThemePresets.LIME -> {
                    baseTop = rgb(10, 18, 6); baseBottom = rgb(24, 40, 10)
                    cardBaseTop = rgb(28, 44, 14); cardBaseBottom = rgb(14, 22, 8)
                    raisedBaseTop = rgb(40, 62, 20); raisedBaseBottom = rgb(20, 32, 11)
                    inputBase = rgb(26, 40, 12); vinylBaseTop = rgb(38, 58, 20); vinylBaseBottom = rgb(6, 10, 3)
                    secondary = rgb(226, 244, 200); muted = rgb(168, 194, 138); iconSecondary = rgb(190, 232, 130)
                }
                ThemePresets.COBALT -> {
                    baseTop = rgb(6, 10, 28); baseBottom = rgb(12, 26, 66)
                    cardBaseTop = rgb(18, 32, 68); cardBaseBottom = rgb(9, 16, 36)
                    raisedBaseTop = rgb(28, 48, 92); raisedBaseBottom = rgb(14, 24, 50)
                    inputBase = rgb(16, 30, 62); vinylBaseTop = rgb(26, 46, 88); vinylBaseBottom = rgb(5, 8, 20)
                    secondary = rgb(208, 222, 252); muted = rgb(148, 168, 212); iconSecondary = rgb(168, 192, 250)
                }
            }
            val bgTop = shiftColor(baseTop, shift)
            val bgBottom = shiftColor(baseBottom, shift / 2)
            val cardTop = withAlpha(shiftColor(cardBaseTop, shift / 2), 0.92f)
            val cardBottom = withAlpha(shiftColor(cardBaseBottom, shift / 3), 0.88f)
            return Palette(
                dark = true,
                bgTop = bgTop, bgBottom = bgBottom,
                cardTop = cardTop, cardBottom = cardBottom,
                cardStroke = withAlpha(blend(accent, lighten(cardBaseTop, 0.30f), 0.55f), 0.62f),
                raisedTop = shiftColor(raisedBaseTop, shift / 2),
                raisedBottom = shiftColor(raisedBaseBottom, shift / 3),
                textPrimary = rgb(255, 255, 255), textSecondary = secondary, textMuted = muted,
                accent = accent,
                accentDeep = blend(accent, Color.BLACK, 0.45f),
                accentSoft = blend(accent, bgTop, 0.72f),
                accent2 = accent2, accent3 = accent3, accent4 = accent4,
                iconSecondary = iconSecondary,
                ripple = withAlpha(accent, 0.32f),
                inputBg = withAlpha(shiftColor(inputBase, shift / 2), 0.88f),
                vinylTop = shiftColor(vinylBaseTop, shift / 2),
                vinylBottom = vinylBaseBottom,
                vinylRing = withAlpha(accent, 0.82f),
                lightBars = false,
                radiusDp = design.radiusDp.toFloat(),
                elevation = elevation,
                textScale = textScale,
                highlight = withAlpha(lighten(withAlpha(cardTop, 1f), 0.50f), 0.34f),
                shadow = withAlpha(Color.BLACK, 0.72f),
                glow = withAlpha(accent, 0.66f)
            )
        } else {
            // Light mode: bright, clean and readable for every preset.
            var baseTop = rgb(255, 248, 252)
            var baseBottom = rgb(251, 228, 240)
            var cardBaseBottom = rgb(250, 232, 242)
            var raisedBaseBottom = rgb(248, 230, 240)
            var inputBase = rgb(252, 240, 247)
            var vinylBaseTop = rgb(255, 245, 250)
            var vinylBaseBottom = rgb(236, 214, 226)
            var primary = rgb(42, 15, 28)
            var secondary = rgb(110, 74, 92)
            var muted = rgb(154, 122, 138)
            var iconSecondary = rgb(154, 122, 138)
            var strokeBase = rgb(244, 184, 210)
            when (preset) {
                ThemePresets.SUNSET -> {
                    baseTop = rgb(255, 246, 238); baseBottom = rgb(255, 220, 204)
                    cardBaseBottom = rgb(255, 236, 224); raisedBaseBottom = rgb(255, 238, 226)
                    inputBase = rgb(255, 242, 232); vinylBaseTop = rgb(255, 248, 242); vinylBaseBottom = rgb(246, 222, 208)
                    primary = rgb(48, 20, 12); secondary = rgb(120, 74, 56); muted = rgb(160, 116, 98)
                    iconSecondary = rgb(160, 116, 98); strokeBase = rgb(255, 190, 160)
                }
                ThemePresets.OCEAN -> {
                    baseTop = rgb(238, 250, 255); baseBottom = rgb(202, 238, 252)
                    cardBaseBottom = rgb(228, 246, 255); raisedBaseBottom = rgb(232, 248, 255)
                    inputBase = rgb(234, 249, 255); vinylBaseTop = rgb(244, 252, 255); vinylBaseBottom = rgb(210, 236, 248)
                    primary = rgb(10, 34, 48); secondary = rgb(52, 96, 116); muted = rgb(100, 140, 160)
                    iconSecondary = rgb(100, 140, 160); strokeBase = rgb(160, 214, 236)
                }
                ThemePresets.MONO -> {
                    baseTop = rgb(250, 250, 252); baseBottom = rgb(232, 232, 238)
                    cardBaseBottom = rgb(240, 240, 244); raisedBaseBottom = rgb(244, 244, 247)
                    inputBase = rgb(242, 242, 246); vinylBaseTop = rgb(250, 250, 252); vinylBaseBottom = rgb(226, 226, 232)
                    primary = rgb(24, 24, 28); secondary = rgb(86, 86, 96); muted = rgb(132, 132, 144)
                    iconSecondary = rgb(132, 132, 144); strokeBase = rgb(200, 200, 210)
                }
                ThemePresets.GALAXY -> {
                    baseTop = rgb(246, 242, 255); baseBottom = rgb(220, 208, 250)
                    cardBaseBottom = rgb(236, 228, 252); raisedBaseBottom = rgb(240, 232, 254)
                    inputBase = rgb(242, 236, 254); vinylBaseTop = rgb(250, 246, 255); vinylBaseBottom = rgb(228, 216, 248)
                    primary = rgb(26, 14, 54); secondary = rgb(78, 62, 128); muted = rgb(120, 104, 166)
                    iconSecondary = rgb(120, 104, 166); strokeBase = rgb(186, 168, 240)
                }
                ThemePresets.FOREST -> {
                    baseTop = rgb(240, 255, 248); baseBottom = rgb(200, 244, 226)
                    cardBaseBottom = rgb(226, 250, 240); raisedBaseBottom = rgb(230, 252, 244)
                    inputBase = rgb(232, 252, 242); vinylBaseTop = rgb(246, 255, 250); vinylBaseBottom = rgb(208, 240, 226)
                    primary = rgb(8, 40, 30); secondary = rgb(40, 104, 82); muted = rgb(84, 140, 120)
                    iconSecondary = rgb(84, 140, 120); strokeBase = rgb(140, 220, 190)
                }
                ThemePresets.CANDY -> {
                    baseTop = rgb(255, 244, 250); baseBottom = rgb(255, 212, 232)
                    cardBaseBottom = rgb(255, 230, 242); raisedBaseBottom = rgb(255, 234, 244)
                    inputBase = rgb(255, 238, 246); vinylBaseTop = rgb(255, 246, 251); vinylBaseBottom = rgb(248, 220, 234)
                    primary = rgb(54, 12, 32); secondary = rgb(132, 60, 92); muted = rgb(170, 104, 132)
                    iconSecondary = rgb(170, 104, 132); strokeBase = rgb(250, 170, 210)
                }
                ThemePresets.GOLD -> {
                    baseTop = rgb(255, 250, 238); baseBottom = rgb(255, 232, 190)
                    cardBaseBottom = rgb(255, 242, 214); raisedBaseBottom = rgb(255, 244, 220)
                    inputBase = rgb(255, 246, 226); vinylBaseTop = rgb(255, 252, 242); vinylBaseBottom = rgb(248, 228, 194)
                    primary = rgb(48, 30, 8); secondary = rgb(122, 88, 32); muted = rgb(160, 126, 70)
                    iconSecondary = rgb(160, 126, 70); strokeBase = rgb(242, 204, 140)
                }
                // v4.0.0 premium presets (light mode)
                ThemePresets.CRIMSON -> {
                    baseTop = rgb(255, 244, 246); baseBottom = rgb(255, 206, 214)
                    cardBaseBottom = rgb(255, 226, 232); raisedBaseBottom = rgb(255, 230, 236)
                    inputBase = rgb(255, 236, 240); vinylBaseTop = rgb(255, 246, 248); vinylBaseBottom = rgb(248, 214, 220)
                    primary = rgb(52, 10, 18); secondary = rgb(124, 56, 68); muted = rgb(164, 104, 116)
                    iconSecondary = rgb(164, 104, 116); strokeBase = rgb(255, 170, 182)
                }
                ThemePresets.ROSE -> {
                    baseTop = rgb(255, 246, 248); baseBottom = rgb(255, 222, 228)
                    cardBaseBottom = rgb(255, 232, 236); raisedBaseBottom = rgb(255, 236, 240)
                    inputBase = rgb(255, 240, 243); vinylBaseTop = rgb(255, 248, 250); vinylBaseBottom = rgb(246, 220, 226)
                    primary = rgb(50, 20, 28); secondary = rgb(124, 72, 84); muted = rgb(164, 116, 126)
                    iconSecondary = rgb(164, 116, 126); strokeBase = rgb(250, 186, 196)
                }
                ThemePresets.LIME -> {
                    baseTop = rgb(248, 255, 238); baseBottom = rgb(224, 244, 196)
                    cardBaseBottom = rgb(236, 250, 214); raisedBaseBottom = rgb(240, 252, 220)
                    inputBase = rgb(240, 252, 222); vinylBaseTop = rgb(250, 255, 242); vinylBaseBottom = rgb(224, 242, 200)
                    primary = rgb(24, 40, 8); secondary = rgb(72, 100, 40); muted = rgb(114, 140, 84)
                    iconSecondary = rgb(114, 140, 84); strokeBase = rgb(180, 220, 130)
                }
                ThemePresets.COBALT -> {
                    baseTop = rgb(240, 246, 255); baseBottom = rgb(204, 220, 252)
                    cardBaseBottom = rgb(226, 236, 255); raisedBaseBottom = rgb(230, 240, 255)
                    inputBase = rgb(234, 242, 255); vinylBaseTop = rgb(246, 250, 255); vinylBaseBottom = rgb(210, 224, 248)
                    primary = rgb(12, 26, 60); secondary = rgb(54, 78, 132); muted = rgb(100, 124, 170)
                    iconSecondary = rgb(100, 124, 170); strokeBase = rgb(160, 186, 240)
                }
            }
            val bgTop = shiftColor(baseTop, shift)
            val bgBottom = shiftColor(baseBottom, shift / 2)
            val cardTop = shiftColor(rgb(255, 255, 255), shift / 3)
            val cardBottom = shiftColor(cardBaseBottom, shift / 2)
            return Palette(
                dark = false,
                bgTop = bgTop, bgBottom = bgBottom,
                cardTop = cardTop, cardBottom = cardBottom,
                cardStroke = blend(shiftColor(strokeBase, shift / 3), accent, 0.35f),
                raisedTop = shiftColor(rgb(255, 255, 255), shift / 3),
                raisedBottom = shiftColor(raisedBaseBottom, shift / 2),
                textPrimary = primary, textSecondary = secondary, textMuted = muted,
                accent = accent,
                accentDeep = blend(accent, Color.BLACK, 0.40f),
                accentSoft = blend(accent, bgTop, 0.78f),
                accent2 = accent2, accent3 = accent3, accent4 = accent4,
                iconSecondary = iconSecondary,
                ripple = withAlpha(accent, 0.22f),
                inputBg = shiftColor(inputBase, shift / 2),
                vinylTop = shiftColor(vinylBaseTop, shift / 2),
                vinylBottom = shiftColor(vinylBaseBottom, shift / 2),
                vinylRing = blend(accent, rgb(250, 230, 240), 0.35f),
                lightBars = true,
                radiusDp = design.radiusDp.toFloat(),
                elevation = elevation,
                textScale = textScale,
                highlight = withAlpha(Color.WHITE, 0.90f),
                shadow = withAlpha(blend(accent, Color.BLACK, 0.55f), 0.28f),
                glow = withAlpha(accent, 0.45f)
            )
        }
    }

    /** Blends every colour of two palettes; used for the smooth accent change. */
    fun mixPalette(a: Palette, b: Palette, t: Float): Palette {
        val f = t.coerceIn(0f, 1f)
        return Palette(
            dark = if (f < 0.5f) a.dark else b.dark,
            bgTop = blend(a.bgTop, b.bgTop, f), bgBottom = blend(a.bgBottom, b.bgBottom, f),
            cardTop = blend(a.cardTop, b.cardTop, f), cardBottom = blend(a.cardBottom, b.cardBottom, f),
            cardStroke = blend(a.cardStroke, b.cardStroke, f),
            raisedTop = blend(a.raisedTop, b.raisedTop, f), raisedBottom = blend(a.raisedBottom, b.raisedBottom, f),
            textPrimary = blend(a.textPrimary, b.textPrimary, f), textSecondary = blend(a.textSecondary, b.textSecondary, f),
            textMuted = blend(a.textMuted, b.textMuted, f),
            accent = blend(a.accent, b.accent, f), accentDeep = blend(a.accentDeep, b.accentDeep, f),
            accentSoft = blend(a.accentSoft, b.accentSoft, f),
            accent2 = blend(a.accent2, b.accent2, f), accent3 = blend(a.accent3, b.accent3, f),
            accent4 = blend(a.accent4, b.accent4, f),
            iconSecondary = blend(a.iconSecondary, b.iconSecondary, f),
            ripple = blend(a.ripple, b.ripple, f), inputBg = blend(a.inputBg, b.inputBg, f),
            vinylTop = blend(a.vinylTop, b.vinylTop, f), vinylBottom = blend(a.vinylBottom, b.vinylBottom, f),
            vinylRing = blend(a.vinylRing, b.vinylRing, f),
            lightBars = b.lightBars,
            radiusDp = b.radiusDp, elevation = a.elevation + (b.elevation - a.elevation) * f, textScale = a.textScale + (b.textScale - a.textScale) * f,
            highlight = blend(a.highlight, b.highlight, f), shadow = blend(a.shadow, b.shadow, f), glow = blend(a.glow, b.glow, f)
        )
    }

    /**
     * Gives every activity the matching clay dialog theme before its content is created, so
     * framework AlertDialogs inherit rounded clay panels and readable colours in light and
     * dark mode without changing any dialog call site.
     */
    fun applyActivityTheme(activity: Activity) {
        try {
            activity.setTheme(
                if (isDark(activity)) R.style.Theme_MusicPlayer_DialogDark else R.style.Theme_MusicPlayer_DialogLight
            )
        } catch (_: Throwable) {
        }
    }

    /** Applies the saved design to the window chrome and every styled view under [root]. */
    fun apply(activity: Activity, root: View = activity.window.decorView) {
        val design = design(activity)
        val dark = isDark(activity)
        val p = paletteFor(design, dark)
        val decor = activity.window.decorView
        val firstApply = root.getTag(R.id.tag_theme_version) == null
        UserData.refreshEffects(activity)
        val lowPower = UserData.effectsOff(activity)
        if (root === decor) {
            val first = firstApply
            applyBackdrop(decor, p, animate = !first, lowPower = lowPower)
        } else {
            // A screen root was passed (fragment or Design Studio). Keep the live window
            // backdrop in sync and repaint the whole window tree as well.
            applyBackdrop(decor, p, animate = true, lowPower = lowPower)
        }
        paint(root, p)
        if (root !== decor) paint(decor, p)
        applySystemBars(activity.window, p)
        root.setTag(R.id.tag_theme_version, tagOf(design, dark))
        // Subtle fade + rise when a screen opens for the first time.
        if (root === decor && firstApply && !activity.isFinishing) {
            val content = activity.findViewById<View>(android.R.id.content)
            content.post { if (!activity.isFinishing) ClayMotion.pageTransition(content) }
        }
    }

    /** Repaints only when the design, mode or runtime accent actually changed. */
    fun applyIfChanged(activity: Activity, root: View = activity.window.decorView): Boolean {
        val design = design(activity)
        val dark = isDark(activity)
        val tag = tagOf(design, dark)
        if (root.getTag(R.id.tag_theme_version) == tag) return false
        apply(activity, root)
        return true
    }

    private fun tagOf(design: Design, dark: Boolean): Int {
        var h = design.hashCode()
        h = 31 * h + if (dark) 7 else 3
        return h
    }

    /** Paints any view tree with explicit design values; used for the live preview card. */
    fun paintWith(root: View, design: Design, dark: Boolean) {
        paint(root, paletteFor(design, dark))
    }

    private fun applySystemBars(window: Window, p: Palette) {
        window.statusBarColor = p.bgTop
        window.navigationBarColor = p.bgBottom
        @Suppress("DEPRECATION")
        run {
            var flags = 0
            if (p.lightBars && Build.VERSION.SDK_INT >= 23) {
                flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            }
            if (p.lightBars && Build.VERSION.SDK_INT >= 26) {
                flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
            window.decorView.systemUiVisibility = flags
        }
    }

    /** Installs (or updates) the live layered backdrop on the window's decor view. */
    private fun applyBackdrop(root: View, p: Palette, animate: Boolean, lowPower: Boolean) {
        val density = root.resources.displayMetrics.density
        val existing = root.getTag(R.id.tag_theme_bg_drawable) as? ClayBackdropDrawable
        if (existing != null) {
            existing.setDensity(density)
            existing.setLowPower(lowPower)
            existing.setPalette(p, animate)
        } else {
            val d = ClayBackdropDrawable()
            d.setDensity(density)
            d.setLowPower(lowPower)
            d.setPalette(p, false)
            root.background = d
            root.setTag(R.id.tag_theme_bg_drawable, d)
        }
        root.setTag(R.id.tag_theme_bg, intArrayOf(p.bgTop, p.bgBottom))
    }

    private var DISPLAY_DENSITY: Float = 1f

    private fun dp(density: Float, value: Float): Int = (density * value).toInt().coerceAtLeast(1)

    /**
     * Layered clay surface:
     *   layer 0: dark soft shadow below the body
     *   layer 1: light rim above the body (top-left light)
     *   layer 2/3: optional accent glow rings around the body
     *   body:    3-stop gradient with a bright inner stroke
     *   gloss:   faint top highlight for a rounded clay feel
     */
    fun claySurface(
        p: Palette,
        radiusPx: Float,
        top: Int,
        bottom: Int,
        shadowAlpha: Float = 0.62f,
        glow: Boolean = false,
        oval: Boolean = false,
        strokeColor: Int = p.highlight,
        glowColor: Int = p.accent
    ): Drawable {
        val d = radiusPx.coerceAtLeast(1f)
        val dpi = DISPLAY_DENSITY
        val elev = p.elevation.coerceIn(1.5f, 10f)
        val depthY = ((0.9f + elev * 0.46f) * dpi).coerceIn(1.5f * dpi, 7.5f * dpi)
        val rimY = ((0.7f + elev * 0.30f) * dpi).coerceIn(1f * dpi, 4.5f * dpi)
        val shape = if (oval) GradientDrawable.OVAL else GradientDrawable.RECTANGLE

        val dark = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(withAlpha(p.shadow, shadowAlpha * 0.75f), withAlpha(p.shadow, shadowAlpha))
        ).apply {
            this.shape = shape
            cornerRadius = d
        }
        val rimColor = if (p.dark) lighten(top, 0.58f) else Color.WHITE
        val rim = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(withAlpha(rimColor, if (p.dark) 0.42f else 0.92f), withAlpha(rimColor, if (p.dark) 0.05f else 0.15f))
        ).apply {
            this.shape = shape
            cornerRadius = d
        }
        val body = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(top, blend(top, bottom, 0.52f), bottom)
        ).apply {
            this.shape = shape
            cornerRadius = d
            setStroke(maxOf(1, (1.5f * dpi).toInt()), strokeColor)
        }
        val gloss = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(withAlpha(Color.WHITE, if (p.dark) 0.085f else 0.34f), withAlpha(Color.WHITE, 0f))
        ).apply {
            this.shape = shape
            cornerRadius = d
        }

        val layers = ArrayList<Drawable>(6)
        val hasGlow = glow && !oval
        if (hasGlow) {
            layers.add(GradientDrawable().apply {
                this.shape = shape; cornerRadius = d + 6f * dpi; setColor(Color.TRANSPARENT)
                setStroke((6f * dpi).toInt(), withAlpha(glowColor, 0.12f))
            })
            layers.add(GradientDrawable().apply {
                this.shape = shape; cornerRadius = d + 2f * dpi; setColor(Color.TRANSPARENT)
                setStroke((3f * dpi).toInt(), withAlpha(glowColor, 0.24f))
            })
        }
        layers.add(dark)   // shadow
        layers.add(rim)    // top light
        layers.add(body)   // clay body
        layers.add(gloss)  // inner gloss
        val ld = LayerDrawable(layers.toTypedArray())
        val bodyTop = rimY.toInt()
        val bodyBottom = depthY.toInt()
        var i = 0
        if (hasGlow) {
            ld.setLayerInset(i++, 0, maxOf(0, bodyTop - (2f * dpi).toInt()), 0, maxOf(0, bodyBottom - (2f * dpi).toInt()))
            ld.setLayerInset(i++, 0, maxOf(0, bodyTop - (2f * dpi).toInt()), 0, maxOf(0, bodyBottom - (2f * dpi).toInt()))
        }
        ld.setLayerInset(i++, 0, bodyTop, 0, 0)
        ld.setLayerInset(i++, 0, 0, 0, bodyTop / 2)
        ld.setLayerInset(i++, 0, bodyTop, 0, bodyBottom)
        ld.setLayerInset(i++, 0, bodyTop, 0, bodyBottom)
        return ld
    }

    private fun ripple(p: Palette, content: Drawable): Drawable =
        RippleDrawable(ColorStateList.valueOf(p.ripple), content, null)

    // ---------------------------------------------------------------- public drawable factories

    /** Clay card background using the current palette (for programmatic screens). */
    fun clayCardDrawable(context: Context, radiusDp: Float = palette(context).radiusDp): Drawable {
        val p = palette(context)
        DISPLAY_DENSITY = context.resources.displayMetrics.density
        return claySurface(p, radiusDp * DISPLAY_DENSITY, p.cardTop, p.cardBottom)
    }

    /** Plain (not clickable) clay card background. */
    fun clayPanelDrawable(context: Context, radiusDp: Float = palette(context).radiusDp): Drawable {
        val p = palette(context)
        DISPLAY_DENSITY = context.resources.displayMetrics.density
        return claySurface(p, radiusDp * DISPLAY_DENSITY, p.cardTop, p.cardBottom)
    }

    /** Primary (accent) or secondary (raised clay) pill button with a real pressed state. */
    fun clayButtonDrawable(context: Context, primary: Boolean = true): Drawable {
        val p = palette(context)
        DISPLAY_DENSITY = context.resources.displayMetrics.density
        val r = 999f * DISPLAY_DENSITY
        val top = if (primary) {
            if (p.dark) blend(lighten(p.accent, 0.24f), p.accent2, 0.26f)
            else blend(p.accent, p.accent2, 0.28f)
        } else p.raisedTop
        val midTop = if (primary) blend(p.accent, p.accentDeep, 0.30f) else blend(p.raisedTop, p.raisedBottom, 0.35f)
        val bottom = if (primary) blend(p.accentDeep, p.accent3, 0.28f) else p.raisedBottom
        val normal = claySurface(p, r, top, bottom, shadowAlpha = if (primary) 0.58f else 0.48f, glow = primary,
            strokeColor = if (primary) withAlpha(Color.WHITE, 0.50f) else p.highlight, glowColor = if (primary) p.accent2 else p.accent)
        val pressed = claySurface(p, r, mixTo(bottom, midTop), bottom, shadowAlpha = 0.22f, glow = false)
        val sl = StateListDrawable()
        sl.addState(intArrayOf(android.R.attr.state_pressed, android.R.attr.state_enabled), ripple(p, pressed))
        sl.addState(intArrayOf(android.R.attr.state_enabled), ripple(p, normal))
        sl.addState(StateSet.WILD_CARD, normal)
        return sl
    }

    private fun mixTo(a: Int, b: Int): Int = blend(a, b, 0.55f)

    /** Glowing neon pink pill used behind the active bottom navigation tab. */
    fun navPillDrawable(context: Context): Drawable {
        val p = palette(context)
        val d = context.resources.displayMetrics.density
        val body = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(lighten(p.accent, 0.18f), p.accent2, p.accent3)
        ).apply {
            cornerRadius = 20f * d
            setStroke(dp(d, 1.2f), withAlpha(Color.WHITE, 0.50f))
        }
        return ripple(p, body)
    }

    /** Round clay icon button, now a glossy 3D sphere. */
    fun clayIconDrawable(context: Context): Drawable {
        val p = palette(context)
        DISPLAY_DENSITY = context.resources.displayMetrics.density
        val topBody = blend(p.raisedTop, p.accent2, 0.24f)
        val sphere = SphereDrawable(lighten(topBody, 0.60f), blend(p.raisedTop, p.accent, 0.16f), p.raisedBottom)
        return ripple(p, sphere)
    }

    /** Hero round play button: glossy 3D sphere with a real pressed state. */
    fun clayHeroDrawable(context: Context): Drawable {
        val p = palette(context)
        DISPLAY_DENSITY = context.resources.displayMetrics.density
        val normal = SphereDrawable(lighten(p.accent, 0.62f), p.accent, p.accentDeep)
        val pressed = SphereDrawable(
            lighten(p.accent, 0.36f), blend(p.accent, p.accentDeep, 0.5f), p.accentDeep
        )
        val sl = StateListDrawable()
        sl.addState(intArrayOf(android.R.attr.state_pressed), ripple(p, pressed))
        sl.addState(StateSet.WILD_CARD, ripple(p, normal))
        return sl
    }

    /** Chip / pill toggle background; [active] fills it with a soft accent gradient. */
    fun clayChipDrawable(context: Context, active: Boolean): Drawable {
        val p = palette(context)
        DISPLAY_DENSITY = context.resources.displayMetrics.density
        val r = 999f * DISPLAY_DENSITY
        val d = if (active) {
            claySurface(
                p, r,
                blend(p.accent, p.accent2, 0.30f), blend(p.accentDeep, p.accent3, 0.32f),
                shadowAlpha = 0.40f, glowColor = p.accent2
            )
        } else {
            claySurface(p, r, p.raisedTop, p.raisedBottom, shadowAlpha = 0.35f)
        }
        return ripple(p, d)
    }

    // ---------------------------------------------------------------- painting

    private fun paint(view: View, p: Palette) {
        DISPLAY_DENSITY = view.resources.displayMetrics.density
        paintRecursive(view, p)
    }

    private fun paintRecursive(view: View, p: Palette) {
        val name = idName(view)
        val d = view.resources.displayMetrics.density
        DISPLAY_DENSITY = d
        val isHero = name == "btn_play_pause" || name == "hero_play" || name == "btn_new_playlist" || name == "studio_play"

        when (view) {
            is SeekBar -> {
                if (view.javaClass.simpleName != "GlowSeekBar") styleSeekBar(view, p, d)
            }
            is EditText -> {
                view.setTextColor(p.textPrimary)
                view.setHintTextColor(p.textMuted)
                view.background = ripple(
                    p,
                    claySurface(p, p.radiusDp * 1.1f * d, p.inputBg, blend(p.inputBg, p.bgBottom, 0.5f), shadowAlpha = 0.42f)
                )
            }
            is TextView -> colorText(view, p)
        }

        // v2.5: ToggleSwitchView draws itself from the palette; repaint it on theme changes.
        if (view is ToggleSwitchView) view.invalidate()
        // v2.6: gradient headings and Now Playing effects refresh their own palette cache.
        if (view is GradientTextView) view.refreshTheme()
        if (view is NowPlayingStageView) view.refreshTheme()
        if (view is DiscSweepView || view is WaveBarsView) view.invalidate()

        if (view is ImageView && view.drawable !is BitmapDrawable) {
            val isArt = name.contains("artwork") || name.endsWith("_art") || name == "hero_artwork"
            if (!isArt) {
                val parentName = (view.parent as? View)?.let { idName(it) } ?: ""
                val tileTint = when (parentName) {
                    "tile_all" -> p.accent
                    "tile_favorites" -> p.accent2
                    "tile_recent" -> p.accent3
                    "tile_playlists" -> p.accent4
                    "tile_import" -> p.accent2
                    "tile_stats" -> p.accent4
                    "continue_card" -> p.accent2
                    else -> 0
                }
                val tint = when {
                    isHero -> Color.WHITE
                    tileTint != 0 -> if (p.dark) lighten(tileTint, 0.22f) else blend(tileTint, Color.BLACK, 0.28f)
                    view is ImageButton && isIconButtonName(name) -> if (name.contains("play") || name.contains("pause")) p.accent else p.textPrimary
                    name == "settings_icon_img" -> p.accent
                    else -> p.iconSecondary
                }
                view.imageTintList = ColorStateList.valueOf(tint)
            }
        }

        when {
            view is Button -> {
                val secondary = name.contains("secondary") || name.startsWith("btn_ghost")
                view.background = clayButtonDrawable(view.context, primary = !secondary)
                view.setTextColor(if (secondary) p.accent else Color.WHITE)
                view.stateListAnimator = null
                view.isAllCaps = false
                view.elevation = p.elevation * 0.35f * d
                if (view.textSize < d * 12f) view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            }
            isHero -> {
                view.background = clayHeroDrawable(view.context)
                view.elevation = p.elevation * 0.7f * d
            }
            view is ImageButton && isIconButtonName(name) -> {
                view.background = clayIconDrawable(view.context)
                view.elevation = p.elevation * 0.30f * d
            }
            name == "mini" || name == "selection_bar" || name == "audio_bar" -> {
                view.background = ripple(p, claySurface(p, p.radiusDp * d, p.raisedTop, p.cardBottom, shadowAlpha = 0.66f, glow = false))
                view.elevation = p.elevation * 0.55f * d
            }
            name == "hero_card" -> {
                // v2.6: colourful hero with a glowing multi-colour border.
                val dark = p.dark
                view.background = ripple(
                    p,
                    claySurface(
                        p, (p.radiusDp + 8f) * d,
                        blend(p.cardTop, p.accent, if (dark) 0.30f else 0.18f),
                        blend(p.cardBottom, p.accent3, if (dark) 0.26f else 0.14f),
                        shadowAlpha = 0.70f, glow = true, glowColor = p.accent2,
                        strokeColor = withAlpha(blend(p.accent4, p.highlight, 0.35f), if (dark) 0.72f else 0.55f)
                    )
                )
                view.elevation = p.elevation * 0.8f * d
            }
            name == "whats_new_card" -> {
                val dark = p.dark
                view.background = claySurface(
                    p, p.radiusDp * d,
                    blend(p.cardTop, p.accent4, if (dark) 0.22f else 0.14f),
                    blend(p.cardBottom, p.accent2, if (dark) 0.22f else 0.12f),
                    shadowAlpha = 0.64f, glow = true, glowColor = p.accent4,
                    strokeColor = withAlpha(blend(p.accent4, p.highlight, 0.40f), if (dark) 0.70f else 0.55f)
                )
                view.elevation = p.elevation * 0.45f * d
            }
            name == "continue_card" -> {
                val dark = p.dark
                view.background = ripple(
                    p,
                    claySurface(
                        p, p.radiusDp * d,
                        blend(p.cardTop, p.accent2, if (dark) 0.28f else 0.16f),
                        blend(p.cardBottom, p.accent4, if (dark) 0.18f else 0.12f),
                        shadowAlpha = 0.62f, glow = true, glowColor = p.accent2,
                        strokeColor = withAlpha(blend(p.accent2, p.highlight, 0.40f), if (dark) 0.68f else 0.55f)
                    )
                )
                view.elevation = p.elevation * 0.45f * d
            }
            name == "tile_all" || name == "tile_favorites" || name == "tile_recent" ||
                name == "tile_playlists" || name == "tile_import" || name == "tile_stats" -> {
                // v2.6: each Home quick card has its own colour, gradient and glow.
                val dark = p.dark
                val tint: Int
                val tint2: Int
                when (name) {
                    "tile_all" -> { tint = p.accent; tint2 = p.accent2 }
                    "tile_favorites" -> { tint = p.accent2; tint2 = p.accent4 }
                    "tile_recent" -> { tint = p.accent3; tint2 = p.accent }
                    "tile_playlists" -> { tint = p.accent4; tint2 = p.accent2 }
                    "tile_stats" -> { tint = p.accent3; tint2 = p.accent4 }
                    else -> { tint = p.accent2; tint2 = p.accent3 }
                }
                val top = blend(p.cardTop, tint, if (dark) 0.30f else 0.18f)
                val bottom = blend(p.cardBottom, tint2, if (dark) 0.24f else 0.14f)
                view.background = ripple(
                    p,
                    claySurface(
                        p, p.radiusDp * d, top, bottom, shadowAlpha = 0.68f, glow = true,
                        glowColor = tint,
                        strokeColor = withAlpha(blend(tint, p.highlight, 0.42f), if (dark) 0.66f else 0.55f)
                    )
                )
                view.elevation = p.elevation * 0.55f * d
            }
            // v2.5 Settings: grouped glass cards, soft coloured icon circles, flat rows inside a group.
            name == "settings_group" -> {
                val dark = p.dark
                view.background = claySurface(
                    p, p.radiusDp * d,
                    blend(p.cardTop, p.accent, if (dark) 0.09f else 0.05f),
                    blend(p.cardBottom, p.accent3, if (dark) 0.07f else 0.04f),
                    shadowAlpha = 0.64f,
                    strokeColor = withAlpha(blend(p.accent2, p.highlight, 0.45f), if (dark) 0.55f else 0.40f)
                )
                if (view is ViewGroup) view.elevation = p.elevation * 0.45f * d
            }
            name == "settings_icon" -> {
                view.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    colors = intArrayOf(withAlpha(p.accent, 0.30f), withAlpha(p.accent3, 0.24f))
                    gradientType = GradientDrawable.LINEAR_GRADIENT
                    orientation = GradientDrawable.Orientation.TL_BR
                    setStroke(dp(d, 1.2f), withAlpha(p.accent2, 0.55f))
                }
            }
            name == "settings_divider" -> {
                view.background = GradientDrawable().apply { setColor(withAlpha(p.textMuted, 0.22f)) }
            }
            isCardName(name) && isInSettingsGroup(view) -> {
                val r = (p.radiusDp - 7f).coerceAtLeast(8f) * d
                val mask = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = r
                    setColor(Color.WHITE)
                }
                view.background = RippleDrawable(
                    ColorStateList.valueOf(p.ripple),
                    android.graphics.drawable.ColorDrawable(Color.TRANSPARENT),
                    mask
                )
                if (view is ViewGroup) view.elevation = 0f
            }
            isCardName(name) -> {
                view.background = ripple(p, claySurface(p, p.radiusDp * d, p.cardTop, p.cardBottom, shadowAlpha = 0.64f))
                if (view is ViewGroup) view.elevation = p.elevation * 0.45f * d
            }
            name == "nav_shell" -> {
                view.background = claySurface(p, (p.radiusDp + 4f) * d, p.raisedTop, p.cardBottom, shadowAlpha = 0.72f)
                view.elevation = p.elevation * 0.95f * d
            }
            name == "disc" -> {
                view.background = SphereDrawable(
                    lighten(p.vinylTop, 0.42f), p.vinylTop, p.vinylBottom
                )
                view.elevation = p.elevation * 1.15f * d
            }
        }

        if (view is ViewGroup) {
            for (i in 0 until view.childCount) paintRecursive(view.getChildAt(i), p)
        }
    }

    private fun isIconButtonName(name: String): Boolean =
        name.startsWith("btn_") || name.startsWith("studio_") || name == "mini_play_pause" ||
            name == "hero_play" || name.endsWith("_icon") || name == "np_back"

    /** Clay pill seek bar: raised track, gradient progress and a glossy round thumb. */
    private fun styleSeekBar(bar: SeekBar, p: Palette, d: Float) {
        val radius = 999f * d
        val track = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(p.inputBg, p.cardStroke)).apply {
            cornerRadius = radius
        }
        val progress = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(blend(p.accent, p.cardTop, 0.30f), p.accent, p.accentDeep)
        ).apply { cornerRadius = radius }
        val clip = ClipDrawable(progress, Gravity.START, ClipDrawable.HORIZONTAL)
        val layer = LayerDrawable(arrayOf(track, clip))
        layer.setId(0, android.R.id.background)
        layer.setId(1, android.R.id.progress)
        val thumbSize = dp(d, 18f)
        val thumb = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(lighten(p.accent, 0.55f), p.accent, p.accentDeep)).apply {
            shape = GradientDrawable.OVAL
            setSize(thumbSize, thumbSize)
            setStroke(dp(d, 1.6f), withAlpha(Color.WHITE, 0.85f))
        }
        bar.progressDrawable = layer
        bar.thumb = thumb
        bar.thumbOffset = thumbSize / 4
        bar.progressTintList = null
        bar.thumbTintList = null
        bar.progressBackgroundTintList = null
        bar.splitTrack = false
        bar.minimumHeight = dp(d, 10f)
        bar.maxHeight = dp(d, 10f)
    }

    private fun isCardName(name: String): Boolean =
        name.startsWith("row_") || name.startsWith("tile_") || name == "studio_card" || name == "fx_card" ||
            name == "sheet_panel" || name == "dl_card" || name == "continue_card" || name == "tuner_card" ||
            name == "stat_card"

    private fun isInSettingsGroup(view: View): Boolean {
        var p: android.view.ViewParent? = view.parent
        var hops = 0
        while (p != null && hops < 12) {
            hops++
            val v = p as? View ?: return false
            if (idName(v) == "settings_group") return true
            p = v.parent
        }
        return false
    }

    private fun idName(view: View): String = try {
        if (view.id == View.NO_ID) "" else view.resources.getResourceEntryName(view.id)
    } catch (_: Exception) {
        ""
    }

    private val uprightRegular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val uprightBold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    private fun colorText(view: TextView, p: Palette) {
        // v2.3 crisp text: upright sans-serif (no italic, no fake slant, no blurry shadow).
        try {
            val bold = view.typeface?.isBold == true || (view.paint.flags and android.graphics.Paint.FAKE_BOLD_TEXT_FLAG) != 0
            val wanted = if (bold) uprightBold else uprightRegular
            if (view.typeface !== wanted) view.typeface = wanted
            if (view.paint.textSkewX != 0f) view.paint.textSkewX = 0f
            if (view.shadowColor != 0 || view.shadowRadius > 0f) view.setShadowLayer(0f, 0f, 0f, 0)
            view.paint.isFakeBoldText = false
        } catch (_: Throwable) {
        }
        // Base size is cached once, so repeated paints never multiply the scale.
        val base = (view.getTag(R.id.tag_text_base) as? Float) ?: view.textSize.also {
            view.setTag(R.id.tag_text_base, it)
        }
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, base * p.textScale)
        val sp = view.textSize / view.resources.displayMetrics.scaledDensity
        // Custom badges and coloured buttons keep the colour chosen by their screen.
        if (view.getTag(R.id.tag_keep_text_color) == true) return
        // Active bottom-nav label sits on a bright pill: always keep it white.
        val navItem = (view.parent as? View)?.let { idName(it) }?.startsWith("nav_") == true
        val navSelected = navItem && view.isSelected
        val sectionHeader = view.tag == "section_header"
        view.setTextColor(
            when {
                navSelected -> Color.WHITE
                navItem -> p.textSecondary
                sectionHeader -> p.accent
                view.isSelected -> p.accent
                sp <= 11.9f -> p.textMuted
                sp <= 14.4f -> p.textSecondary
                else -> p.textPrimary
            }
        )
    }

    fun shiftHue(color: Int, degrees: Float, satMul: Float = 1f): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[0] = (hsv[0] + degrees + 360f) % 360f
        hsv[1] = (hsv[1] * satMul).coerceIn(0f, 1f)
        hsv[2] = hsv[2].coerceIn(0f, 1f)
        return Color.HSVToColor(hsv)
    }

    fun withAlpha(color: Int, fraction: Float): Int {
        val a = (Color.alpha(color) * fraction).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    fun lighten(color: Int, fraction: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * fraction).toInt()
        val g = (Color.green(color) + (255 - Color.green(color)) * fraction).toInt()
        val b = (Color.blue(color) + (255 - Color.blue(color)) * fraction).toInt()
        return Color.rgb(r, g, b)
    }

    fun blend(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        return Color.argb(
            (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * f).toInt(),
            (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt()
        )
    }

    private fun shiftColor(color: Int, amount: Int): Int = Color.rgb(
        (Color.red(color) + amount).coerceIn(0, 255),
        (Color.green(color) + amount).coerceIn(0, 255),
        (Color.blue(color) + amount).coerceIn(0, 255)
    )

    private fun rgb(r: Int, g: Int, b: Int): Int = Color.rgb(r, g, b)

    /** Accent colour for the playback notification and other system chrome. */
    fun notificationAccent(context: Context): Int = palette(context).accent

    /**
     * Applies only text size and text colour. List rows use this on bind: it keeps the
     * user's text size and accent rules on recycled views without repainting the card.
     */
    fun styleText(view: View) {
        val p = palette(view.context)
        styleTextRecursive(view, p)
    }

    /** Same as [styleText] with a palette that is already known (list rows). */
    fun styleText(view: View, p: Palette) {
        styleTextRecursive(view, p)
    }

    private fun styleTextRecursive(view: View, p: Palette) {
        if (view is TextView) colorText(view, p)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) styleTextRecursive(view.getChildAt(i), p)
        }
    }
}
