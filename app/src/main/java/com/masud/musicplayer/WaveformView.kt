package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.os.SystemClock
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * Decorative splash-screen waveform. It is an animation only and does NOT analyse audio.
 * The animator runs only while the view is attached to a window.
 */
class WaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val barCount = 28
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private var lastFrameAt = 0L

    private val animator = ValueAnimator.ofFloat(0f, (2 * PI).toFloat()).apply {
        duration = 1600L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            // Decorative splash motion is capped near 30 fps to reduce UI-thread work.
            val now = SystemClock.uptimeMillis()
            if (now - lastFrameAt < 33L) return@addUpdateListener
            lastFrameAt = now
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w <= 0 || h <= 0) {
            paint.shader = null
            return
        }
        paint.shader = LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(0xFF3B82F6.toInt(), 0xFFA855F7.toInt(), 0xFFEC4899.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val slot = w / barCount
        val barWidth = slot * 0.45f
        for (i in 0 until barCount) {
            val x = slot * i + slot / 2f
            val wave = (sin(phase + i * 0.45f) + 1f) / 2f
            val barHeight = h * (0.15f + 0.85f * wave)
            canvas.drawRoundRect(
                x - barWidth / 2f,
                (h - barHeight) / 2f,
                x + barWidth / 2f,
                (h + barHeight) / 2f,
                barWidth / 2f,
                barWidth / 2f,
                paint
            )
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isRunning) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        lastFrameAt = 0L
        super.onDetachedFromWindow()
    }
}
