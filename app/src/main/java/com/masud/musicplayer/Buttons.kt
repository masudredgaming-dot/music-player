package com.masud.musicplayer

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.util.StateSet

/**
 * v5.0.0 Buttons.kt: pill buttons, nav pill, hero sphere and chips moved out of
 * ThemeManager.kt. Every button keeps a real pressed state and one shadow token.
 */
object ClayButtons {
fun clayButtonDrawable(context: Context, primary: Boolean = true): Drawable {
        val p = ThemeManager.palette(context)
        ThemeManager.DISPLAY_DENSITY = context.resources.displayMetrics.density
        val r = 999f * ThemeManager.DISPLAY_DENSITY
        val top = if (primary) {
            if (p.dark) ThemeManager.blend(ThemeManager.lighten(p.accent, 0.24f), p.accent2, 0.26f)
            else ThemeManager.blend(p.accent, p.accent2, 0.28f)
        } else p.raisedTop
        val midTop = if (primary) ThemeManager.blend(p.accent, p.accentDeep, 0.30f) else ThemeManager.blend(p.raisedTop, p.raisedBottom, 0.35f)
        val bottom = if (primary) ThemeManager.blend(p.accentDeep, p.accent3, 0.28f) else p.raisedBottom
        val normal = ThemeManager.claySurface(p, r, top, bottom, shadowAlpha = if (primary) 0.58f else 0.48f, glow = primary,
            strokeColor = if (primary) ThemeManager.withAlpha(Color.WHITE, 0.50f) else p.highlight, glowColor = if (primary) p.accent2 else p.accent)
        val pressed = ThemeManager.claySurface(p, r, ThemeManager.mixTo(bottom, midTop), bottom, shadowAlpha = 0.22f, glow = false)
        val sl = StateListDrawable()
        sl.addState(intArrayOf(android.R.attr.state_pressed, android.R.attr.state_enabled), ThemeManager.ripple(p, pressed))
        sl.addState(intArrayOf(android.R.attr.state_enabled), ThemeManager.ripple(p, normal))
        sl.addState(StateSet.WILD_CARD, normal)
        return sl
    }

fun navPillDrawable(context: Context): Drawable {
        val p = ThemeManager.palette(context)
        val d = context.resources.displayMetrics.density
        val body = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(ThemeManager.lighten(p.accent, 0.18f), p.accent2, p.accent3)
        ).apply {
            cornerRadius = 20f * d
            setStroke(ThemeManager.dp(d, 1.2f), ThemeManager.withAlpha(Color.WHITE, 0.50f))
        }
        return ThemeManager.ripple(p, body)
    }

fun clayHeroDrawable(context: Context): Drawable {
        val p = ThemeManager.palette(context)
        ThemeManager.DISPLAY_DENSITY = context.resources.displayMetrics.density
        val normal = SphereDrawable(ThemeManager.lighten(p.accent, 0.62f), p.accent, p.accentDeep)
        val pressed = SphereDrawable(
            ThemeManager.lighten(p.accent, 0.36f), ThemeManager.blend(p.accent, p.accentDeep, 0.5f), p.accentDeep
        )
        val sl = StateListDrawable()
        sl.addState(intArrayOf(android.R.attr.state_pressed), ThemeManager.ripple(p, pressed))
        sl.addState(StateSet.WILD_CARD, ThemeManager.ripple(p, normal))
        return sl
    }

fun clayChipDrawable(context: Context, active: Boolean): Drawable {
        val p = ThemeManager.palette(context)
        ThemeManager.DISPLAY_DENSITY = context.resources.displayMetrics.density
        val r = 999f * ThemeManager.DISPLAY_DENSITY
        val d = if (active) {
            ThemeManager.claySurface(
                p, r,
                ThemeManager.blend(p.accent, p.accent2, 0.30f), ThemeManager.blend(p.accentDeep, p.accent3, 0.32f),
                shadowAlpha = 0.40f, glowColor = p.accent2
            )
        } else {
            ThemeManager.claySurface(p, r, p.raisedTop, p.raisedBottom, shadowAlpha = 0.35f)
        }
        return ThemeManager.ripple(p, d)
    }
}
