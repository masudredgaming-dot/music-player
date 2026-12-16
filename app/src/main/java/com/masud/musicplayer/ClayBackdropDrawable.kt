package com.masud.musicplayer

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.max

/**
 * Layered page background used under every screen (v2.0: fixed, clean colours).
 *
 *  - soft static gradient from the Design Studio accent and the light/dark mode;
 *  - a few fixed soft colour blobs (accent, lighter accent, deep accent and two companion
 *    colours) that never move or spin;
 *  - a fine dot texture drawn from one tiny cached bitmap;
 *  - a soft vignette that follows the Clay depth slider.
 *
 * Shaders and the dot bitmap are built only on size, theme or accent change. onDraw makes
 * no allocations and there is no ticker, so the background costs nothing while scrolling.
 */
class ClayBackdropDrawable : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val texturePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ribbonPath = Path()
    private val ribbonPath2 = Path()
    private var ribbonShader: LinearGradient? = null
    private var ribbonShader2: LinearGradient? = null
    private var palette: ThemeManager.Palette? = null

    private var w = 0f
    private var h = 0f

    private var bgShader: LinearGradient? = null
    private var vignette: RadialGradient? = null
    private var dotShader: BitmapShader? = null
    private var dotBitmap: Bitmap? = null

    private class Blob(
        var x: Float, var y: Float, var r: Float,
        var color: Int
    )

    private val blobs = ArrayList<Blob>(6)
    private var blobShaders = arrayOfNulls<RadialGradient>(6)
    private var dotAlpha = 24

    fun setPalette(newPalette: ThemeManager.Palette, animate: Boolean) {
        // Colours change at once; there is no moving colour animation any more.
        palette = newPalette
        rebuildGeometry(newPalette)
        rebuildShaders(newPalette)
        invalidateSelf()
    }

    private fun rebuildGeometry(p: ThemeManager.Palette) {
        if (w <= 0f || h <= 0f) return
        blobs.clear()
        val deep = p.dark
        val hueA = ThemeManager.shiftHue(p.accent, -24f, 0.95f)
        val hueB = ThemeManager.shiftHue(p.accent, 26f, 0.92f)
        val scale = 0.86f + p.elevation * 0.022f
        val a1 = if (deep) 0.20f else 0.13f
        blobs.add(Blob(w * 0.12f, h * 0.10f, w * 1.10f * scale, ThemeManager.withAlpha(p.accent, a1)))
        blobs.add(Blob(w * 0.95f, h * 0.26f, w * 0.92f * scale, ThemeManager.withAlpha(ThemeManager.lighten(p.accent, 0.32f), a1 * 0.66f)))
        blobs.add(Blob(w * 0.42f, h * 0.94f, w * 1.05f * scale, ThemeManager.withAlpha(p.accentDeep, a1 * 0.72f)))
        blobs.add(Blob(w * 0.84f, h * 0.74f, w * 0.74f * scale, ThemeManager.withAlpha(hueA, a1 * 0.42f)))
        blobs.add(Blob(w * 0.18f, h * 0.62f, w * 0.68f * scale, ThemeManager.withAlpha(hueB, a1 * 0.38f)))
        blobs.add(Blob(w * 0.58f, h * 0.36f, w * 0.50f * scale, ThemeManager.withAlpha(Color.WHITE, if (deep) 0.035f else 0.16f)))
    }

    private fun rebuildShaders(p: ThemeManager.Palette) {
        if (w <= 0f || h <= 0f) return
        val mid = ThemeManager.blend(p.bgTop, p.accent, if (p.dark) 0.14f else 0.08f)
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
                arr[i] = RadialGradient(
                    0f, 0f, b.r,
                    intArrayOf(b.color, ThemeManager.withAlpha(b.color, 0f)),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            blobShaders = arr
        }
        buildRibbons(p)
        ensureDots(p)
    }

    /** Static pink ribbon shapes: soft waves across the page, no motion. */
    private fun buildRibbons(p: ThemeManager.Palette) {
        val c1 = ThemeManager.withAlpha(p.accent, if (p.dark) 0.30f else 0.16f)
        val c2 = ThemeManager.withAlpha(ThemeManager.lighten(p.accent, 0.40f), if (p.dark) 0.18f else 0.10f)
        val none = ThemeManager.withAlpha(p.accent, 0f)
        ribbonPath.reset()
        ribbonPath.moveTo(-w * 0.10f, h * 0.56f)
        ribbonPath.cubicTo(w * 0.30f, h * 0.44f, w * 0.62f, h * 0.72f, w * 1.10f, h * 0.58f)
        ribbonPath.lineTo(w * 1.10f, h * 0.70f)
        ribbonPath.cubicTo(w * 0.62f, h * 0.86f, w * 0.30f, h * 0.58f, -w * 0.10f, h * 0.72f)
        ribbonPath.close()
        ribbonShader = LinearGradient(
            0f, 0f, w, 0f, intArrayOf(none, c1, c2, none), floatArrayOf(0f, 0.30f, 0.68f, 1f), Shader.TileMode.CLAMP
        )
        ribbonPath2.reset()
        ribbonPath2.moveTo(-w * 0.10f, h * 0.20f)
        ribbonPath2.cubicTo(w * 0.34f, h * 0.12f, w * 0.58f, h * 0.30f, w * 1.10f, h * 0.18f)
        ribbonPath2.lineTo(w * 1.10f, h * 0.25f)
        ribbonPath2.cubicTo(w * 0.58f, h * 0.38f, w * 0.34f, h * 0.20f, -w * 0.10f, h * 0.29f)
        ribbonPath2.close()
        ribbonShader2 = LinearGradient(
            0f, 0f, w, 0f, intArrayOf(none, c2, c1, none), floatArrayOf(0f, 0.34f, 0.72f, 1f), Shader.TileMode.CLAMP
        )
    }

    private var dotDark: Boolean? = null

    private fun ensureDots(p: ThemeManager.Palette) {
        if (dotShader != null && dotDark == p.dark && dotBitmap != null) {
            dotAlpha = if (p.dark) 26 else 18
            return
        }
        dotDark = p.dark
        val size = 48
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val dp = Paint(Paint.ANTI_ALIAS_FLAG)
        val dotColor = if (p.dark) Color.WHITE else ThemeManager.blend(p.accent, Color.BLACK, 0.35f)
        dp.color = ThemeManager.withAlpha(dotColor, 40f / 255f)
        c.drawCircle(8f, 9f, 1.4f, dp)
        c.drawCircle(31f, 22f, 1.1f, dp)
        c.drawCircle(19f, 39f, 1.25f, dp)
        dp.color = ThemeManager.withAlpha(dotColor, 22f / 255f)
        c.drawCircle(41f, 42f, 0.9f, dp)
        c.drawCircle(24f, 5f, 0.8f, dp)
        dotBitmap = bmp
        val shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val scale = (densityHint / 2f).coerceIn(0.8f, 2.2f)
        val m = Matrix()
        m.setScale(scale, scale)
        shader.setLocalMatrix(m)
        dotShader = shader
        dotAlpha = if (p.dark) 26 else 18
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
        // Static background: nothing to start or stop when the screen changes.
        return super.setVisible(visible, restart)
    }

    override fun draw(canvas: Canvas) {
        val p = palette ?: return
        if (w <= 0f || h <= 0f) return

        paint.alpha = 255
        paint.shader = bgShader
        canvas.drawRect(0f, 0f, w, h, paint)

        var i = 0
        while (i < blobs.size) {
            val b = blobs[i]
            val sh = blobShaders.getOrNull(i)
            if (sh != null) {
                canvas.save()
                canvas.translate(b.x, b.y)
                paint.shader = sh
                paint.alpha = 255
                canvas.drawCircle(0f, 0f, b.r, paint)
                canvas.restore()
            }
            i++
        }

        val rs = ribbonShader
        if (rs != null) {
            ribbonPaint.shader = rs
            ribbonPaint.alpha = 255
            canvas.drawPath(ribbonPath, ribbonPaint)
        }
        val rs2 = ribbonShader2
        if (rs2 != null) {
            ribbonPaint.shader = rs2
            ribbonPaint.alpha = 255
            canvas.drawPath(ribbonPath2, ribbonPaint)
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
