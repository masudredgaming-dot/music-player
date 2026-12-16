package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator

/**
 * 360-degree colour glow ring for a disc. The sweep gradient runs pink -> purple -> orange
 * -> gold -> pink and turns once every 12 seconds, but only while music is playing.
 * Drawing is three plain circles (halo, glow, core), so it stays cheap on low-end phones.
 */
class GlowRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private val colors = intArrayOf(
        0xFFFF2D8A.toInt(),
        0xFFB14DFF.toInt(),
        0xFFFF8A3D.toInt(),
        0xFFFFD166.toInt(),
        0xFFFF2D8A.toInt()
    )
    private val positions = floatArrayOf(0f, 0.28f, 0.55f, 0.78f, 1f)

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private var shader: SweepGradient? = null
    private var angle = 0f
    private var playing = false

    private val spin = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 12_000L // one slow turn every 12 seconds
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            angle = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        alpha = 0f
    }

    /** Turns the ring on while playing; pauses it in place (and dims it) when paused. */
    fun setPlaying(on: Boolean) {
        if (on == playing) {
            if (on && !spin.isStarted) spin.start()
            return
        }
        playing = on
        animate().cancel()
        if (on) {
            animate().alpha(1f).setDuration(320L).start()
            if (spin.isPaused) spin.resume() else if (!spin.isStarted) spin.start()
        } else {
            animate().alpha(0.28f).setDuration(320L).start()
            if (spin.isStarted && !spin.isPaused) spin.pause()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (playing && !spin.isStarted) spin.start()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (spin.isStarted) spin.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        if (w == 0 || h == 0) return
        val cx = w / 2f
        val cy = h / 2f
        val d = resources.displayMetrics.density
        if (shader == null) shader = SweepGradient(cx, cy, colors, positions)
        val stroke = 3.2f * d
        val radius = minOf(w, h) / 2f - 7f * d
        if (radius <= 0f) return
        corePaint.shader = shader
        corePaint.strokeWidth = stroke
        glowPaint.shader = shader
        glowPaint.strokeWidth = stroke * 2.4f
        glowPaint.alpha = 105
        haloPaint.shader = shader
        haloPaint.strokeWidth = stroke * 4.2f
        haloPaint.alpha = 44
        canvas.save()
        canvas.rotate(angle, cx, cy)
        canvas.drawCircle(cx, cy, radius, haloPaint)
        canvas.drawCircle(cx, cy, radius, glowPaint)
        canvas.drawCircle(cx, cy, radius, corePaint)
        canvas.restore()
    }
}
