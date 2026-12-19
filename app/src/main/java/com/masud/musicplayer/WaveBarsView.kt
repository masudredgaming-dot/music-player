package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * Waving colour bars for Now Playing (v2.6). Uses the real Visualizer spectrum through
 * [VisualizerBus] when the phone provides it. If the Visualizer is not available, the
 * bars wave gently in a decorative pattern so the player still feels alive.
 *
 * Paused / Low power: small still bars, no animator. ~30 fps while playing; no allocation
 * in onDraw (all arrays are reused).
 */
class WaveBarsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private companion object {
        const val BARS = 28
        const val TWO_PI = (PI * 2.0).toFloat()
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val bins = FloatArray(24)
    private val shown = FloatArray(BARS)
    private val colors = IntArray(BARS)

    private var colorKey = 0
    private var colorAt = 0L
    private var phase = 0f
    private var lastAt = 0L
    private var playing = false
    private var attached = false

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2400L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastAt < 33L) return@addUpdateListener
            lastAt = now
            phase = it.animatedValue as Float
            val real = VisualizerBus.available
            val n = if (real) VisualizerBus.readSpectrum(bins) else 0
            for (i in 0 until BARS) {
                val target = if (real && n > 0) {
                    val idx = (i * n / BARS).coerceIn(0, n - 1)
                    bins[idx].coerceIn(0f, 1f)
                } else {
                    waveTarget(i)
                }
                shown[i] += (target - shown[i]) * (if (real) 0.55f else 0.30f)
            }
            invalidate()
        }
    }

    /** Decorative fallback wave; not audio data. */
    private fun waveTarget(i: Int): Float {
        val a = sin(phase * TWO_PI * 2f + i * 0.52f)
        val b = sin(phase * TWO_PI + i * 0.23f + 1.1f)
        val envelope = 0.55f + 0.45f * sin(i.toFloat() / (BARS - 1) * PI.toFloat())
        return (0.16f + 0.62f * envelope * (0.5f + 0.5f * a) * (0.55f + 0.35f * abs(b))).coerceIn(0f, 1f)
    }

    fun setPlaying(on: Boolean) {
        if (playing == on) return
        playing = on
        if (!on) {
            for (i in 0 until BARS) shown[i] = 0.12f + 0.05f * abs(sin(i * 0.7f))
        }
        updateRun()
        invalidate()
    }

    private fun updateRun() {
        val lp = try { UserData.lowPower(context) } catch (_: Throwable) { false }
        val run = attached && isShown && playing && !lp
        if (run && !animator.isRunning) {
            lastAt = 0L
            phase = 0f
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

    private fun ensureColors() {
        val now = android.os.SystemClock.uptimeMillis()
        if (colorKey != 0 && now - colorAt < 450L) return
        val p = ThemeManager.palette(context)
        val key = (((p.accent * 31 + p.accent2) * 31 + p.accent3) * 31 + p.accent4) * 31 + (if (p.dark) 1 else 0)
        if (key == colorKey) {
            colorAt = now
            return
        }
        colorKey = key
        colorAt = now
        val base = intArrayOf(
            ThemeManager.lighten(p.accent, 0.18f),
            p.accent2,
            p.accent3,
            p.accent4,
            ThemeManager.lighten(p.accent, 0.36f)
        )
        for (i in 0 until BARS) colors[i] = base[(i * base.size / BARS).coerceIn(0, base.size - 1)]
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        ensureColors()
        val d = resources.displayMetrics.density
        val lp = try { UserData.lowPower(context) } catch (_: Throwable) { false }
        val live = playing && !lp && animator.isRunning
        val gap = 2.6f * d
        val slot = (w - gap * (BARS - 1)) / BARS
        if (slot <= 0f) return
        val radius = minOf(slot / 2f, 3.2f * d)
        for (i in 0 until BARS) {
            val v = if (live) {
                max(0.08f, shown[i].coerceIn(0f, 1f))
            } else {
                (0.11f + 0.05f * abs(sin(i * 0.63f))).coerceIn(0f, 1f)
            }
            val bh = max(radius * 2f, h * v)
            val x = i * (slot + gap)
            rect.set(x, h - bh, x + slot, h)
            paint.color = colors[i]
            paint.alpha = 54
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.alpha = 255
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }
}
