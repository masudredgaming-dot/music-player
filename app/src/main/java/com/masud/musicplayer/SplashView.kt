package com.masud.musicplayer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Live opening animation drawn entirely with Canvas: a vinyl record rises and spins, a
 * clay app mark forms and pulses, equalizer bars jump, particles and accent waves drift,
 * and the title appears. Colours come from the saved Design Studio theme. No images, no
 * GIF, no library; runs on one ValueAnimator for about 1.4 s and stops when detached.
 */
class SplashView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var durationMs: Long = 1400L
    var onFinished: (() -> Unit)? = null

    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var finished = false

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val path = Path()
    private val rect = RectF()

    private lateinit var palette: ThemeManager.Palette
    private var dark = true

    private class Particle(var x: Float, var y: Float, var r: Float, var speed: Float, var phase: Float, var drift: Float)
    private val particles = ArrayList<Particle>(20)

    init {
        isClickable = true
        isFocusable = true
    }

    private fun loadPalette() {
        palette = ThemeManager.palette(context)
        dark = palette.dark
    }

    fun start() {
        loadPalette()
        if (!::palette.isInitialized) return
        animator?.cancel()
        finished = false
        progress = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (progress >= 0.999f) finishOnce()
                }
            })
        }
        animator?.start()
    }

    private fun finishOnce() {
        if (finished) return
        finished = true
        onFinished?.invoke()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        particles.clear()
        val rnd = Random(11)
        for (i in 0 until 18) {
            particles.add(
                Particle(
                    x = rnd.nextFloat() * w,
                    y = h * (0.25f + rnd.nextFloat() * 0.6f),
                    r = (1.6f + rnd.nextFloat() * 3.4f) * resources.displayMetrics.density,
                    speed = 0.25f + rnd.nextFloat() * 0.7f,
                    phase = rnd.nextFloat() * 6.28f,
                    drift = (rnd.nextFloat() - 0.5f) * 40f
                )
            )
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        loadPalette()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            animator?.cancel()
            progress = 1f
            invalidate()
            finishOnce()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

    private fun easeOut(t: Float): Float = 1f - (1f - clamp01(t)) * (1f - clamp01(t))

    private fun springOut(t: Float): Float {
        val x = clamp01(t)
        return (1f - exp(-7f * x) * cos(5f * x)).toFloat()
    }

    override fun onDraw(canvas: Canvas) {
        if (!::palette.isInitialized) loadPalette()
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val d = resources.displayMetrics.density
        val t = progress
        val pal = palette

        // Background gradient.
        p.shader = LinearGradient(0f, 0f, 0f, h, pal.bgTop, pal.bgBottom, Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, w, h, p)

        // Drifting accent glow.
        drawGlow(canvas, w * (0.3f + 0.1f * sin(t * 4.2f)), h * (0.28f + 0.05f * cos(t * 3.4f)), w * 0.95f, pal.accent, if (dark) 0.30f else 0.20f)
        drawGlow(canvas, w * (0.78f + 0.08f * cos(t * 3.1f)), h * (0.62f + 0.06f * sin(t * 3.8f)), w * 0.85f, ThemeManager.lighten(pal.accent, 0.3f), if (dark) 0.18f else 0.14f)

        // Particles drifting up in the accent colour.
        p.shader = null
        for (pt in particles) {
            val py = pt.y - ((t * pt.speed * h * 0.35f) % (h * 0.5f))
            val px = pt.x + sin(t * 5f + pt.phase) * pt.drift * d
            val alpha = (0.55f * (0.4f + 0.6f * abs(sin(t * 4f + pt.phase))) * clamp01(t * 3f) * 255f).toInt()
            p.color = ThemeManager.withAlpha(pal.accent, 1f)
            p.alpha = alpha.coerceIn(0, 255)
            canvas.drawCircle(px, py, pt.r, p)
        }
        p.alpha = 255

        // Equalizer bars jumping across the lower middle.
        val bars = 9
        val barAreaW = w * 0.62f
        val barLeft = (w - barAreaW) / 2f
        val barY = h * 0.70f
        val barW = barAreaW / (bars * 1.7f)
        val gap = (barAreaW - bars * barW) / (bars - 1).coerceAtLeast(1)
        val barsAlpha = clamp01((t - 0.12f) / 0.3f)
        for (i in 0 until bars) {
            val phase = i * 0.8f
            val level = 0.28f + 0.72f * abs(sin(t * 9f + phase))
            val bh = (18f + level * 62f) * d * barsAlpha
            val x = barLeft + i * (barW + gap)
            p.shader = LinearGradient(x, barY - bh, x, barY, pal.accent, pal.accentDeep, Shader.TileMode.CLAMP)
            p.color = pal.accent
            rect.set(x, barY - bh, x + barW, barY)
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, p)
        }
        p.shader = null

        // Vinyl record rising and spinning.
        val rise = easeOut(t / 0.48f)
        val vinylR = w * 0.23f
        val vinylY = h * 0.95f + (h * 0.36f - h * 0.95f) * rise
        val vinylX = w / 2f
        drawVinyl(canvas, vinylX, vinylY, vinylR, t, pal)

        // Clay app mark forming and pulsing on top of the record.
        val form = springOut((t - 0.28f) / 0.32f)
        if (form > 0.01f) {
            val markR = w * 0.085f * form * (1f + 0.045f * sin(t * 22f) * clamp01((t - 0.6f) * 3f))
            drawMark(canvas, vinylX, vinylY, markR, pal)
        }

        // Title and company.
        val textA = clamp01((t - 0.42f) / 0.28f)
        if (textA > 0f) {
            val dy = (1f - easeOut(textA)) * 14f * d
            textPaint.alpha = (textA * 255f).toInt().coerceIn(0, 255)
            textPaint.color = pal.textPrimary
            textPaint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            textPaint.textSize = 26f * resources.displayMetrics.scaledDensity
            canvas.drawText("MUSIC PLAYER", w / 2f, h * 0.80f + dy, textPaint)
            textPaint.typeface = android.graphics.Typeface.DEFAULT
            textPaint.textSize = 11f * resources.displayMetrics.scaledDensity
            textPaint.color = ThemeManager.withAlpha(pal.textSecondary, textA)
            textPaint.letterSpacing = 0.18f
            canvas.drawText("MASUD STUDIO BUILDER", w / 2f, h * 0.855f + dy, textPaint)
            textPaint.letterSpacing = 0f
        }
        textPaint.alpha = 255
    }

    private fun drawGlow(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int, alpha: Float) {
        p.shader = RadialGradient(
            cx, cy, radius.coerceAtLeast(1f),
            intArrayOf(ThemeManager.withAlpha(color, alpha), ThemeManager.withAlpha(color, 0f)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        p.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, radius, p)
        p.shader = null
    }

    private fun drawVinyl(canvas: Canvas, cx: Float, cy: Float, r: Float, t: Float, pal: ThemeManager.Palette) {
        if (r <= 0f) return
        val d = resources.displayMetrics.density
        // Soft shadow under the record.
        drawGlow(canvas, cx, cy + r * 0.18f, r * 1.25f, pal.shadow, if (dark) 0.55f else 0.28f)

        // Disc body.
        p.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, pal.vinylTop, pal.vinylBottom, Shader.TileMode.CLAMP)
        p.color = pal.vinylTop
        canvas.drawCircle(cx, cy, r, p)
        p.shader = null

        // Grooves rotating with the record.
        val rot = t * 560f
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.2f * d
        p.color = ThemeManager.withAlpha(pal.vinylRing, 0.55f)
        for (i in 1..5) {
            val gr = r * (0.42f + i * 0.095f)
            canvas.drawCircle(cx, cy, gr, p)
        }
        p.style = Paint.Style.FILL
        // Light reflection arc that rotates so the spin is visible.
        val ang = Math.toRadians(rot.toDouble())
        val rx = cx + (cos(ang) * r * 0.72f).toFloat()
        val ry = cy + (sin(ang) * r * 0.72f).toFloat()
        p.color = ThemeManager.withAlpha(Color.WHITE, 0.16f)
        canvas.drawCircle(rx, ry, r * 0.10f, p)

        // Accent label.
        p.shader = LinearGradient(cx - r * 0.28f, cy - r * 0.28f, cx + r * 0.28f, cy + r * 0.28f,
            ThemeManager.lighten(pal.accent, 0.12f), pal.accentDeep, Shader.TileMode.CLAMP)
        p.color = pal.accent
        canvas.drawCircle(cx, cy, r * 0.30f, p)
        p.shader = null
        p.color = pal.bgTop
        canvas.drawCircle(cx, cy, r * 0.025f, p)
    }

    private fun drawMark(canvas: Canvas, cx: Float, cy: Float, r: Float, pal: ThemeManager.Palette) {
        // Clay rounded square badge with highlight and a white music note.
        val d = resources.displayMetrics.density
        val size = r * 1.45f
        if (size < 2f) return
        rect.set(cx - size, cy - size, cx + size, cy + size)
        p.shader = LinearGradient(cx - size, cy - size, cx + size, cy + size,
            ThemeManager.lighten(pal.accent, 0.35f), pal.accentDeep, Shader.TileMode.CLAMP)
        p.color = pal.accent
        canvas.drawRoundRect(rect, size * 0.42f, size * 0.42f, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.6f * d
        p.color = ThemeManager.withAlpha(Color.WHITE, 0.42f)
        canvas.drawRoundRect(rect, size * 0.42f, size * 0.42f, p)
        p.style = Paint.Style.FILL

        // Music note.
        p.color = Color.WHITE
        val headR = size * 0.20f
        canvas.drawCircle(cx - size * 0.24f, cy + size * 0.28f, headR, p)
        canvas.drawCircle(cx + size * 0.28f, cy + size * 0.18f, headR, p)
        p.strokeWidth = size * 0.13f
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        path.reset()
        path.moveTo(cx - size * 0.24f + headR, cy + size * 0.28f)
        path.lineTo(cx - size * 0.24f + headR, cy - size * 0.34f)
        path.lineTo(cx + size * 0.28f + headR, cy - size * 0.44f)
        path.lineTo(cx + size * 0.28f + headR, cy + size * 0.18f)
        canvas.drawPath(path, p)
        p.style = Paint.Style.FILL
    }
}
