package com.masud.musicplayer

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * Live equalizer curve. Draws the real band levels from [AudioFx] as a smooth glowing line
 * with soft fill and a dot per band. When [interactive] is on, a finger drags the curve
 * directly: the nearest band follows the finger and writes the real effect level.
 */
class EqCurveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var interactive: Boolean = false
    var onChanged: (() -> Unit)? = null

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.6f * resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
    }
    private val path = Path()

    private fun padX(): Float = 14f * resources.displayMetrics.density
    private fun padY(): Float = 12f * resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        try {
            drawCurve(canvas)
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "EqCurveView draw")
        }
    }

    private fun drawCurve(canvas: Canvas) {
        val p = ThemeManager.palette(context)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        grid.color = ThemeManager.withAlpha(p.cardStroke, 0.85f)
        canvas.drawLine(0f, h / 2f, w, h / 2f, grid)

        val count = AudioFx.bandCount().coerceAtLeast(1)
        val minDb = AudioFx.bandMinDb().toFloat()
        val maxDb = AudioFx.bandMaxDb().toFloat()
        val span = (maxDb - minDb).takeIf { it > 0f } ?: 1f
        val padX = padX()
        val padY = padY()
        val usable = (w - padX * 2f).coerceAtLeast(1f)
        val step = if (count > 1) usable / (count - 1) else usable

        fun yFor(db: Float): Float {
            val norm = ((db - minDb) / span).coerceIn(0f, 1f)
            return h - padY - norm * (h - padY * 2f)
        }

        path.reset()
        for (i in 0 until count) {
            val x = padX + step * i
            val y = yFor(AudioFx.bandLevelDb(i))
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        line.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(
            ThemeManager.lighten(p.accent, 0.25f), p.accent, p.accentDeep
        ), null, Shader.TileMode.CLAMP)
        line.color = p.accent
        canvas.drawPath(path, line)

        val area = Path(path)
        area.lineTo(padX + step * (count - 1), h)
        area.lineTo(padX, h)
        area.close()
        fill.shader = LinearGradient(0f, 0f, 0f, h,
            ThemeManager.withAlpha(p.accent, 0.38f), ThemeManager.withAlpha(p.accent, 0.02f),
            Shader.TileMode.CLAMP)
        canvas.drawPath(area, fill)

        dot.color = p.accent
        val d = resources.displayMetrics.density
        for (i in 0 until count) {
            val x = padX + step * i
            val y = yFor(AudioFx.bandLevelDb(i))
            glow.shader = RadialGradient(
                x, y, 13f * d,
                intArrayOf(ThemeManager.withAlpha(p.accent, 0.45f), ThemeManager.withAlpha(p.accent, 0f)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(x, y, 13f * d, glow)
            canvas.drawCircle(x, y, 4.4f * d, dot)
        }
        glow.shader = null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return false
        if (!AudioFx.equalizerSupported) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                try {
                    val count = AudioFx.bandCount().coerceAtLeast(1)
                    val w = width.toFloat()
                    val h = height.toFloat()
                    if (w <= 0f || h <= 0f) return true
                    val padX = padX()
                    val padY = padY()
                    val usable = (w - padX * 2f).coerceAtLeast(1f)
                    val step = if (count > 1) usable / (count - 1) else usable
                    val idx = if (count <= 1) 0 else ((event.x - padX) / step).toInt().coerceIn(0, count - 1)
                    val minDb = AudioFx.bandMinDb().toFloat()
                    val maxDb = AudioFx.bandMaxDb().toFloat()
                    val span = (maxDb - minDb).takeIf { it > 0f } ?: 1f
                    val norm = ((h - padY - event.y) / (h - padY * 2f)).coerceIn(0f, 1f)
                    val db = minDb + norm * span
                    AudioFx.setBandLevelMb(idx, (db * 100f).toInt())
                    parent?.requestDisallowInterceptTouchEvent(true)
                    onChanged?.invoke()
                    invalidate()
                } catch (t: Throwable) {
                    CrashLog.handled(context, t, "EqCurveView touch")
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                onChanged?.invoke()
                return true
            }
        }
        return false
    }

    fun refresh() = invalidate()
}
