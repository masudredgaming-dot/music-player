package com.masud.musicplayer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * Live accent aurora layered above the page backdrop: drifting radial blobs in the accent
 * colour, two hue-shifted companion colours, and a glowing accent edge at the top. All
 * shaders are cached in refresh(); onDraw allocates nothing and the ticker stops as soon as
 * the view is not visible.
 */
class AuroraView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobs = ArrayList<Blob>(6)
    private var blobShaders = arrayOfNulls<RadialGradient>(6)
    private var topLine: LinearGradient? = null
    private var time = 0f
    private var running = false
    private var active = true
    private var darkTheme = true

    private class Blob(var x: Float, var y: Float, var r: Float, var sx: Float, var sy: Float, var phase: Float, var color: Int)

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            time += 0.010f
            if (time > 1000f) time = 0f
            invalidate()
            postOnAnimation(this)
        }
    }

    /** Stops drawing work when a screen is not in front (onStop). */
    fun setActive(on: Boolean) {
        active = on
        updateRunning()
    }

    /** Rebuilds blob and edge shaders after a theme, accent or size change. */
    fun refresh() {
        val p = ThemeManager.palette(context)
        val w = width.toFloat().takeIf { it > 0f } ?: resources.displayMetrics.widthPixels.toFloat()
        val h = height.toFloat().takeIf { it > 0f } ?: (resources.displayMetrics.heightPixels * 0.8f)
        val accent = p.accent
        darkTheme = p.dark
        topLine = LinearGradient(
            0f, 0f, w, 0f,
            intArrayOf(Color.TRANSPARENT, ThemeManager.withAlpha(accent, if (p.dark) 0.60f else 0.35f), ThemeManager.withAlpha(ThemeManager.lighten(accent, 0.4f), 0.55f), Color.TRANSPARENT),
            floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP
        )
        blobs.clear()
        val k = if (p.dark) 1f else 0.72f
        blobs.add(Blob(w * 0.16f, h * 0.10f, w * 0.78f, 0.40f, 26f, 17f, ThemeManager.withAlpha(accent, 0.26f * k)))
        blobs.add(Blob(w * 0.90f, h * 0.28f, w * 0.66f, 0.32f, 19f, 26f, ThemeManager.withAlpha(ThemeManager.lighten(accent, 0.34f), 0.20f * k)))
        blobs.add(Blob(w * 0.48f, h * 0.80f, w * 0.78f, 0.34f, 23f, 31f, ThemeManager.withAlpha(p.accentDeep, 0.22f * k)))
        blobs.add(Blob(w * 0.82f, h * 0.66f, w * 0.56f, 0.26f, 16f, 21f, ThemeManager.withAlpha(ThemeManager.shiftHue(accent, 40f), 0.15f * k)))
        blobs.add(Blob(w * 0.18f, h * 0.55f, w * 0.52f, 0.24f, 14f, 35f, ThemeManager.withAlpha(ThemeManager.shiftHue(accent, -45f), 0.14f * k)))
        blobs.add(Blob(w * 0.60f, h * 0.44f, w * 0.38f, 0.20f, 28f, 13f, ThemeManager.withAlpha(Color.WHITE, if (p.dark) 0.045f else 0.16f)))
        val arr = arrayOfNulls<RadialGradient>(blobs.size)
        for (i in blobs.indices) {
            val b = blobs[i]
            arr[i] = RadialGradient(
                0f, 0f, b.r,
                intArrayOf(b.color, ThemeManager.withAlpha(b.color, 0f)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
        }
        blobShaders = arr
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        refresh()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateRunning()
    }

    override fun onDetachedFromWindow() {
        running = false
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateRunning()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateRunning()
    }

    private fun updateRunning() {
        val should = active && isAttachedToWindow && windowVisibility == VISIBLE && visibility == VISIBLE
        if (should && !running) {
            running = true
            postOnAnimation(ticker)
        } else if (!should && running) {
            running = false
            removeCallbacks(ticker)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        var i = 0
        while (i < blobs.size) {
            val b = blobs[i]
            val sh = blobShaders.getOrNull(i)
            if (sh != null) {
                val dx = sin(time * b.sx + b.phase) * 30f * d
                val dy = cos(time * b.sy + b.phase * 1.7f) * 24f * d
                canvas.save()
                canvas.translate(b.x + dx, b.y + dy)
                paint.shader = sh
                paint.alpha = 255
                canvas.drawCircle(0f, 0f, b.r, paint)
                canvas.restore()
            }
            i++
        }
        val line = topLine
        if (line != null) {
            paint.shader = line
            paint.alpha = 255
            canvas.drawRect(0f, 0f, w, (if (darkTheme) 2.5f else 2f) * d, paint)
        }
        paint.shader = null
    }
}
