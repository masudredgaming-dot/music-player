package com.masud.musicplayer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Soft fixed accent wash layered above the page backdrop (v2.0: no moving colours).
 * It draws one calm glowing light in the accent colour plus a thin accent line at the top.
 * Shaders are cached in refresh(); onDraw allocates nothing and there is no ticker.
 */
class AuroraView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var topLine: LinearGradient? = null
    private var glow: RadialGradient? = null
    private var glowX = 0f
    private var glowY = 0f
    private var glowR = 0f
    private var active = true
    private var darkTheme = true

    /** Kept for callers: there is no ticker any more, so this only stores the flag. */
    fun setActive(on: Boolean) {
        active = on
    }

    /** Rebuilds the line and glow shaders after a theme, accent or size change. */
    fun refresh() {
        val p = ThemeManager.palette(context)
        val w = width.toFloat().takeIf { it > 0f } ?: resources.displayMetrics.widthPixels.toFloat()
        val h = height.toFloat().takeIf { it > 0f } ?: (resources.displayMetrics.heightPixels * 0.8f)
        val accent = p.accent
        darkTheme = p.dark
        topLine = LinearGradient(
            0f, 0f, w, 0f,
            intArrayOf(
                Color.TRANSPARENT,
                ThemeManager.withAlpha(accent, if (p.dark) 0.55f else 0.30f),
                ThemeManager.withAlpha(ThemeManager.lighten(accent, 0.4f), 0.50f),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP
        )
        glowX = w * 0.20f
        glowY = 0f
        glowR = w * 0.95f
        val k = if (p.dark) 1f else 0.62f
        glow = RadialGradient(
            glowX, glowY, glowR,
            intArrayOf(
                ThemeManager.withAlpha(accent, 0.20f * k),
                ThemeManager.withAlpha(accent, 0.06f * k),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        refresh()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refresh()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        val g = glow
        if (g != null) {
            paint.shader = g
            paint.alpha = 255
            canvas.drawCircle(glowX, glowY, glowR, paint)
        }
        val line = topLine
        if (line != null) {
            paint.shader = line
            paint.alpha = 255
            canvas.drawRect(0f, 0f, w, (if (darkTheme) 2.5f else 2f) * d, paint)
        }
        paint.shader = null
    }

}
