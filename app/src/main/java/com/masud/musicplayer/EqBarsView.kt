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
import kotlin.math.sin

/**
 * Small live equalizer bars in the accent colour. It is decorative (not audio analysis).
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

    private val animator = ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat()).apply {
        duration = 1400L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastFrameAt < 33L) return@addUpdateListener
            lastFrameAt = now
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    /** Starts or stops the light bar motion (playing state / screen visibility). */
    fun setPlaying(on: Boolean) {
        playing = on
        updateRunning()
    }

    private fun updateRunning() {
        val should = playing && attached && isShown
        if (should && !animator.isRunning) {
            lastFrameAt = 0L
            animator.start()
        } else if (!should && animator.isRunning) {
            animator.cancel()
            phase = 0f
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
        paint.shader = LinearGradient(
            0f, h, 0f, 0f,
            intArrayOf(p.accentDeep, p.accent, ThemeManager.lighten(p.accent, 0.45f)),
            null, Shader.TileMode.CLAMP
        )
        val base = if (playing) phase else 0f
        for (i in 0 until barCount) {
            val wave = if (playing) {
                0.30f + 0.70f * abs(sin(base + i * 0.62f))
            } else {
                0.22f + 0.16f * abs(sin(i * 0.9f))
            }
            val bh = (h * wave).coerceAtLeast(r * 2f)
            val x = i * (slot + gap)
            rect.set(x, h - bh, x + slot, h)
            canvas.drawRoundRect(rect, r, r, paint)
        }
        paint.shader = null
    }
}
