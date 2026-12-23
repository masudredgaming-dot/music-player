package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * Lightweight loading shimmer for artwork (v2.4). A soft accent block with a bright
 * diagonal band that sweeps across. It runs at about 24 fps only while attached to a
 * visible view, and stops itself when the callback is cleared.
 */
class ShimmerDrawable(private val accent: Int) : Drawable() {

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var phase = 0f
    private var lastAt = 0L
    private var running = false

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1200L
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener {
            if (callback == null) {
                stop()
                return@addUpdateListener
            }
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastAt < 42L) return@addUpdateListener
            lastAt = now
            phase = it.animatedValue as Float
            invalidateSelf()
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        val r = minOf(w, h) * 0.5f
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        basePaint.color = ThemeManager.withAlpha(accent, 0.16f)
        canvas.drawRoundRect(rect, r, r, basePaint)
        canvas.save()
        canvas.clipRect(rect)
        bandPaint.color = ThemeManager.withAlpha(ThemeManager.lighten(accent, 0.65f), 0.24f)
        val bandX = -w * 0.7f + phase * w * 2.4f
        canvas.rotate(-24f, b.exactCenterX(), b.exactCenterY())
        canvas.drawRect(bandX, -h * 0.4f, bandX + w * 0.38f, h * 1.6f, bandPaint)
        canvas.restore()
    }

    override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        val changed = super.setVisible(visible, restart)
        if (visible && callback != null && !UserData.lowPowerFlag) start() else stop()
        return changed
    }

    private fun start() {
        if (running) return
        running = true
        lastAt = 0L
        try { animator.start() } catch (_: Throwable) { running = false }
    }

    private fun stop() {
        running = false
        try { if (animator.isRunning) animator.cancel() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    override fun setAlpha(alpha: Int) {
        basePaint.alpha = alpha
        bandPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        basePaint.colorFilter = colorFilter
        bandPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        fun create(context: Context): ShimmerDrawable =
            ShimmerDrawable(ThemeManager.palette(context).accent)
    }
}
