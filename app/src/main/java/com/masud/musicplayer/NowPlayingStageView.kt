package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Living Now Playing stage (v2.6). Drawn behind the vinyl, above the page backdrop:
 *
 *  - a rich gradient stage built from the current song accent (album cover colour) and the
 *    theme's extra accent colours;
 *  - three large soft bokeh glows that drift slowly;
 *  - floating light particles that rise like dust in a stage light;
 *  - a soft central beat pulse: it uses the real bass from [VisualizerBus] when the
 *    device provides it, otherwise a gentle musical breath while a song plays.
 *
 * Low power: one static gradient and two fixed glows, no particles, no animator.
 * Paused or hidden: the animator stops, only a calm still frame stays.
 * onDraw allocates nothing; shaders rebuild only on size or theme change.
 */
class NowPlayingStageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private companion object {
        const val TWO_PI = (PI * 2.0).toFloat()
        const val PARTICLES = MotionSpec.MAX_PARTICLES
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var bgShader: LinearGradient? = null
    private var glowShaders = arrayOfNulls<RadialGradient>(3)
    private var glowRadius = FloatArray(3)
    private var glowColor = IntArray(3)
    private val colors = IntArray(4)
    private var shaderKey = 0
    private var w = 0f
    private var h = 0f

    private val gxF = floatArrayOf(0.16f, 0.88f, 0.50f)
    private val gyF = floatArrayOf(0.18f, 0.36f, 0.34f)
    private val px = FloatArray(PARTICLES)
    private val py = FloatArray(PARTICLES)
    private val pr = FloatArray(PARTICLES)
    private val speed = FloatArray(PARTICLES)
    private val drift = FloatArray(PARTICLES)
    private val seed = FloatArray(PARTICLES)
    private val tint = IntArray(PARTICLES)

