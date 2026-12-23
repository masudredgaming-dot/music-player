package com.masud.musicplayer

/**
 * v5.0.0 Palette.kt: palette interpolation moved out of ThemeManager.kt.
 * Pure colour maths live in V5Core.kt (ArgbMath, OklchMath, CycleMath).
 */
object PaletteMath {
    /** Blends every colour of two palettes; used for the smooth accent change. */
    fun mixPalette(a: ThemeManager.Palette, b: ThemeManager.Palette, t: Float): ThemeManager.Palette {
        val f = t.coerceIn(0f, 1f)
        return ThemeManager.Palette(
            dark = if (f < 0.5f) a.dark else b.dark,
            bgTop = ThemeManager.blend(a.bgTop, b.bgTop, f), bgBottom = ThemeManager.blend(a.bgBottom, b.bgBottom, f),
            cardTop = ThemeManager.blend(a.cardTop, b.cardTop, f), cardBottom = ThemeManager.blend(a.cardBottom, b.cardBottom, f),
            cardStroke = ThemeManager.blend(a.cardStroke, b.cardStroke, f),
            raisedTop = ThemeManager.blend(a.raisedTop, b.raisedTop, f), raisedBottom = ThemeManager.blend(a.raisedBottom, b.raisedBottom, f),
            textPrimary = ThemeManager.blend(a.textPrimary, b.textPrimary, f), textSecondary = ThemeManager.blend(a.textSecondary, b.textSecondary, f),
            textMuted = ThemeManager.blend(a.textMuted, b.textMuted, f),
            accent = ThemeManager.blend(a.accent, b.accent, f), accentDeep = ThemeManager.blend(a.accentDeep, b.accentDeep, f),
            accentSoft = ThemeManager.blend(a.accentSoft, b.accentSoft, f),
            accent2 = ThemeManager.blend(a.accent2, b.accent2, f), accent3 = ThemeManager.blend(a.accent3, b.accent3, f),
            accent4 = ThemeManager.blend(a.accent4, b.accent4, f),
            iconSecondary = ThemeManager.blend(a.iconSecondary, b.iconSecondary, f),
            ripple = ThemeManager.blend(a.ripple, b.ripple, f), inputBg = ThemeManager.blend(a.inputBg, b.inputBg, f),
            vinylTop = ThemeManager.blend(a.vinylTop, b.vinylTop, f), vinylBottom = ThemeManager.blend(a.vinylBottom, b.vinylBottom, f),
            vinylRing = ThemeManager.blend(a.vinylRing, b.vinylRing, f),
            lightBars = b.lightBars,
            radiusDp = b.radiusDp, elevation = a.elevation + (b.elevation - a.elevation) * f, textScale = a.textScale + (b.textScale - a.textScale) * f,
            highlight = ThemeManager.blend(a.highlight, b.highlight, f), shadow = ThemeManager.blend(a.shadow, b.shadow, f), glow = ThemeManager.blend(a.glow, b.glow, f)
        )
    }
}
