package com.masud.musicplayer

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable

/**
 * v5.0.0 Surfaces.kt: layered clay surfaces and card/panel/icon drawables moved out of
 * ThemeManager.kt. Geometry and shadow tokens stay the same across presets and Light/Dark.
 */
object ClaySurfaces {
fun claySurface(
        p: ThemeManager.Palette,
        radiusPx: Float,
        top: Int,
        bottom: Int,
        shadowAlpha: Float = 0.62f,
        glow: Boolean = false,
        oval: Boolean = false,
        strokeColor: Int = p.highlight,
        glowColor: Int = p.accent,
        density: Float = ThemeManager.DISPLAY_DENSITY
    ): Drawable {
        val d = radiusPx.coerceAtLeast(1f)
        val dpi = density
        val elev = p.elevation.coerceIn(1.5f, 10f)
        val depthY = ((0.9f + elev * 0.46f) * dpi).coerceIn(1.5f * dpi, 7.5f * dpi)
        val rimY = ((0.7f + elev * 0.30f) * dpi).coerceIn(1f * dpi, 4.5f * dpi)
        val shape = if (oval) GradientDrawable.OVAL else GradientDrawable.RECTANGLE

        val dark = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(ThemeManager.withAlpha(p.shadow, shadowAlpha * 0.75f), ThemeManager.withAlpha(p.shadow, shadowAlpha))
        ).apply {
            this.shape = shape
            cornerRadius = d
        }
        val rimColor = if (p.dark) ThemeManager.lighten(top, 0.58f) else Color.WHITE
        val rim = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(ThemeManager.withAlpha(rimColor, if (p.dark) 0.42f else 0.92f), ThemeManager.withAlpha(rimColor, if (p.dark) 0.05f else 0.15f))
        ).apply {
            this.shape = shape
            cornerRadius = d
        }
        val body = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(top, ThemeManager.blend(top, bottom, 0.52f), bottom)
        ).apply {
            this.shape = shape
            cornerRadius = d
            // v7.1.0 Aurora Glass: rim picks up the second accent colour.
            setStroke(maxOf(1, (1.4f * dpi).toInt()), ThemeManager.blend(strokeColor, p.accent2, 0.34f))
        }
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                ThemeManager.withAlpha(Color.WHITE, if (p.dark) 0.10f else 0.24f),
                ThemeManager.withAlpha(ThemeManager.blend(p.accent, Color.WHITE, 0.5f), if (p.dark) 0.06f else 0.08f),
                ThemeManager.withAlpha(Color.WHITE, 0f)
            )
        ).apply {
            this.shape = shape
            cornerRadius = d
        }
        val gloss = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(ThemeManager.withAlpha(Color.WHITE, if (p.dark) 0.085f else 0.34f), ThemeManager.withAlpha(Color.WHITE, 0f))
        ).apply {
            this.shape = shape
            cornerRadius = d
        }

        val layers = ArrayList<Drawable>(6)
        val hasGlow = glow && !oval
        if (hasGlow) {
            layers.add(GradientDrawable().apply {
                this.shape = shape; cornerRadius = d + 6f * dpi; setColor(Color.TRANSPARENT)
                setStroke((6f * dpi).toInt(), ThemeManager.withAlpha(glowColor, 0.12f))
            })
            layers.add(GradientDrawable().apply {
                this.shape = shape; cornerRadius = d + 2f * dpi; setColor(Color.TRANSPARENT)
                setStroke((3f * dpi).toInt(), ThemeManager.withAlpha(glowColor, 0.24f))
            })
        }
        layers.add(dark)   // shadow
        layers.add(rim)    // top light
        layers.add(body)   // clay body
        layers.add(gloss)  // inner gloss
        if (!oval) layers.add(sheen)  // v7.1.0 Aurora Glass diagonal sheen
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
        if (!oval) ld.setLayerInset(i, 0, bodyTop, 0, bodyBottom)
        return ld
    }

fun clayCardDrawable(context: Context, radiusDp: Float = ThemeManager.palette(context).radiusDp): Drawable {
        val p = ThemeManager.palette(context)
        ThemeManager.DISPLAY_DENSITY = context.resources.displayMetrics.density
        return ThemeManager.claySurface(p, radiusDp * ThemeManager.DISPLAY_DENSITY, p.cardTop, p.cardBottom)
    }

fun clayPanelDrawable(context: Context, radiusDp: Float = ThemeManager.palette(context).radiusDp): Drawable {
        val p = ThemeManager.palette(context)
        ThemeManager.DISPLAY_DENSITY = context.resources.displayMetrics.density
        return ThemeManager.claySurface(p, radiusDp * ThemeManager.DISPLAY_DENSITY, p.cardTop, p.cardBottom)
    }

fun clayIconDrawable(context: Context): Drawable {
        val p = ThemeManager.palette(context)
        ThemeManager.DISPLAY_DENSITY = context.resources.displayMetrics.density
        val topBody = ThemeManager.blend(p.raisedTop, p.accent2, 0.24f)
        val sphere = SphereDrawable(ThemeManager.lighten(topBody, 0.60f), ThemeManager.blend(p.raisedTop, p.accent, 0.16f), p.raisedBottom)
        return ThemeManager.ripple(p, sphere)
    }
}
