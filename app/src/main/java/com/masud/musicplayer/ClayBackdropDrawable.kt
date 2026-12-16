package com.masud.musicplayer

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Layered live page background used under every screen.
 *
 *  - multi-colour gradient from the Design Studio accent and the light/dark mode;
 *  - drifting soft colour blobs (accent, lighter accent, deep accent and two hue-shifted
 *    companion colours);
 *  - a fine dot texture drawn from one tiny cached bitmap;
 *  - a soft vignette that follows the Clay depth slider.
 *
 * Shaders and the dot bitmap are built only on size or theme change. onDraw makes no
 * allocations. The ticker stops when the drawable is not visible (screen hidden).
 */
class ClayBackdropDrawable : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val texturePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var palette: ThemeManager.Palette? = null
    private var fromPalette: ThemeManager.Palette? = null
    private var toPalette: ThemeManager.Palette? = null
    private var morph = 1f
    private var animator: ValueAnimator? = null

    private var w = 0f
    private var h = 0f
    private var time = 0f
    private var visible = false

    private var bgShader: LinearGradient? = null
    private var vignette: RadialGradient? = null
    private var dotShader: BitmapShader? = null
    private var dotBitmap: Bitmap? = null

    private class Blob(
        var x: Float, var y: Float, var r: Float,
        var swingX: Float, var swingY: Float,
        var speedX: Float, var speedY: Float, var phase: Float,
        var color: Int
    )

    private val blobs = ArrayList<Blob>(7)
    private var blobShaders = arrayOfNulls<RadialGradient>(7)
    private var dotAlpha = 24

    private val tick = object : Runnable {
        override fun run() {
            if (!visible) return
            time += 0.045f
            if (time > 6283f) time = 0f
            invalidateSelf()
            scheduleSelf(this, 33L)
        }
    }

    fun setPalette(newPalette: ThemeManager.Palette, animate: Boolean) {
        animator?.cancel()
        animator = null
        val old = palette
        palette = newPalette
        if (old != null && animate && (old.accent != newPalette.accent || old.dark != newPalette.dark)) {
            fromPalette = old
            toPalette = newPalette
            morph = 0f
            val a = ValueAnimator.ofFloat(0f, 1f)
            a.duration = 420L
            a.addUpdateListener {
                morph = it.animatedValue as Float
                rebuildShaders(ThemeManager.mixPalette(fromPalette!!, toPalette!!, morph))
                invalidateSelf()
            }
            a.start()
            animator = a
        } else {
            fromPalette = null
            toPalette = null
            morph = 1f
        }
        rebuildGeometry(newPalette)
        rebuildShaders(newPalette)
        invalidateSelf()
    }

    private fun rebuildGeometry(p: ThemeManager.Palette) {
        if (w <= 0f || h <= 0f) return
        blobs.clear()
        val deep = p.dark
        val hueA = ThemeManager.shiftHue(p.accent, 42f, 0.95f)
        val hueB = ThemeManager.shiftHue(p.accent, -46f, 0.92f)
        val scale = 0.86f + p.elevation * 0.022f
        val a1 = if (deep) 0.34f else 0.26f
        blobs.add(Blob(w * 0.12f, h * 0.10f, w * 1.10f * scale, w * 0.08f, h * 0.05f, 0.55f, 0.42f, 0.0f, ThemeManager.withAlpha(p.accent, a1)))
        blobs.add(Blob(w * 0.95f, h * 0.26f, w * 0.92f * scale, w * 0.07f, h * 0.06f, 0.48f, 0.36f, 1.3f, ThemeManager.withAlpha(ThemeManager.lighten(p.accent, 0.32f), a1 * 0.72f)))
        blobs.add(Blob(w * 0.42f, h * 0.92f, w * 1.05f * scale, w * 0.09f, h * 0.05f, 0.62f, 0.47f, 2.4f, ThemeManager.withAlpha(p.accentDeep, a1 * 0.85f)))
        blobs.add(Blob(w * 0.82f, h * 0.72f, w * 0.74f * scale, w * 0.06f, h * 0.06f, 0.40f, 0.52f, 3.1f, ThemeManager.withAlpha(hueA, a1 * 0.55f)))
        blobs.add(Blob(w * 0.20f, h * 0.58f, w * 0.68f * scale, w * 0.05f, h * 0.05f, 0.44f, 0.58f, 4.0f, ThemeManager.withAlpha(hueB, a1 * 0.50f)))
        blobs.add(Blob(w * 0.55f, h * 0.34f, w * 0.50f * scale, w * 0.05f, h * 0.04f, 0.70f, 0.61f, 5.2f, ThemeManager.withAlpha(Color.WHITE, if (deep) 0.045f else 0.20f)))
        blobs.add(Blob(w * 0.72f, h * 0.05f, w * 0.42f * scale, w * 0.04f, h * 0.04f, 0.66f, 0.50f, 0.7f, ThemeManager.withAlpha(ThemeManager.lighten(p.accent, 0.45f), a1 * 0.40f)))
    }

    private fun rebuildShaders(p: ThemeManager.Palette) {
        if (w <= 0f || h <= 0f) return
        val mid = ThemeManager.blend(p.bgTop, p.accent, if (p.dark) 0.17f else 0.11f)
        bgShader = LinearGradient(
            0f, 0f, w * 0.25f, h,
            intArrayOf(p.bgTop, mid, p.bgBottom),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        val edge = if (p.dark) Color.BLACK else ThemeManager.blend(p.accent, Color.BLACK, 0.45f)
        val strength = if (p.dark) (0.32f + p.elevation * 0.035f) else (0.08f + p.elevation * 0.016f)
        vignette = RadialGradient(
            w * 0.5f, h * 0.44f, max(w, h) * 0.80f,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, ThemeManager.withAlpha(edge, strength.coerceAtMost(0.75f))),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP
        )
        if (blobs.isNotEmpty()) {
            val arr = arrayOfNulls<RadialGradient>(blobs.size)
            for (i in blobs.indices) {
                val b = blobs[i]
                val r = b.r
                arr[i] = RadialGradient(
                    0f, 0f, r,
                    intArrayOf(b.color, ThemeManager.withAlpha(b.color, 0f)),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            blobShaders = arr
        }
        ensureDots(p)
    }

    private var dotDark: Boolean? = null

    private fun ensureDots(p: ThemeManager.Palette) {
        if (dotShader != null && dotDark == p.dark && dotBitmap != null) {
            dotAlpha = if (p.dark) 30 else 20
            return
        }
        dotDark = p.dark
        val size = 48
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val dp = Paint(Paint.ANTI_ALIAS_FLAG)
        val dotColor = if (p.dark) Color.WHITE else ThemeManager.blend(p.accent, Color.BLACK, 0.35f)
        dp.color = ThemeManager.withAlpha(dotColor, 46f / 255f)
        c.drawCircle(8f, 9f, 1.4f, dp)
        c.drawCircle(31f, 22f, 1.1f, dp)
        c.drawCircle(19f, 39f, 1.25f, dp)
        dp.color = ThemeManager.withAlpha(dotColor, 26f / 255f)
        c.drawCircle(41f, 42f, 0.9f, dp)
        c.drawCircle(24f, 5f, 0.8f, dp)
        dotBitmap = bmp
        val shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val d = p.radiusDp
        val scale = (densityHint / 2f).coerceIn(0.8f, 2.2f)
        val m = Matrix()
        m.setScale(scale, scale)
        shader.setLocalMatrix(m)
        dotShader = shader
        dotAlpha = if (p.dark) 30 else 20
    }

    private var densityHint = 1f

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        w = bounds.width().toFloat()
        h = bounds.height().toFloat()
        val p = palette ?: return
        rebuildGeometry(p)
        rebuildShaders(p)
    }

    fun setDensity(density: Float) {
        densityHint = density
        dotShader = null
        dotBitmap?.recycle()
        dotBitmap = null
    }

    override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        val changed = super.setVisible(visible, restart)
        this.visible = visible
        unscheduleSelf(tick)
        if (visible) scheduleSelf(tick, 33L)
        return changed
    }

    override fun draw(canvas: Canvas) {
        val p = palette ?: return
        if (w <= 0f || h <= 0f) return
        val mix: ThemeManager.Palette? = if (fromPalette != null && toPalette != null && morph < 1f) {
            ThemeManager.mixPalette(fromPalette!!, toPalette!!, morph)
        } else null

        paint.alpha = 255
        paint.shader = bgShader
        canvas.drawRect(0f, 0f, w, h, paint)

        var i = 0
        while (i < blobs.size) {
            val b = blobs[i]
            val sh = blobShaders.getOrNull(i)
            if (sh != null) {
                val cx = b.x + sin(time * b.speedX + b.phase) * b.swingX
                val cy = b.y + cos(time * b.speedY + b.phase * 1.7f) * b.swingY
                canvas.save()
                canvas.translate(cx, cy)
                paint.shader = sh
                paint.alpha = if (mix != null) 220 else 255
                canvas.drawCircle(0f, 0f, b.r, paint)
                canvas.restore()
            }
            i++
        }

        val ds = dotShader
        if (ds != null) {
            texturePaint.shader = ds
            texturePaint.alpha = dotAlpha
            canvas.drawRect(0f, 0f, w, h, texturePaint)
        }

        paint.alpha = 255
        paint.shader = vignette
        canvas.drawRect(0f, 0f, w, h, paint)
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