    private var phase = 0f
    private var energy = 0f
    private var playing = false
    private var attached = false
    private var palette: ThemeManager.Palette? = null
    private var paletteAt = 0L
    private var lastAt = 0L

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 6000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastAt < 33L) return@addUpdateListener
            lastAt = now
            phase = it.animatedValue as Float
            val target = if (VisualizerBus.available) {
                VisualizerBus.bass.coerceIn(0f, 1f)
            } else {
                0.12f + 0.16f * (0.5f + 0.5f * sin(phase * TWO_PI * 3f))
            }
            energy += (target - energy) * 0.22f
            invalidate()
        }
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        var s = 1337
        for (i in 0 until PARTICLES) {
            s = s * 1103515245 + 12345
            px[i] = ((s ushr 8) and 0xFFFF) / 65535f
            s = s * 1103515245 + 12345
            py[i] = ((s ushr 8) and 0xFFFF) / 65535f
            s = s * 1103515245 + 12345
            pr[i] = 0.7f + ((s ushr 8) and 0xFF) / 255f * 1.5f
            s = s * 1103515245 + 12345
            speed[i] = 0.18f + ((s ushr 8) and 0xFF) / 255f * 0.42f
            s = s * 1103515245 + 12345
            drift[i] = 0.6f + ((s ushr 8) and 0xFF) / 255f * 1.3f
            seed[i] = ((s ushr 8) and 0xFF) / 255f
            tint[i] = i % 4
        }
    }

    fun setPlaying(on: Boolean) {
        if (playing == on) return
        playing = on
        if (!on) energy = 0f
        updateRun()
        invalidate()
    }

    /** Call after a theme or album accent change. */
    fun refreshTheme() {
        palette = null
        paletteAt = 0L
        shaderKey = 0
        invalidate()
    }

    private fun updateRun() {
        val lp = try { UserData.lowPower(context) } catch (_: Throwable) { false }
        val run = attached && isShown && playing && !lp
        if (run && !animator.isRunning) {
            lastAt = 0L
            animator.start()
        } else if (!run && animator.isRunning) {
            animator.cancel()
            phase = 0f
            energy = 0f
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        updateRun()
    }

    override fun onDetachedFromWindow() {
        attached = false
        if (animator.isRunning) animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateRun()
    }

    override fun onSizeChanged(width: Int, height: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(width, height, oldw, oldh)
        w = width.toFloat()
        h = height.toFloat()
        shaderKey = 0
    }

    private fun ensureShaders(p: ThemeManager.Palette) {
        if (w <= 0f || h <= 0f) return
        val key = ((((p.accent * 31 + p.accent2) * 31 + p.accent3) * 31 + p.accent4) * 31 +
            (if (p.dark) 1 else 0)) * 131 + w.toInt() * 7 + h.toInt() * 13 + p.bgTop * 3
        if (bgShader != null && key == shaderKey) return
        shaderKey = key
        // v5.0.0: the stage gradient sits 120 degrees from the accent.
        val stageAccent = ThemeManager.shiftHue(p.accent, 120f)
        colors[0] = stageAccent
        colors[1] = p.accent2
        colors[2] = p.accent3
        colors[3] = p.accent4
        val dark = p.dark
        val top = ThemeManager.blend(p.bgTop, stageAccent, if (dark) 0.56f else 0.32f)
        val mid = ThemeManager.blend(p.bgTop, p.accent2, if (dark) 0.44f else 0.24f)
        val low = ThemeManager.blend(p.bgBottom, p.accent3, if (dark) 0.48f else 0.26f)
        bgShader = LinearGradient(
            0f, 0f, w * 0.28f, h,
            intArrayOf(top, mid, low, p.bgBottom),
            floatArrayOf(0f, 0.34f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        glowColor[0] = stageAccent
        glowColor[1] = p.accent2
        glowColor[2] = p.accent4
        glowRadius[0] = w * 0.92f
        glowRadius[1] = w * 0.78f
        glowRadius[2] = w * 0.66f
        val alpha = if (dark) 0.34f else 0.20f
        for (i in 0 until 3) {
            val c = glowColor[i]
            glowShaders[i] = RadialGradient(
                0f, 0f, glowRadius[i],
                intArrayOf(
                    ThemeManager.withAlpha(c, alpha),
                    ThemeManager.withAlpha(c, alpha * 0.38f),
                    ThemeManager.withAlpha(c, 0f)
                ),
                floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (w <= 0f || h <= 0f) return
        val now = android.os.SystemClock.uptimeMillis()
        var p = palette
        if (p == null || now - paletteAt > 450L) {
            p = ThemeManager.palette(context)
            palette = p
            paletteAt = now
        }
        ensureShaders(p)
        val lp = try { UserData.lowPower(context) } catch (_: Throwable) { false }
        val moving = playing && !lp && animator.isRunning
        val t = if (moving) phase else 0.30f

        // 1) Stage gradient.
        val bg = bgShader
        if (bg != null) {
            paint.shader = bg
            paint.alpha = 255
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        // 2) Soft drifting bokeh glows.
        val pulse = 1f + energy * 0.16f
        for (i in 0 until 3) {
            if (lp && i == 2) continue
            val sh = glowShaders[i] ?: continue
            val ox = if (moving) sin(t * TWO_PI + i * 1.7f) * w * 0.07f else 0f
            val oy = if (moving) cos(t * TWO_PI * 0.7f + i * 1.2f) * h * 0.035f else 0f
            canvas.save()
            canvas.translate(gxF[i] * w + ox, gyF[i] * h + oy)
            paint.shader = sh
            paint.alpha = 255
            val radius = glowRadius[i] * (if (i == 2) pulse else 1f)
            canvas.drawCircle(0f, 0f, radius, paint)
            canvas.restore()
        }

        // 3) Floating light particles: up to 24, only 8 in Low power mode.
        run {
            val d = resources.displayMetrics.density
            val limit = if (lp) MotionSpec.LOW_POWER_PARTICLES else PARTICLES
            for (i in 0 until limit) {
                val raw = py[i] - t * speed[i]
                val y = raw - kotlin.math.floor(raw)
                val x = px[i] + sin(t * TWO_PI * drift[i] + seed[i] * TWO_PI) * 0.045f
                val twinkle = 0.30f + 0.55f * (0.5f + 0.5f * sin(t * TWO_PI * drift[i] + i * 1.3f))
                val fade = if (y < 0.12f) y / 0.12f else if (y > 0.86f) (1f - y) / 0.14f else 1f
                val alpha = (twinkle * fade * 150f).toInt().coerceIn(0, 190)
                if (alpha <= 2) continue
                particlePaint.color = colors[tint[i] % 4]
                particlePaint.alpha = alpha
                canvas.drawCircle(x * w, (1f - y * 0.72f) * h, pr[i] * d * (0.9f + energy * 0.25f), particlePaint)
            }
        }
        paint.shader = null
        paint.color = Color.WHITE
    }
}
