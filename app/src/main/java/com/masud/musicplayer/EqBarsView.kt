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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * Small live equalizer bars in the accent colour (v2.4: reacts to real audio when the
 * Visualizer is available, falls back to a gentle wave when it is not).
 *
 * The animator runs only while the view is visible and [setPlaying] is true, at about 30
 * frames per second, so it costs almost nothing on a small phone.
 */
class EqBarsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val barCount = 7
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var phase = 0f
    private var lastFrameAt = 0L
    private var playing = false
    private var attached = false
    private var shader: LinearGradient? = null
    private var shaderKey = 0

    // Smoothed real-audio bands.
    private var bass = 0f
    private var mid = 0f
    private var high = 0f

    private val animator = ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat()).apply {
        duration = 1400L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastFrameAt < 33L) return@addUpdateListener
            lastFrameAt = now
            phase = it.animatedValue as Float
            if (VisualizerBus.available) {
                bass += (VisualizerBus.bass - bass) * 0.55f
                mid += (VisualizerBus.mid - mid) * 0.55f
                high += (VisualizerBus.high - high) * 0.55f
            }
            invalidate()
        }
    }

    /** Starts or stops the light bar motion (playing state / screen visibility). */
    fun setPlaying(on: Boolean) {
        playing = on
        updateRunning()
    }

    private fun updateRunning() {
        val should = playing && attached && isShown && !UserData.lowPower(context)
        if (should && !animator.isRunning) {
            lastFrameAt = 0L
            animator.start()
        } else if (!should && animator.isRunning) {
            animator.cancel()
            phase = 0f
            bass = 0f; mid = 0f; high = 0f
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
        val p = ThemeManager.palette(context)
        val gap = w * 0.035f / barCount * 2f
        val slot = (w - gap * (barCount - 1)) / barCount
        val r = slot / 2f
        val key = p.accent * 31 + p.accentDeep + h.toInt()
        if (shader == null || shaderKey != key) {
            shader = LinearGradient(
                0f, h, 0f, 0f,
                intArrayOf(p.accentDeep, p.accent, ThemeManager.lighten(p.accent, 0.45f)),
                null, Shader.TileMode.CLAMP
            )
            shaderKey = key
        }
        paint.shader = shader
        val real = playing && VisualizerBus.available && !UserData.lowPower(context)
        val base = if (playing && !UserData.lowPower(context)) phase else 0f
        for (i in 0 until barCount) {
            val wave = if (real) {
                // Low bars follow bass, middle bars follow mids, last bars follow highs.
                val band = when {
                    i < 3 -> bass
                    i < 5 -> mid
                    else -> high
                }
                val bounce = 0.32f + 0.68f * abs(sin(base * 1.4f + i * 0.7f))
                (0.14f + band * 0.86f) * bounce
            } else if (playing && !UserData.lowPower(context)) {
                0.30f + 0.70f * abs(sin(base + i * 0.62f))
            } else {
                0.22f + 0.16f * abs(sin(i * 0.9f))
            }
            val bh = (h * wave.coerceIn(0.10f, 1f)).coerceAtLeast(r * 2f)
            val x = i * (slot + gap)
            rect.set(x, h - bh, x + slot, h)
            canvas.drawRoundRect(rect, r, r, paint)
        }
        paint.shader = null
    }
}
