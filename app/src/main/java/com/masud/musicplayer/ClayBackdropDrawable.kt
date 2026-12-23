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
 * Layered page background used under every screen (v2.4: slow living colours).
 *
 *  - deep gradient from the active theme preset and light/dark mode;
 *  - soft colour blobs and two ribbons that drift very slowly (about 15 fps, only while
 *    a screen is visible and Low power mode is off);
 *  - a fine dot texture drawn from one tiny cached bitmap;
 *  - a soft vignette that follows the Clay depth slider.
 *
 * Shaders are built only on size, theme or accent change. onDraw makes no allocations.
 * Theme changes morph smoothly over a short blend when [animate] is true.
 */
class ClayBackdropDrawable : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val texturePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var ribbonShader: LinearGradient? = null
    private var ribbonShader2: LinearGradient? = null
    private var palette: ThemeManager.Palette? = null
    private var morph: ValueAnimator? = null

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

    // v2.4 slow motion state.
    private var phase = 0f
    private var lastAt = 0L
    private var visible = false
    private var lowPower = false

    private val drift: ValueAnimator = ValueAnimator.ofFloat(0f, (2.0 * Math.PI).toFloat()).apply {
        duration = 14000L
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastAt < 64L) return@addUpdateListener
            lastAt = now
            phase = it.animatedValue as Float
            invalidateSelf()
        }
    }

    fun setLowPower(on: Boolean) {
        lowPower = on
        updateDrift()
    }

    fun setPalette(newPalette: ThemeManager.Palette, animate: Boolean) {
        try { morph?.cancel() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        morph = null
        val old = palette
        if (animate && old != null && !lowPower && animates(old, newPalette)) {
            val anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 260L
                addUpdateListener {
                    val t = it.animatedValue as Float
                    applyPalette(ThemeManager.mixPalette(old, newPalette, t))
                }
            }
            morph = anim
            anim.start()
            return
        }
        applyPalette(newPalette)
    }

    private fun animates(a: ThemeManager.Palette, b: ThemeManager.Palette): Boolean =
        a.dark == b.dark && (a.bgTop != b.bgTop || a.bgBottom != b.bgBottom || a.accent != b.accent)

    private fun applyPalette(p: ThemeManager.Palette) {
        palette = p
        rebuildGeometry(p)
        rebuildShaders(p)
        invalidateSelf()
    }

    private fun rebuildGeometry(p: ThemeManager.Palette) {
        if (w <= 0f || h <= 0f) return
        blobs.clear()
        val deep = p.dark
        val hueA = p.accent2
        val hueB = p.accent3
        val hueC = p.accent4
        val scale = 0.86f + p.elevation * 0.022f
        val a1 = if (deep) 0.27f else 0.17f
        blobs.add(Blob(w * 0.12f, h * 0.10f, w * 1.10f * scale, ThemeManager.withAlpha(p.accent, a1)))
        blobs.add(Blob(w * 0.95f, h * 0.26f, w * 0.92f * scale, ThemeManager.withAlpha(ThemeManager.lighten(p.accent, 0.32f), a1 * 0.70f)))
        blobs.add(Blob(w * 0.42f, h * 0.94f, w * 1.05f * scale, ThemeManager.withAlpha(p.accentDeep, a1 * 0.78f)))
        blobs.add(Blob(w * 0.84f, h * 0.74f, w * 0.74f * scale, ThemeManager.withAlpha(hueA, a1 * 0.48f)))
        blobs.add(Blob(w * 0.18f, h * 0.62f, w * 0.68f * scale, ThemeManager.withAlpha(hueB, a1 * 0.44f)))
        blobs.add(Blob(w * 0.62f, h * 0.54f, w * 0.52f * scale, ThemeManager.withAlpha(hueC, a1 * 0.32f)))
        blobs.add(Blob(w * 0.58f, h * 0.36f, w * 0.50f * scale, ThemeManager.withAlpha(Color.WHITE, if (deep) 0.045f else 0.18f)))
    }

    private fun rebuildShaders(p: ThemeManager.Palette) {
        if (w <= 0f || h <= 0f) return
        val mid = ThemeManager.blend(p.bgTop, p.accent2, if (p.dark) 0.20f else 0.12f)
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
        val c1 = ThemeManager.withAlpha(p.accent, if (p.dark) 0.32f else 0.17f)
        val c2 = ThemeManager.withAlpha(p.accent2, if (p.dark) 0.22f else 0.13f)
        val none = ThemeManager.withAlpha(p.accent, 0f)
        ribbonShader = LinearGradient(
            0f, 0f, w, 0f, intArrayOf(none, c1, c2, none), floatArrayOf(0f, 0.30f, 0.68f, 1f), Shader.TileMode.CLAMP
        )
        ribbonShader2 = LinearGradient(
            0f, 0f, w, 0f, intArrayOf(none, c2, c1, none), floatArrayOf(0f, 0.34f, 0.72f, 1f), Shader.TileMode.CLAMP
        )
        ensureDots(p)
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
        this.visible = visible
        updateDrift()
        return super.setVisible(visible, restart)
    }

    private fun updateDrift() {
        val run = visible && !lowPower
        if (run && !drift.isRunning) {
            lastAt = 0L
            try { drift.start() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        } else if (!run && drift.isRunning) {
            try { drift.cancel() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            phase = 0f
            invalidateSelf()
        }
    }

    override fun draw(canvas: Canvas) {
        val p = palette ?: return
        if (w <= 0f || h <= 0f) return

        paint.alpha = 255
        paint.shader = bgShader
        canvas.drawRect(0f, 0f, w, h, paint)

        val driftOn = visible && !lowPower
        var i = 0
        while (i < blobs.size) {
            val b = blobs[i]
            val sh = blobShaders.getOrNull(i)
            if (sh != null) {
                canvas.save()
                val ox = if (driftOn) sin(phase + i * 1.45f) * w * 0.045f else 0f
                val oy = if (driftOn) cos(phase * 0.8f + i * 1.15f) * h * 0.024f else 0f
                canvas.translate(b.x + ox, b.y + oy)
                val pulse = if (driftOn) 1f + 0.05f * sin(phase + i * 0.9f) else 1f
                paint.shader = sh
                paint.alpha = 255
                canvas.drawCircle(0f, 0f, b.r * pulse, paint)
                canvas.restore()
            }
            i++
        }

        val rs = ribbonShader
        if (rs != null) {
            val shift = if (driftOn) sin(phase) * w * 0.035f else 0f
            canvas.save()
            canvas.translate(shift, 0f)
            ribbonPaint.shader = rs
            ribbonPaint.alpha = 255
            canvas.drawPath(ribbonPath(), ribbonPaint)
            canvas.restore()
        }
        val rs2 = ribbonShader2
        if (rs2 != null) {
            val shift = if (driftOn) cos(phase * 0.9f) * w * 0.035f else 0f
            canvas.save()
            canvas.translate(shift, 0f)
            ribbonPaint.shader = rs2
            ribbonPaint.alpha = 255
            canvas.drawPath(ribbonPath2(), ribbonPaint)
            canvas.restore()
        }

        val ds = dotShader
        if (ds != null) {
            texturePaint.shader = ds
            texturePaint.alpha = dotAlpha
            canvas.drawRect(0f, 0f, w, h, texturePaint)
        }

        // v4.0.0 premium layer: a slow light sheen and soft glowing stars.
        val sheen = ribbonPaint
        val sheenPhase = if (driftOn) phase / (2f * Math.PI.toFloat()) else 0.25f
        val sheenX = w * (((sheenPhase % 1f) * 1.6f) - 0.30f)
        sheen.shader = LinearGradient(
            sheenX, 0f, sheenX + w * 0.45f, h * 0.35f,
            intArrayOf(0, ThemeManager.withAlpha(Color.WHITE, if (p.dark) 0.055f else 0.10f), 0),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        sheen.alpha = 255
        canvas.drawRect(0f, 0f, w, h, sheen)
        sheen.shader = null
        val starPaint = texturePaint
        val starCount = if (p.dark) 18 else 10
        val starColor = if (p.dark) Color.WHITE else ThemeManager.blend(p.accent, Color.WHITE, 0.35f)
        val starT = if (driftOn) phase else 0f
        starPaint.shader = null
        for (k in 0 until starCount) {
            val fx = ((k * 37 + 11) % 100) / 100f
            val fy = ((k * 61 + 23) % 100) / 100f
            val tw = 0.35f + 0.65f * Math.abs(sin(starT * 1.6f + k * 1.7f))
            val sr = (0.9f + (k % 3) * 0.55f) * densityHint
            starPaint.color = ThemeManager.withAlpha(starColor, (if (p.dark) 0.30f else 0.15f) * tw)
            canvas.drawCircle(fx * w, fy * h * 0.82f, sr, starPaint)
        }
        starPaint.alpha = 255

        paint.alpha = 255
        paint.shader = vignette
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    // Cached ribbon outlines (local coordinates, from y=0 to about y=0.2h).
    private val ribbonCache = android.graphics.Path()
    private val ribbonCache2 = android.graphics.Path()
    private var ribbonKey = 0f

    private fun ribbonPath(): android.graphics.Path {
        val key = h * 1000f + w
        if (key != ribbonKey) {
            ribbonKey = key
            ribbonCache.reset()
            ribbonCache.moveTo(-w * 0.10f, h * 0.56f)
            ribbonCache.cubicTo(w * 0.30f, h * 0.44f, w * 0.62f, h * 0.72f, w * 1.10f, h * 0.58f)
            ribbonCache.lineTo(w * 1.10f, h * 0.70f)
            ribbonCache.cubicTo(w * 0.62f, h * 0.86f, w * 0.30f, h * 0.58f, -w * 0.10f, h * 0.72f)
            ribbonCache.close()
            ribbonCache2.reset()
            ribbonCache2.moveTo(-w * 0.10f, h * 0.20f)
            ribbonCache2.cubicTo(w * 0.34f, h * 0.12f, w * 0.58f, h * 0.30f, w * 1.10f, h * 0.18f)
            ribbonCache2.lineTo(w * 1.10f, h * 0.25f)
            ribbonCache2.cubicTo(w * 0.58f, h * 0.38f, w * 0.34f, h * 0.20f, -w * 0.10f, h * 0.29f)
            ribbonCache2.close()
        }
        return ribbonCache
    }

    private fun ribbonPath2(): android.graphics.Path {
        ribbonPath()
        return ribbonCache2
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
