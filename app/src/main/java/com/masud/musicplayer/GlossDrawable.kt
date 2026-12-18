package com.masud.musicplayer

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Soft glass reflection over the Now Playing disc (v2.4). A curved top-left sheen
 * plus a faint bottom light make the record look like polished vinyl under glass.
 */
class GlossDrawable : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var sheen: RadialGradient? = null
    private var lower: LinearGradient? = null
    private var cx = 0f
    private var cy = 0f
    private var r = 0f
    private var key = 0

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val min = minOf(bounds.width(), bounds.height()).toFloat()
        cx = bounds.exactCenterX()
        cy = bounds.exactCenterY()
        r = min * 0.485f
        val k = min.toInt()
        if (r > 0f && k != key) {
            key = k
            sheen = RadialGradient(
                cx - r * 0.42f, cy - r * 0.48f, r * 0.78f,
                intArrayOf(0x55FFFFFF, 0x1AFFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
            lower = LinearGradient(
                cx, cy + r * 0.15f, cx, cy + r,
                intArrayOf(0x00FFFFFF, 0x14FFFFFF), null, Shader.TileMode.CLAMP
            )
        }
    }

    override fun draw(canvas: Canvas) {
        if (r <= 0f) return
        paint.shader = sheen
        canvas.drawCircle(cx, cy, r, paint)
        val l = lower
        if (l != null) {
            paint.shader = l
            canvas.drawCircle(cx, cy, r, paint)
        }
        paint.shader = null
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
