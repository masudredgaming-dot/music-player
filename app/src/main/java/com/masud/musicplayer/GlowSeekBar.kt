package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.widget.SeekBar

/**
 * SeekBar with a glowing thumb and a soft accent glow along the filled part.
 * The glow pulse only runs while [setGlowActive] is true (playback on screen).
 */
class GlowSeekBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : SeekBar(context, attrs) {

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private var pulse = 1f
    private var active = false

    private val animator: ValueAnimator = ValueAnimator.ofFloat(0.65f, 1f).apply {
        duration = 1100L
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener {
            pulse = it.animatedValue as Float
            invalidate()
        }
    }

    /** Turns the breathing glow on or off. Off means the screen is not visible. */
    fun setGlowActive(on: Boolean) {
        if (active == on) return
        active = on
        if (on) {
            animator.start()
        } else {
            animator.cancel()
            pulse = 1f
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        if (animator.isRunning) animator.cancel()
        active = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val maxValue = max
        if (maxValue <= 0) return
        val p = ThemeManager.palette(context)
        val d = resources.displayMetrics.density
        val fraction = (progress.toFloat() / maxValue).coerceIn(0f, 1f)
        val left = paddingLeft.toFloat()
        val right = width - paddingRight.toFloat()
        if (right <= left) return
        val cy = height / 2f
        val thumbX = left + (right - left) * fraction
        val thumbY = (thumbOffset + cy).coerceIn(d * 6f, height - d * 6f)

        // Soft glow along the filled part.
        linePaint.strokeWidth = 4.2f * d
        linePaint.color = ThemeManager.withAlpha(p.accent, 0.45f * pulse)
        if (fraction > 0.002f) {
            canvas.drawLine(left + 3f * d, cy, thumbX.coerceAtLeast(left + 3f * d), cy, linePaint)
        }

        // Radial glow behind the thumb.
        val radius = 22f * d * pulse
        glowPaint.shader = RadialGradient(
            thumbX, thumbY, radius,
            intArrayOf(ThemeManager.withAlpha(p.accent, 0.55f), ThemeManager.withAlpha(p.accent, 0f)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(thumbX, thumbY, radius, glowPaint)
        glowPaint.shader = null
    }
}
