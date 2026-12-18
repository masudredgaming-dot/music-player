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
 * -> gold -> pink. Two layers turn in opposite directions (12 s and 18 s per turn) so the
 * motion is clearly visible on the Home hero disc, the mini player and Now Playing.
 * It runs only while music is playing and can be switched off in Settings.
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
    private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private var shader: SweepGradient? = null
    private var outerShader: SweepGradient? = null
    private var shaderSize = 0
    private var angle = 0f
    private var outerAngle = 0f
    private var playing = false
    private var motionOn = true
    private var energy = 0f

    private val spin = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 12_000L // main ring: one turn every 12 seconds
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            angle = it.animatedValue as Float
            // v2.4: the ring breathes with the real bass when audio data is available.
            val target = if (VisualizerBus.available) VisualizerBus.bass.coerceIn(0f, 1f) else 0f
            energy += (target - energy) * 0.35f
            invalidate()
        }
    }

    private val outerSpin = ValueAnimator.ofFloat(0f, -360f).apply {
        duration = 18_000L // thin outer ring turns the other way
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            outerAngle = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        alpha = 0f
    }

    /** Turns the ring on while playing; pauses it in place (and dims it) when paused. */
    fun setPlaying(on: Boolean) {
        playing = on
        motionOn = try {
            UserData.optBool(context, UserData.OPT_RING_MOTION, true) && !UserData.lowPower(context)
        } catch (_: Throwable) {
            true
        }
        val active = on && motionOn
        if (!on) energy = 0f
        animate().cancel()
        val targetAlpha = when {
            active -> 1f
            on && !motionOn -> 0f
            else -> 0.28f
        }
        if (targetAlpha == 0f && !active) {
            animate().alpha(0f).setDuration(180L).start()
        } else {
            animate().alpha(targetAlpha).setDuration(240L).start()
        }
        if (active) {
            if (spin.isPaused) spin.resume() else if (!spin.isStarted) spin.start()
            if (outerSpin.isPaused) outerSpin.resume() else if (!outerSpin.isStarted) outerSpin.start()
        } else {
            if (spin.isStarted && !spin.isPaused) spin.pause()
            if (outerSpin.isStarted && !outerSpin.isPaused) outerSpin.pause()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (playing && motionOn) {
            if (!spin.isStarted) spin.start() else if (spin.isPaused) spin.resume()
            if (!outerSpin.isStarted) outerSpin.start() else if (outerSpin.isPaused) outerSpin.resume()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (spin.isStarted) spin.cancel()
        if (outerSpin.isStarted) outerSpin.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        if (w == 0 || h == 0) return
        val cx = w / 2f
        val cy = h / 2f
        val d = resources.displayMetrics.density
        val minSide = minOf(w, h).toFloat()
        if (shader == null || shaderSize != minSide.toInt()) {
            shader = SweepGradient(cx, cy, colors, positions)
            val rev = intArrayOf(colors[4], colors[3], colors[2], colors[1], colors[0])
            outerShader = SweepGradient(cx, cy, rev, positions)
            shaderSize = minSide.toInt()
        }
        val boost = 1f + energy * 0.075f
        val radius = minSide * 0.385f * boost
        if (radius <= 0f) return
        val core = maxOf(3.2f * d, minSide * 0.045f) * (1f + energy * 0.35f)
        corePaint.shader = shader
        corePaint.strokeWidth = core
        corePaint.alpha = 255
        glowPaint.shader = shader
        glowPaint.strokeWidth = core * 2.6f
        glowPaint.alpha = (120 + (energy * 90f).toInt()).coerceAtMost(230)
        haloPaint.shader = shader
        haloPaint.strokeWidth = core * 4.6f
        haloPaint.alpha = (52 + (energy * 60f).toInt()).coerceAtMost(130)
        outerPaint.shader = outerShader
        outerPaint.strokeWidth = core * 0.72f
        outerPaint.alpha = 215
        canvas.save()
        canvas.rotate(outerAngle, cx, cy)
        canvas.drawCircle(cx, cy, radius + core * 1.45f, outerPaint)
        canvas.restore()
        canvas.save()
        canvas.rotate(angle, cx, cy)
        canvas.drawCircle(cx, cy, radius, haloPaint)
        canvas.drawCircle(cx, cy, radius, glowPaint)
        canvas.drawCircle(cx, cy, radius, corePaint)
        canvas.restore()
    }
}
