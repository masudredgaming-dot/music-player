package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.max

/**
 * Real reactive audio spectrum (v2.4). Reads the Visualizer spectrum through
 * [VisualizerBus] and draws rounded glow bars in the accent colour.
 *
 * Capped at about 30 frames per second while visible and playing. If the Visualizer
 * is not available on the device, the view hides itself quietly (INVISIBLE).
 */
class LiveSpectrumView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val bins = FloatArray(24)
    private val shown = FloatArray(24)
    private var shader: LinearGradient? = null
    private var shaderKey = 0
    private var playing = false
    private var attached = false
    private var lastAt = 0L

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastAt < 33L) return@addUpdateListener
            lastAt = now
            val n = VisualizerBus.readSpectrum(bins)
            for (i in 0 until minOf(bins.size, n, shown.size)) {
                val target = bins[i].coerceIn(0f, 1f)
                shown[i] += (target - shown[i]) * 0.55f
            }
            invalidate()
        }
    }

    fun setPlaying(on: Boolean) {
        playing = on
        updateRunning()
    }

    /** Called when the device has no working Visualizer: hide instead of faking data. */
    private fun updateVisibility() {
        val visible = VisualizerBus.available && !UserData.lowPower(context)
        val want = if (visible) VISIBLE else INVISIBLE
        if (visibility != want) visibility = want
    }

    private fun updateRunning() {
        updateVisibility()
        val should = playing && attached && isShown && VisualizerBus.available && !UserData.lowPower(context)
        if (should && !animator.isRunning) {
            lastAt = 0L
            for (i in shown.indices) shown[i] = 0f
            animator.start()
        } else if (!should && animator.isRunning) {
            animator.cancel()
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        updateRunning()
    }

    override fun onDetachedFromWindow() {
        attached = false
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateRunning()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (!VisualizerBus.available || UserData.lowPower(context)) return
        val p = ThemeManager.palette(context)
        val d = resources.displayMetrics.density
        val count = shown.size
        val gap = 3f * d
        val slot = (w - gap * (count - 1)) / count
        if (slot <= 0f) return
        val key = p.accent * 31 + h.toInt()
        if (shader == null || shaderKey != key) {
            shader = LinearGradient(
                0f, h, 0f, 0f,
                intArrayOf(p.accentDeep, p.accent, ThemeManager.lighten(p.accent, 0.55f)),
                null, Shader.TileMode.CLAMP
            )
            shaderKey = key
        }
        paint.shader = shader
        // Gentle baseline while audio is quiet so the bar row never looks broken.
        val idle = 0.10f + 0.05f * kotlin.math.abs(kotlin.math.sin(System.currentTimeMillis() / 700f))
        val r = minOf(slot / 2f, 3.5f * d)
        // Soft glow layer first.
        paint.alpha = 60
        for (i in 0 until count) {
            val v = max(idle, shown[i] * 0.92f)
            val bh = max(r * 2f, h * v.coerceIn(0f, 1f))
            val x = i * (slot + gap)
            rect.set(x, h - bh, x + slot, h)
            canvas.drawRoundRect(rect, r, r, paint)
        }
        paint.alpha = 255
        for (i in 0 until count) {
            val v = max(idle, shown[i] * 0.92f)
            val bh = max(r * 2f, h * v.coerceIn(0f, 1f))
            val x = i * (slot + gap)
            rect.set(x, h - bh, x + slot, h)
            canvas.drawRoundRect(rect, r, r, paint)
        }
        paint.shader = null
    }
}
