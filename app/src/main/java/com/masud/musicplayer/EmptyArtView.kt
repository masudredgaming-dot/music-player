package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Empty state illustration drawn fully in code (v2.4): a glossy music disc with a
 * floating note and small sparkles. No bitmap, no layout churn. It bobs gently while
 * visible unless Low power mode is on.
 */
class EmptyArtView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val disc = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val note = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val noteLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val spark = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rect = RectF()
    private val path = Path()
    private var phase = 0f
    private var lastAt = 0L
    private var attached = false

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2600L
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastAt < 50L) return@addUpdateListener
            lastAt = now
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        update()
    }

    override fun onDetachedFromWindow() {
        attached = false
        if (animator.isRunning) animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        update()
    }

    private fun update() {
        val run = attached && isShown && !UserData.lowPower(context)
        if (run && !animator.isRunning) {
            lastAt = 0L
            animator.start()
        } else if (!run && animator.isRunning) {
            animator.cancel()
            phase = 0f
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val p = ThemeManager.palette(context)
        val d = resources.displayMetrics.density
        val t = if (UserData.lowPower(context)) 0f else kotlin.math.sin(phase * 2f * Math.PI.toFloat())
        val cx = w / 2f
        val cy = h / 2f + t * 3f * d
        val r = minOf(w, h) * 0.30f

        // Soft halo behind the disc.
        disc.shader = RadialGradient(
            cx, cy, r * 1.9f,
            intArrayOf(ThemeManager.withAlpha(p.accent, 0.26f), ThemeManager.withAlpha(p.accent, 0f)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 1.9f, disc)

        // Glossy disc body.
        disc.shader = RadialGradient(
            cx - r * 0.34f, cy - r * 0.40f, r * 1.7f,
            intArrayOf(
                ThemeManager.lighten(p.accent, 0.62f),
                p.accent,
                ThemeManager.blend(p.accent, 0xFF14101F.toInt(), 0.62f)
            ),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, disc)

        // Grooves.
        ring.color = 0x33FFFFFF
        ring.strokeWidth = 1.4f * d
        for (i in 1..3) {
            canvas.drawCircle(cx, cy, r * (0.32f + i * 0.17f), ring)
        }
        // Label.
        disc.shader = null
        disc.color = ThemeManager.withAlpha(p.cardTop, 0.92f)
        canvas.drawCircle(cx, cy, r * 0.30f, disc)
        disc.color = p.accent
        canvas.drawCircle(cx, cy, r * 0.10f, disc)
        // Specular highlight.
        disc.color = 0x66FFFFFF
        rect.set(cx - r * 0.62f, cy - r * 0.66f, cx - r * 0.25f, cy - r * 0.47f)
        canvas.save()
        canvas.rotate(-28f, cx - r * 0.44f, cy - r * 0.56f)
        canvas.drawOval(rect, disc)
        canvas.restore()

        // Floating music note beside the disc.
        val nx = cx + r * 0.95f
        val ny = cy - r * 0.70f + t * 4f * d
        note.color = ThemeManager.lighten(p.accent, 0.35f)
        noteLine.color = ThemeManager.lighten(p.accent, 0.35f)
        noteLine.strokeWidth = 3.2f * d
        rect.set(nx - 7f * d, ny - 4f * d, nx + 2f * d, ny + 5f * d)
        canvas.save()
        canvas.rotate(-18f, nx - 2f * d, ny + 2f * d)
        canvas.drawOval(rect, note)
        canvas.restore()
        path.reset()
        path.moveTo(nx + 1.2f * d, ny + 0.5f * d)
        path.lineTo(nx + 1.2f * d, ny - 15f * d)
        path.lineTo(nx + 10f * d, ny - 11f * d)
        path.lineTo(nx + 10f * d, ny - 7f * d)
        path.lineTo(nx + 3.6f * d, ny - 9.6f * d)
        canvas.drawPath(path, noteLine)

        // Sparkles.
        spark.color = ThemeManager.withAlpha(ThemeManager.lighten(p.accent, 0.55f), 0.85f)
        val s = 2.2f * d
        val sx = cx - r * 1.25f
        val sy = cy - r * 0.35f + t * 2.4f * d
        canvas.drawCircle(sx, sy, s, spark)
        canvas.drawCircle(sx + 12f * d, sy + 16f * d, s * 0.65f, spark)
        canvas.drawCircle(cx + r * 0.45f, cy + r * 1.15f, s * 0.8f, spark)
    }
}
