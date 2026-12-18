package com.masud.musicplayer

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import kotlin.math.min

/**
 * Gradient initial avatar for songs without cover art (v2.4). It uses the same glossy
 * sphere as the collection icons plus a crisp bold initial, so artwork rows never show
 * a plain grey placeholder.
 */
class AvatarDrawable(initial: String, accent: Int) : Drawable() {

    private val letter: String = initial.trim().take(1).uppercase().ifEmpty { "♪" }
    private val sphere = SphereDrawable.accent(accent)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setShadowLayer(0f, 0f, 0f, 0)
    }

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        sphere.setBounds(bounds)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        sphere.draw(canvas)
        val min = min(b.width(), b.height()).toFloat()
        textPaint.textSize = min * 0.42f
        val fm = textPaint.fontMetrics
        val baseline = b.exactCenterY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(letter, b.exactCenterX(), baseline, textPaint)
    }

    override fun setAlpha(alpha: Int) {
        sphere.alpha = alpha
        textPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        sphere.colorFilter = colorFilter
        textPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
