package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.TextView

/**
 * Heading / title text painted with a flowing accent gradient (v2.6).
 * Colours come from the live theme palette (accent, accent2, accent3, gold) so every
 * preset keeps its own colourful look. The shader is rebuilt only on size or theme change.
 * The flow runs at about 30 fps and stops in Low power mode or when hidden.
 */
open class GradientTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : TextView(context, attrs, defStyle) {

    private var shader: LinearGradient? = null
    private var shaderKey = 0
    private var cachedPalette: ThemeManager.Palette? = null
    private var paletteAt = 0L
    private var phase = 0f
    private var lastAt = 0L
    private var attached = false
    private val matrix = Matrix()

    /** Set to false for a still gradient (for example small labels). */
    var gradientAnimated: Boolean = true

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 4200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastAt < 33L) return@addUpdateListener
            lastAt = now
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    /** Rebuilds the gradient after a theme / accent change. */
    fun refreshTheme() {
        shaderKey = 0
        cachedPalette = null
        paletteAt = 0L
        invalidate()
    }

    private fun ensureShader(w: Float) {
        val now = android.os.SystemClock.uptimeMillis()
        var p = cachedPalette
        if (p == null || now - paletteAt > 450L) {
            p = ThemeManager.palette(context)
            cachedPalette = p
            paletteAt = now
        }
        val key = (((p.accent * 31 + p.accent2) * 31 + p.accent3) * 31 + p.accent4) * 31 + w.toInt()
        if (shader != null && key == shaderKey) return
        shaderKey = key
        val colors = intArrayOf(
            ThemeManager.lighten(p.accent, 0.22f),
            p.accent2,
            p.accent3,
            p.accent4
        )
        shader = LinearGradient(
            0f, 0f, w.coerceAtLeast(1f), 0f, colors,
            floatArrayOf(0f, 0.34f, 0.67f, 1f), Shader.TileMode.CLAMP
        )
    }

    private fun updateRun() {
        val lp = try { UserData.lowPower(context) } catch (_: Throwable) { false }
        val run = attached && isShown && gradientAnimated && !lp
        if (run && !animator.isRunning) {
            lastAt = 0L
            animator.start()
        } else if (!run && animator.isRunning) {
            animator.cancel()
            phase = 0f
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        updateRun()
    }

    override fun onDetachedFromWindow() {
        attached = false
        if (animator.isRunning) animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateRun()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        shaderKey = 0
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        if (w > 0f) {
            ensureShader(w)
            val sh = shader
            if (sh != null) {
                val flowing = animator.isRunning
                if (flowing) {
                    matrix.setTranslate((phase - 0.5f) * w * 0.30f, 0f)
                    sh.setLocalMatrix(matrix)
                } else {
                    sh.setLocalMatrix(null)
                }
                paint.shader = sh
            }
        }
        super.onDraw(canvas)
    }
}

/**
 * Now Playing title (v2.6): flowing accent gradient plus a soft glow that follows the
 * song accent while music is playing. The glow is removed in Low power mode.
 */
class GlowTitleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : GradientTextView(context, attrs, defStyle) {

    private var glowOn = false
    private var glowColor = 0

    fun setGlow(on: Boolean, color: Int) {
        if (glowOn == on && glowColor == color) return
        glowOn = on
        glowColor = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val lp = try { UserData.lowPower(context) } catch (_: Throwable) { false }
        if (glowOn && !lp) {
            paint.setShadowLayer(16f * resources.displayMetrics.density, 0f, 0f,
                ThemeManager.withAlpha(glowColor, 0.85f))
        } else {
            paint.clearShadowLayer()
        }
        super.onDraw(canvas)
        paint.clearShadowLayer()
    }
}
