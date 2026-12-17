package com.masud.musicplayer

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Glossy 3D sphere (v2.3). A radial gradient is bright at the top-left and dark at the
 * bottom-right, with a soft drop shadow below and a small specular highlight, so round
 * icons and discs look like solid balls that float above the card.
 */
class SphereDrawable(
    private val light: Int,
    private val base: Int,
    private val dark: Int
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var shader: RadialGradient? = null
    private var shadowShader: RadialGradient? = null
    private var shaderKey = 0
    private var cx = 0f
    private var cy = 0f

    override fun onBoundsChange(bounds: Rect) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        val min = minOf(w, h)
        cx = bounds.left + w / 2f
        cy = bounds.top + h / 2f
        if (min <= 0f) return
        val r = min * 0.43f
        val key = min.toInt() * 131 + light
        if (key != shaderKey || shader == null) {
            shader = RadialGradient(
                cx - r * 0.34f, cy - r * 0.40f, r * 1.72f,
                intArrayOf(light, base, dark), floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            shadowShader = RadialGradient(
                cx, cy + r * 0.82f, r * 0.95f,
                intArrayOf(0x66000000, 0x2E000000, 0x00000000), floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            shaderKey = key
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val min = minOf(b.width(), b.height()).toFloat()
        val r = min * 0.43f
        // Soft drop shadow below the ball.
        shadowPaint.shader = shadowShader
        canvas.drawOval(cx - r * 0.92f, cy + r * 0.28f, cx + r * 0.92f, cy + r * 1.36f, shadowPaint)
        // Sphere body.
        paint.shader = shader
        paint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, r, paint)
        // Thin bright rim on the lit side.
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = maxOf(1.5f, min * 0.018f)
        paint.color = 0x55FFFFFF
        canvas.drawCircle(cx, cy, r - paint.strokeWidth * 0.5f, paint)
        // Specular highlight, top-left.
        paint.style = Paint.Style.FILL
        paint.color = 0x70FFFFFF
        val hx = cx - r * 0.40f
        val hy = cy - r * 0.48f
        rect.set(hx - r * 0.24f, hy - r * 0.13f, hx + r * 0.24f, hy + r * 0.13f)
        canvas.save()
        canvas.rotate(-28f, hx, hy)
        canvas.drawOval(rect, paint)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        shadowPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        shadowPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        fun accent(accent: Int): SphereDrawable = SphereDrawable(
            ThemeManager.lighten(accent, 0.62f),
            accent,
            ThemeManager.blend(accent, 0xFF14101F.toInt(), 0.55f)
        )
    }
}
