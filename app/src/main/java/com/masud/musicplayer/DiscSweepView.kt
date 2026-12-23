package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator

/**
 * Glass reflection sweep over the Now Playing record (v2.6). A soft diagonal band of
 * light glides across the disc while music plays. It is an overlay above the rotating
 * vinyl, so the reflection stays upright. Low power or paused shows one still highlight.
 */
class DiscSweepView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private var shader: LinearGradient? = null
    private var cx = 0f
    private var cy = 0f
    private var r = 0f
    private var band = 0f
    private var progress = 0.64f
    private var playing = false
    private var attached = false
    private var lastAt = 0L

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = MotionSpec.SWEEP_PERIOD_MS
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastAt < 33L) return@addUpdateListener
            lastAt = now
            progress = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setPlaying(on: Boolean) {
        if (playing == on) return
        playing = on
        updateRun()
        invalidate()
    }

    private fun updateRun() {
        val lp = try { UserData.lowPower(context) } catch (_: Throwable) { false }
        val run = attached && isShown && playing && !lp
        if (run && !animator.isRunning) {
            lastAt = 0L
            animator.start()
        } else if (!run && animator.isRunning) {
            animator.cancel()
            progress = 0.64f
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
        cx = w / 2f
        cy = h / 2f
        r = minOf(w, h) / 2f * 0.985f
        band = r * 0.42f
        clip.reset()
        if (r > 0f) clip.addCircle(cx, cy, r, Path.Direction.CW)
        shader = if (r > 0f) {
            LinearGradient(
                -band, 0f, band, 0f,
                intArrayOf(0x00FFFFFF, 0x3EFFFFFF, 0x30FFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 0.34f, 0.60f, 1f), Shader.TileMode.CLAMP
            )
        } else null
    }

    override fun onDraw(canvas: Canvas) {
        val sh = shader ?: return
        if (r <= 0f) return
        val lp = try { UserData.lowPower(context) } catch (_: Throwable) { false }
        val pos = if (playing && !lp && animator.isRunning) progress else 0.64f
        val sweepX = cx - r * 1.55f + pos * r * 3.10f
        canvas.save()
        canvas.clipPath(clip)
        canvas.save()
        canvas.rotate(-24f, cx, cy)
        canvas.translate(sweepX, cy)
        paint.shader = sh
        rect.set(-band, -r * 1.1f, band, r * 1.1f)
        canvas.drawRect(rect, paint)
        canvas.restore()
        canvas.restore()
        paint.shader = null
    }
}
