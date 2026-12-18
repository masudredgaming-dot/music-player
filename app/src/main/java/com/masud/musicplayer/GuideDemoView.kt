package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Small live demo drawn fully in code for each feature in the Bengali guide (v2.5).
 * Every row shows the real behaviour: levels move, switches glide, rings rotate, cards
 * slide, progress fills. It runs at about 30 fps only while visible and attached, and
 * stops itself in Low power mode. No bitmaps, no layout work in onDraw.
 */
class GuideDemoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var demo: GuideDemo = GuideDemo.EQ
        set(value) { field = value; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.LEFT }
    private val rect = RectF()
    private val path = Path()
    private var t = 0f
    private var lastAt = 0L
    private var attached = false
    private var palCache: ThemeManager.Palette? = null
    private var palAt = 0L

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2400L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastAt < 33L) return@addUpdateListener
            lastAt = now
            t = it.animatedValue as Float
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

    private fun updateRun() {
        palCache = null
        val run = attached && isShown && !UserData.lowPower(context)
        if (run && !animator.isRunning) {
            lastAt = 0L
            animator.start()
        } else if (!run && animator.isRunning) {
            animator.cancel()
            t = 0.25f
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val nowMs = android.os.SystemClock.uptimeMillis()
        var p = palCache
        if (p == null || nowMs - palAt > 450L) {
            p = ThemeManager.palette(context)
            palCache = p
            palAt = nowMs
        }
        val d = resources.displayMetrics.density
        val accent = p.accent
        val light = ThemeManager.lighten(accent, 0.50f)
        val deep = p.accentDeep
        val cx = w / 2f
        val cy = h / 2f
        paint.shader = null
        paint.alpha = 255
        stroke.alpha = 255
        val ph = if (isShown && !UserData.lowPower(context)) t else 0.25f

        when (demo) {
            GuideDemo.EQ -> {
                val n = 11
                val gap = 4f * d
                val slot = min((w - 16f * d) / n, 9f * d)
                val total = n * slot + (n - 1) * gap
                val x0 = cx - total / 2f
                for (i in 0 until n) {
                    val v = 0.28f + 0.72f * abs(sin(ph * 2f * PI.toFloat() * 2f + i * 0.7f))
                    val bh = max(4f * d, (h - 15f * d) * v)
                    val x = x0 + i * (slot + gap)
                    paint.color = ThemeManager.blend(deep, light, i / (n - 1f))
                    rect.set(x, h - 7f * d - bh, x + slot, h - 7f * d)
                    canvas.drawRoundRect(rect, slot / 2f, slot / 2f, paint)
                }
                stroke.color = p.accentSoft
                stroke.strokeWidth = 1.5f * d
                canvas.drawLine(x0, h - 5f * d, x0 + total, h - 5f * d, stroke)
            }
            GuideDemo.RING -> {
                val r = min(w, h) * 0.30f
                stroke.strokeWidth = 4f * d
                stroke.color = ThemeManager.withAlpha(accent, 0.30f)
                canvas.drawCircle(cx, cy, r, stroke)
                stroke.color = accent
                rect.set(cx - r, cy - r, cx + r, cy + r)
                canvas.drawArc(rect, ph * 360f, 130f, false, stroke)
                stroke.color = light
                canvas.drawArc(rect, ph * 360f + 180f, 70f, false, stroke)
                paint.color = light
                canvas.drawCircle(cx + cos(ph * 2f * PI.toFloat()) * r, cy + sin(ph * 2f * PI.toFloat()) * r, 2.6f * d, paint)
                // glossy centre ball
                paint.color = accent
                canvas.drawCircle(cx, cy, r * 0.34f, paint)
                paint.color = 0x66FFFFFF
                canvas.drawCircle(cx - r * 0.11f, cy - r * 0.12f, r * 0.09f, paint)
            }
            GuideDemo.SWITCH -> {
                val tw = min(w * 0.52f, 70f * d)
                val th = 26f * d
                val left = cx - tw / 2f + (w * 0.10f)
                val top = cy - th / 2f
                val pos = smooth((sin(ph * 2f * PI.toFloat() - PI.toFloat() / 2f) + 1f) / 2f)
                rect.set(left, top, left + tw, top + th)
                paint.color = ThemeManager.blend(ThemeManager.blend(p.inputBg, p.cardStroke, 0.6f), accent, pos)
                canvas.drawRoundRect(rect, th / 2f, th / 2f, paint)
                val r = th / 2f - 3.2f * d
                paint.color = 0x33000000
                canvas.drawCircle(left + th / 2f + (tw - th) * pos, cy + 1.3f * d, r, paint)
                paint.color = ThemeManager.blend(p.cardTop, 0xFFFFFFFF.toInt(), 0.7f)
                canvas.drawCircle(left + th / 2f + (tw - th) * pos, cy, r, paint)
                // small row icon on the left
                paint.color = ThemeManager.withAlpha(accent, 0.30f)
                canvas.drawCircle(left - 26f * d, cy, 7f * d, paint)
                paint.color = accent
                canvas.drawCircle(left - 26f * d, cy, 3.4f * d, paint)
            }
            GuideDemo.SPECTRUM -> {
                val n = 16
                val gap = 3f * d
                val slot = (w - 20f * d - gap * (n - 1)) / n
                val x0 = (w - (n * slot + (n - 1) * gap)) / 2f
                for (i in 0 until n) {
                    val base = 0.18f + 0.82f * abs(sin(ph * 2f * PI.toFloat() + i * 0.55f) * cos(ph * PI.toFloat() + i * 0.21f))
                    val bh = max(3.2f * d, (h - 16f * d) * base)
                    paint.color = ThemeManager.blend(accent, light, i / (n - 1f))
                    rect.set(x0 + i * (slot + gap), h - 8f * d - bh, x0 + i * (slot + gap) + slot, h - 8f * d)
                    canvas.drawRoundRect(rect, slot / 2f, slot / 2f, paint)
                }
            }
            GuideDemo.DOWNLOAD -> {
                val bw = w * 0.56f
                val left = cx - bw / 2f
                val barH = 6f * d
                val top = cy + 10f * d
                val prog = (ph * 2f) % 1f
                rect.set(left, top, left + bw, top + barH)
                paint.color = p.inputBg
                canvas.drawRoundRect(rect, barH / 2f, barH / 2f, paint)
                rect.set(left, top, left + bw * prog.coerceAtLeast(0.06f), top + barH)
                paint.color = accent
                canvas.drawRoundRect(rect, barH / 2f, barH / 2f, paint)
                // arrow moving into the tray
                val ax = left + bw * prog
                val ay = top - 18f * d
                stroke.color = light
                stroke.strokeWidth = 2.6f * d
                canvas.drawLine(ax, ay, ax, ay + 10f * d, stroke)
                canvas.drawLine(ax, ay + 10f * d, ax - 4.5f * d, ay + 5f * d, stroke)
                canvas.drawLine(ax, ay + 10f * d, ax + 4.5f * d, ay + 5f * d, stroke)
            }
            GuideDemo.PROGRESS -> {
                val left = w * 0.16f
                val right = w * 0.84f
                val y = cy + 6f * d
                val pos = (sin(ph * 2f * PI.toFloat() - PI.toFloat() / 2f) + 1f) / 2f
                val x = left + (right - left) * pos
                stroke.strokeWidth = 5f * d
                stroke.color = p.inputBg
                canvas.drawLine(left, y, right, y, stroke)
                stroke.color = accent
                canvas.drawLine(left, y, x, y, stroke)
                paint.color = 0x44FFFFFF
                canvas.drawCircle(x, y, 11f * d, paint)
                paint.color = light
                canvas.drawCircle(x, y, 6f * d, paint)
                // tiny time preview bubble above the thumb
                rect.set(x - 22f * d, y - 30f * d, x + 22f * d, y - 14f * d)
                paint.color = accent
                canvas.drawRoundRect(rect, 7f * d, 7f * d, paint)
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(x - 8f * d, y - 22f * d, 2f * d, paint)
                canvas.drawCircle(x + 8f * d, y - 22f * d, 2f * d, paint)
                canvas.drawLine(x - 5f * d, y - 22f * d, x + 5f * d, y - 22f * d, paint.apply { strokeWidth = 1.4f * d; style = Paint.Style.STROKE })
                paint.style = Paint.Style.FILL
            }
            GuideDemo.SPHERE -> {
                val r = min(w, h) * 0.31f
                // drop shadow
                paint.color = 0x33000000
                rect.set(cx - r * 0.9f, cy + r * 0.35f, cx + r * 0.9f, cy + r * 1.15f)
                canvas.drawOval(rect, paint)
                paint.shader = RadialGradient(
                    cx - r * 0.35f, cy - r * 0.40f, r * 1.7f,
                    intArrayOf(light, accent, deep), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
                )
                canvas.drawCircle(cx, cy, r, paint)
                paint.shader = null
                paint.color = 0x77FFFFFF
                canvas.save()
                canvas.rotate(-28f, cx - r * 0.4f, cy - r * 0.45f)
                rect.set(cx - r * 0.62f, cy - r * 0.55f, cx - r * 0.18f, cy - r * 0.35f)
                canvas.drawOval(rect, paint)
                canvas.restore()
                // orbiting spark
                val a = ph * 2f * PI.toFloat()
                paint.color = light
                canvas.drawCircle(cx + cos(a) * r * 1.45f, cy + sin(a) * r * 0.55f, 2.2f * d, paint)
            }
            GuideDemo.PLAY_MORPH -> {
                val r = min(w, h) * 0.30f
                paint.color = ThemeManager.withAlpha(accent, 0.22f)
                canvas.drawCircle(cx, cy, r * 1.32f, paint)
                paint.shader = RadialGradient(
                    cx - r * 0.35f, cy - r * 0.4f, r * 1.8f,
                    intArrayOf(light, accent, deep), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
                )
                canvas.drawCircle(cx, cy, r, paint)
                paint.shader = null
                val playing = ph > 0.5f
                val edge = if (playing) ((ph - 0.5f) * 4f).coerceIn(0f, 1f) else (1f - ph * 2f).coerceIn(0f, 1f)
                val sx = abs(1f - edge * 2f).coerceIn(0.08f, 1f)
                paint.color = 0xFFFFFFFF.toInt()
                if (!playing) {
                    path.reset()
                    path.moveTo(cx - r * 0.20f * sx, cy - r * 0.36f)
                    path.lineTo(cx + r * 0.38f * sx, cy)
                    path.lineTo(cx - r * 0.20f * sx, cy + r * 0.36f)
                    path.close()
                    canvas.drawPath(path, paint)
                } else {
                    rect.set(cx - r * 0.30f * sx, cy - r * 0.32f, cx - r * 0.10f * sx, cy + r * 0.32f)
                    canvas.drawRoundRect(rect, 2f * d, 2f * d, paint)
                    rect.set(cx + r * 0.10f * sx, cy - r * 0.32f, cx + r * 0.30f * sx, cy + r * 0.32f)
                    canvas.drawRoundRect(rect, 2f * d, 2f * d, paint)
                }
            }
            GuideDemo.THEME_SWATCH -> {
                val colors = intArrayOf(
                    0xFFFF2D8A.toInt(), 0xFFFF6B3D.toInt(), 0xFF22D3EE.toInt(), 0xFFE2E8F0.toInt()
                )
                val n = colors.size
                val r = min(w, h) * 0.17f
                val gap = r * 2.7f
                val x0 = cx - gap * (n - 1) / 2f
                val active = ((ph * n).toInt()) % n
                for (i in 0 until n) {
                    val x = x0 + i * gap
                    val on = i == active
                    if (on) {
                        paint.color = ThemeManager.withAlpha(colors[i], 0.28f)
                        canvas.drawCircle(x, cy, r * 1.45f, paint)
                    }
                    paint.color = colors[i]
                    canvas.drawCircle(x, cy, if (on) r * 1.10f else r * 0.86f, paint)
                    paint.color = 0x66FFFFFF
                    canvas.drawCircle(x - r * 0.25f, cy - r * 0.28f, r * 0.20f, paint)
                }
            }
            GuideDemo.SLIDE_CARD -> {
                val cardW = w * 0.52f
                val cardH = h * 0.56f
                val slide = (sin(ph * 2f * PI.toFloat()) * 0.5f + 0.5f)
                val top = cy - cardH / 2f - 6f * d + slide * 10f * d
                rect.set(cx - cardW / 2f, top, cx + cardW / 2f, top + cardH)
                paint.color = ThemeManager.withAlpha(accent, 0.16f)
                canvas.drawRoundRect(rect, 10f * d, 10f * d, paint)
                stroke.color = ThemeManager.withAlpha(accent, 0.65f)
                stroke.strokeWidth = 1.6f * d
                canvas.drawRoundRect(rect, 10f * d, 10f * d, stroke)
                paint.color = accent
                canvas.drawCircle(rect.left + 14f * d, rect.centerY(), 5f * d, paint)
                paint.color = ThemeManager.withAlpha(p.textPrimary, 0.65f)
                rect.set(rect.left + 24f * d, rect.centerY() - 4f * d, rect.right - 12f * d, rect.centerY() - 1f * d)
                canvas.drawRoundRect(rect, 2f * d, 2f * d, paint)
                rect.set(rect.left, rect.centerY() + 2f * d, rect.right - 28f * d, rect.centerY() + 5f * d)
                canvas.drawRoundRect(rect, 2f * d, 2f * d, paint)
                paint.color = accent
                canvas.drawCircle(cx, top + cardH + 9f * d - slide * 4f * d, 3.2f * d, paint)
            }
            GuideDemo.SEARCH -> {
                val boxW = w * 0.66f
                val left = cx - boxW / 2f
                val top = cy - 13f * d
                rect.set(left, top, left + boxW, top + 26f * d)
                paint.color = p.inputBg
                canvas.drawRoundRect(rect, 13f * d, 13f * d, paint)
                stroke.color = p.cardStroke
                stroke.strokeWidth = 1.3f * d
                canvas.drawRoundRect(rect, 13f * d, 13f * d, stroke)
                // magnifier
                stroke.color = accent
                stroke.strokeWidth = 2.2f * d
                canvas.drawCircle(left + 15f * d, cy - 1f * d, 5f * d, stroke)
                canvas.drawLine(left + 19f * d, cy + 3f * d, left + 24f * d, cy + 8f * d, stroke)
                // typed text bar grows, caret blinks
                val prog = (ph * 2f) % 1f
                paint.color = ThemeManager.withAlpha(p.textPrimary, 0.55f)
                rect.set(left + 34f * d, cy - 3f * d, left + 34f * d + (boxW - 52f * d) * prog.coerceAtLeast(0.08f), cy + 3f * d)
                canvas.drawRoundRect(rect, 3f * d, 3f * d, paint)
                if ((ph * 4f).toInt() % 2 == 0) {
                    paint.color = accent
                    canvas.drawRect(left + 36f * d + (boxW - 52f * d) * prog.coerceAtLeast(0.08f), cy - 6f * d,
                        left + 38f * d + (boxW - 52f * d) * prog.coerceAtLeast(0.08f), cy + 6f * d, paint)
                }
            }
            GuideDemo.CLEAN_TEXT -> {
                text.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                text.textSize = min(15f * d, h * 0.30f)
                val clean = "Song Name"
                val dirty = "Song__Name"
                val wipe = ((sin(ph * 2f * PI.toFloat() - PI.toFloat() / 2f) + 1f) / 2f)
                text.textAlign = Paint.Align.CENTER
                text.color = ThemeManager.withAlpha(p.textMuted, 1f - wipe * 0.7f)
                canvas.drawText(dirty, cx, cy - 2f * d, text)
                text.color = ThemeManager.withAlpha(accent, wipe)
                canvas.drawText(clean, cx, cy + 14f * d, text)
                text.textAlign = Paint.Align.LEFT
                paint.color = ThemeManager.withAlpha(light, 0.60f)
                rect.set(cx - 32f * d, cy + 20f * d, cx - 32f * d + 64f * d * wipe, cy + 22.5f * d)
                canvas.drawRoundRect(rect, 1.2f * d, 1.2f * d, paint)
            }
            GuideDemo.SLEEP_MOON -> {
                val r = min(w, h) * 0.27f
                val mx = cx - 6f * d
                val my = cy - 2f * d
                paint.color = ThemeManager.blend(p.textMuted, accent, 0.35f)
                canvas.drawCircle(mx, my, r, paint)
                paint.color = p.cardTop
                canvas.drawCircle(mx + r * 0.55f, my - r * 0.34f, r * 0.86f, paint)
                // moving stars
                paint.color = light
                canvas.drawCircle(cx + 26f * d + sin(ph * 2f * PI.toFloat()) * 3f * d, cy - 8f * d, 2.2f * d, paint)
                canvas.drawCircle(cx + 12f * d, cy - 15f * d, 1.6f * d, paint)
                // countdown ring
                stroke.color = ThemeManager.withAlpha(accent, 0.28f)
                stroke.strokeWidth = 3f * d
                canvas.drawCircle(w - 28f * d, cy, 10f * d, stroke)
                stroke.color = accent
                rect.set(w - 38f * d, cy - 10f * d, w - 18f * d, cy + 10f * d)
                canvas.drawArc(rect, -90f, 360f * (1f - ph), false, stroke)
            }
            GuideDemo.FAVORITE -> {
                val s = min(w, h) * 0.30f
                val pulse = 1f + 0.10f * sin(ph * 2f * PI.toFloat() * 2f)
                val hs = s * pulse
                path.reset()
                path.moveTo(cx, cy + hs * 0.85f)
                path.cubicTo(cx - hs * 1.4f, cy + hs * 0.05f, cx - hs * 0.75f, cy - hs * 0.95f, cx, cy - hs * 0.28f)
                path.cubicTo(cx + hs * 0.75f, cy - hs * 0.95f, cx + hs * 1.4f, cy + hs * 0.05f, cx, cy + hs * 0.85f)
                path.close()
                paint.color = ThemeManager.withAlpha(accent, 0.22f)
                canvas.drawCircle(cx, cy, hs * 1.35f, paint)
                paint.color = accent
                canvas.drawPath(path, paint)
                paint.color = 0x55FFFFFF
                canvas.drawCircle(cx - hs * 0.35f, cy - hs * 0.32f, hs * 0.16f, paint)
            }
            GuideDemo.UNFAV -> {
                val r = min(w, h) * 0.25f
                val shift = sin(ph * 2f * PI.toFloat()) * 2.5f * d
                paint.color = ThemeManager.withAlpha(accent, 0.22f)
                canvas.drawCircle(cx + shift, cy, r * 1.32f, paint)
                stroke.color = accent
                stroke.strokeWidth = 3f * d
                canvas.drawCircle(cx + shift, cy, r, stroke)
                canvas.drawLine(cx + shift - r * 0.68f, cy + r * 0.68f, cx + shift + r * 0.68f, cy - r * 0.68f, stroke)
                // small note inside
                paint.color = light
                canvas.drawCircle(cx + shift - r * 0.20f, cy + r * 0.16f, r * 0.17f, paint)
                stroke.color = light
                stroke.strokeWidth = 2f * d
                canvas.drawLine(cx + shift - r * 0.20f, cy + r * 0.12f, cx + shift - r * 0.20f, cy - r * 0.30f, stroke)
                canvas.drawLine(cx + shift - r * 0.20f, cy - r * 0.30f, cx + shift + r * 0.20f, cy - r * 0.20f, stroke)
            }
            GuideDemo.QUEUE -> {
                val rows = 3
                val rowH = h * 0.20f
                val top = cy - (rows * rowH + (rows - 1) * 5f * d) / 2f
                for (i in 0 until rows) {
                    val w2 = w * (0.58f - i * 0.06f)
                    val y = top + i * (rowH + 5f * d) + (if (i == 0) sin(ph * 2f * PI.toFloat()) * 2f * d else 0f)
                    rect.set(cx - w * 0.34f, y, cx - w * 0.34f + w2, y + rowH)
                    paint.color = if (i == 0) ThemeManager.withAlpha(accent, 0.85f) else ThemeManager.withAlpha(p.textSecondary, 0.22f)
                    canvas.drawRoundRect(rect, rowH / 2f, rowH / 2f, paint)
                    paint.color = if (i == 0) 0xFFFFFFFF.toInt() else ThemeManager.withAlpha(p.textSecondary, 0.55f)
                    canvas.drawCircle(rect.left + rowH * 0.62f, rect.centerY(), rowH * 0.20f, paint)
                    rect.set(rect.left + rowH * 1.05f, rect.centerY() - 2.2f * d, rect.left + rowH * 1.05f + (w2 - rowH * 1.4f) * 0.75f, rect.centerY() + 2.2f * d)
                    canvas.drawRoundRect(rect, 2f * d, 2f * d, paint)
                }
            }
            GuideDemo.PLAYLIST -> {
                val cw = w * 0.36f
                val ch = h * 0.56f
                for (i in 2 downTo 0) {
                    val off = (i - 1) * 12f * d + sin(ph * 2f * PI.toFloat() + i * 0.8f) * 1.5f * d
                    rect.set(cx - cw / 2f + off, cy - ch / 2f - off * 0.20f, cx + cw / 2f + off, cy + ch / 2f - off * 0.20f)
                    paint.color = ThemeManager.withAlpha(ThemeManager.blend(p.cardTop, accent, if (i == 0) 0.55f else 0.16f + i * 0.08f), 0.95f)
                    canvas.drawRoundRect(rect, 9f * d, 9f * d, paint)
                    stroke.color = ThemeManager.withAlpha(accent, if (i == 0) 0.85f else 0.35f)
                    stroke.strokeWidth = 1.4f * d
                    canvas.drawRoundRect(rect, 9f * d, 9f * d, stroke)
                }
                paint.color = light
                canvas.drawCircle(cx, cy, min(cw, ch) * 0.20f, paint)
            }
            GuideDemo.BACKUP -> {
                val bw = w * 0.42f
                val bh = h * 0.58f
                rect.set(cx - bw / 2f, cy - bh / 2f, cx + bw / 2f, cy + bh / 2f)
                paint.color = ThemeManager.withAlpha(accent, 0.16f)
                canvas.drawRoundRect(rect, 9f * d, 9f * d, paint)
                stroke.color = ThemeManager.withAlpha(accent, 0.7f)
                stroke.strokeWidth = 1.6f * d
                canvas.drawRoundRect(rect, 9f * d, 9f * d, stroke)
                // arrow rises and falls inside the file
                val dir = if ((ph * 2f).toInt() % 2 == 0) -1f else 1f
                val up = ((ph * 2f) % 1f)
                val ay = cy - dir * (up - 0.5f) * bh * 0.45f
                stroke.color = light
                stroke.strokeWidth = 2.8f * d
                canvas.drawLine(cx, ay - 7f * d * (if (dir > 0) -1f else 1f), cx, ay + 7f * d * (if (dir > 0) -1f else 1f), stroke)
                val tip = ay + 7f * d * (if (dir > 0) -1f else 1f)
                canvas.drawLine(cx, tip, cx - 4.5f * d, tip - dir * 4f * d, stroke)
                canvas.drawLine(cx, tip, cx + 4.5f * d, tip - dir * 4f * d, stroke)
                // tiny cloud on the side
                paint.color = ThemeManager.withAlpha(p.textSecondary, 0.35f)
                canvas.drawCircle(w - 30f * d, cy + 7f * d, 5f * d, paint)
                canvas.drawCircle(w - 24f * d, cy + 4f * d, 6.5f * d, paint)
                canvas.drawCircle(w - 17f * d, cy + 8f * d, 4.5f * d, paint)
            }
            GuideDemo.UPDATE -> {
                val pw = w * 0.30f
                val phh = h * 0.62f
                rect.set(cx - pw / 2f, cy - phh / 2f, cx + pw / 2f, cy + phh / 2f)
                paint.color = ThemeManager.withAlpha(accent, 0.14f)
                canvas.drawRoundRect(rect, 9f * d, 9f * d, paint)
                stroke.color = ThemeManager.withAlpha(accent, 0.65f)
                stroke.strokeWidth = 1.5f * d
                canvas.drawRoundRect(rect, 9f * d, 9f * d, stroke)
                val prog = (ph * 2f) % 1f
                val barW = pw * 0.62f
                rect.set(cx - barW / 2f, cy - 2f * d, cx - barW / 2f + barW * prog.coerceAtLeast(0.08f), cy + 4f * d)
                paint.color = accent
                canvas.drawRoundRect(rect, 3f * d, 3f * d, paint)
                // arrow bouncing above the bar
                val ay = cy - 16f * d + sin(ph * 2f * PI.toFloat() * 2f) * 2.5f * d
                stroke.color = light
                stroke.strokeWidth = 2.4f * d
                canvas.drawLine(cx, ay - 6f * d, cx, ay + 6f * d, stroke)
                canvas.drawLine(cx, ay + 6f * d, cx - 4f * d, ay + 2f * d, stroke)
                canvas.drawLine(cx, ay + 6f * d, cx + 4f * d, ay + 2f * d, stroke)
            }
            GuideDemo.HAPTIC -> {
                val pw = w * 0.22f
                val phh = h * 0.60f
                rect.set(cx - pw / 2f, cy - phh / 2f, cx + pw / 2f, cy + phh / 2f)
                paint.color = ThemeManager.withAlpha(accent, 0.16f)
                canvas.drawRoundRect(rect, 7f * d, 7f * d, paint)
                stroke.color = ThemeManager.withAlpha(accent, 0.7f)
                stroke.strokeWidth = 1.5f * d
                canvas.drawRoundRect(rect, 7f * d, 7f * d, stroke)
                val ripple = (ph * 2f) % 1f
                stroke.color = ThemeManager.withAlpha(accent, (1f - ripple) * 0.85f)
                stroke.strokeWidth = 2f * d
                val rr = pw * 0.5f + ripple * w * 0.24f
                canvas.drawCircle(cx, cy, rr, stroke)
                stroke.color = ThemeManager.withAlpha(light, (1f - ripple) * 0.6f)
                canvas.drawCircle(cx, cy, rr * 0.6f, stroke)
                paint.color = accent
                canvas.drawCircle(cx, cy, 4f * d, paint)
            }
            GuideDemo.WIDGET -> {
                val cw = w * 0.76f
                val ch = h * 0.46f
                rect.set(cx - cw / 2f, cy - ch / 2f, cx + cw / 2f, cy + ch / 2f)
                paint.color = ThemeManager.withAlpha(p.cardTop, 0.95f)
                canvas.drawRoundRect(rect, 12f * d, 12f * d, paint)
                stroke.color = ThemeManager.withAlpha(accent, 0.55f)
                stroke.strokeWidth = 1.4f * d
                canvas.drawRoundRect(rect, 12f * d, 12f * d, stroke)
                paint.color = ThemeManager.withAlpha(p.textPrimary, 0.75f)
                rect.set(rect.left + 10f * d, rect.top + 7f * d, rect.left + cw * 0.48f, rect.top + 11f * d)
                canvas.drawRoundRect(rect, 2f * d, 2f * d, paint)
                paint.color = ThemeManager.withAlpha(p.textSecondary, 0.55f)
                rect.set(rect.left + 10f * d, rect.top + 14f * d, rect.left + cw * 0.36f, rect.top + 17f * d)
                canvas.drawRoundRect(rect, 1.5f * d, 1.5f * d, paint)
                // play button pulses
                val pulse = 1f + 0.08f * sin(ph * 2f * PI.toFloat() * 2f)
                val pr = ch * 0.24f * pulse
                val px = rect.right - 18f * d
                paint.color = accent
                canvas.drawCircle(px, cy, pr, paint)
                paint.color = 0xFFFFFFFF.toInt()
                path.reset()
                path.moveTo(px - pr * 0.3f, cy - pr * 0.45f)
                path.lineTo(px + pr * 0.5f, cy)
                path.lineTo(px - pr * 0.3f, cy + pr * 0.45f)
                path.close()
                canvas.drawPath(path, paint)
                // progress under the text
                rect.set(rect.left + 10f * d, rect.bottom - 8f * d, rect.right - 12f * d, rect.bottom - 5.5f * d)
                paint.color = p.inputBg
                canvas.drawRoundRect(rect, 1.5f * d, 1.5f * d, paint)
                val prog = (ph * 2f) % 1f
                rect.set(rect.left, rect.top, rect.left + rect.width() * prog, rect.bottom)
                paint.color = accent
                canvas.drawRoundRect(rect, 1.5f * d, 1.5f * d, paint)
            }
            GuideDemo.NOTIFICATION -> {
                val cw = w * 0.74f
                val ch = h * 0.44f
                val drop = (sin(ph * 2f * PI.toFloat() - PI.toFloat() / 2f) * 0.5f + 0.5f)
                val top = cy - ch / 2f - 6f * d + drop * 7f * d
                rect.set(cx - cw / 2f, top, cx + cw / 2f, top + ch)
                paint.color = ThemeManager.withAlpha(p.cardTop, 0.96f)
                canvas.drawRoundRect(rect, 11f * d, 11f * d, paint)
                stroke.color = ThemeManager.withAlpha(accent, 0.6f)
                stroke.strokeWidth = 1.3f * d
                canvas.drawRoundRect(rect, 11f * d, 11f * d, stroke)
                // small music icon circle
                paint.color = accent
                canvas.drawCircle(rect.left + 16f * d, rect.centerY(), 7f * d, paint)
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(rect.left + 14.2f * d, rect.centerY() + 2f * d, 2f * d, paint)
                rect.set(rect.left + 15f * d, rect.centerY() - 3f * d, rect.left + 17f * d, rect.centerY() + 2f * d)
                canvas.drawRect(rect, paint)
                // label bars
                paint.color = ThemeManager.withAlpha(p.textPrimary, 0.72f)
                rect.set(rect.left + 28f * d, top + ch * 0.28f, rect.left + 30f * d + cw * 0.36f, top + ch * 0.28f + 4f * d)
                canvas.drawRoundRect(rect, 2f * d, 2f * d, paint)
                paint.color = ThemeManager.withAlpha(p.textSecondary, 0.50f)
                rect.set(rect.left + 28f * d, top + ch * 0.56f, rect.left + 28f * d + cw * 0.24f, top + ch * 0.56f + 3f * d)
                canvas.drawRoundRect(rect, 1.5f * d, 1.5f * d, paint)
                // three controls on the right
                val bx = rect.right - 44f * d
                val by = rect.centerY()
                paint.color = 0xFFFFFFFF.toInt()
                path.reset()
                path.moveTo(bx - 5f * d, by - 4.5f * d)
                path.lineTo(bx - 5f * d, by + 4.5f * d)
                path.lineTo(bx + 2.5f * d, by)
                path.close()
                canvas.drawPath(path, paint)
                rect.set(bx + 14f * d, by - 4.5f * d, bx + 18f * d, by + 4.5f * d)
                canvas.drawRoundRect(rect, 1.5f * d, 1.5f * d, paint)
                rect.set(bx + 21f * d, by - 4.5f * d, bx + 25f * d, by + 4.5f * d)
                canvas.drawRoundRect(rect, 1.5f * d, 1.5f * d, paint)
                paint.color = accent
                path.reset()
                path.moveTo(bx + 35f * d, by - 4.5f * d)
                path.lineTo(bx + 35f * d, by + 4.5f * d)
                path.lineTo(bx + 28f * d, by)
                path.close()
                canvas.drawPath(path, paint)
            }
            GuideDemo.CROSSFADE -> {
                val left = w * 0.12f
                val right = w * 0.88f
                val midY = cy
                val amp = h * 0.22f
                stroke.strokeWidth = 2.4f * d
                for (k in 0..1) {
                    path.reset()
                    var i = 0
                    val steps = 36
                    while (i <= steps) {
                        val x = left + (right - left) * i / steps
                        val u = i / steps.toFloat()
                        val ampK = if (k == 0) (1f - ph).coerceAtLeast(0.15f) else ph.coerceAtLeast(0.15f)
                        val y = midY + sin(u * 2f * PI.toFloat() * 2f + ph * 2f * PI.toFloat()) * amp * ampK
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        i++
                    }
                    stroke.color = if (k == 0) ThemeManager.withAlpha(accent, 0.9f) else ThemeManager.withAlpha(light, 0.9f)
                    canvas.drawPath(path, stroke)
                }
                stroke.color = ThemeManager.withAlpha(p.textMuted, 0.5f)
                stroke.strokeWidth = 1.2f * d
                canvas.drawLine(left, cy + h * 0.32f, right, cy + h * 0.32f, stroke)
            }
            GuideDemo.SHUFFLE -> {
                val left = w * 0.22f
                val right = w * 0.78f
                val gap = h * 0.24f
                stroke.strokeWidth = 2.2f * d
                for (k in -1..1) {
                    val y = cy + k * gap
                    if (k == 0) {
                        stroke.color = ThemeManager.withAlpha(p.textMuted, 0.45f)
                        canvas.drawLine(left, y, right, y, stroke)
                    } else {
                        stroke.color = accent
                        canvas.drawLine(left, -y + cy * 2f, right, y, stroke)
                    }
                }
                val pos = (sin(ph * 2f * PI.toFloat() - PI.toFloat() / 2f) + 1f) / 2f
                val x = left + (right - left) * pos
                val yy = (cy - gap) + (gap * 2f) * pos
                paint.color = light
                canvas.drawCircle(x, yy, 4f * d, paint)
                paint.color = accent
                canvas.drawCircle(x, 2f * cy - yy, 3f * d, paint)
            }
            GuideDemo.REFRESH -> {
                val r = min(w, h) * 0.26f
                stroke.strokeWidth = 3.2f * d
                stroke.color = ThemeManager.withAlpha(accent, 0.25f)
                canvas.drawCircle(cx, cy, r, stroke)
                stroke.color = accent
                rect.set(cx - r, cy - r, cx + r, cy + r)
                canvas.drawArc(rect, ph * 360f, 250f, false, stroke)
                val a = (ph * 360f + 250f) * PI.toFloat() / 180f
                val ex = cx + cos(a) * r
                val ey = cy + sin(a) * r
                paint.color = accent
                path.reset()
                path.moveTo(ex, ey)
                path.lineTo(ex - cos(a + 0.6f) * 7f * d, ey - sin(a + 0.6f) * 7f * d)
                path.lineTo(ex - cos(a - 0.6f) * 7f * d, ey - sin(a - 0.6f) * 7f * d)
                path.close()
                canvas.drawPath(path, paint)
            }
            GuideDemo.FOLDER -> {
                val fw = w * 0.46f
                val fh = h * 0.44f
                rect.set(cx - fw / 2f, cy - fh / 2f + 3f * d, cx + fw / 2f, cy + fh / 2f + 3f * d)
                paint.color = ThemeManager.withAlpha(accent, 0.22f)
                canvas.drawRoundRect(rect, 8f * d, 8f * d, paint)
                rect.set(cx - fw / 2f, cy - fh / 2f, cx - fw / 2f + fw * 0.42f, cy - fh / 2f + 8f * d)
                canvas.drawRoundRect(rect, 4f * d, 4f * d, paint)
                rect.set(cx - fw / 2f, cy - fh * 0.28f, cx + fw / 2f, cy + fh / 2f)
                paint.color = ThemeManager.withAlpha(accent, 0.45f)
                canvas.drawRoundRect(rect, 7f * d, 7f * d, paint)
                // note drops into the folder
                val drop = (ph * 2f) % 1f
                val ny = cy - h * 0.36f + drop * h * 0.26f
                paint.color = light
                canvas.drawCircle(cx - 2f * d, ny + 5f * d, 4f * d, paint)
                rect.set(cx + 1f * d, ny - 9f * d, cx + 3.2f * d, ny + 5f * d)
                canvas.drawRect(rect, paint)
                rect.set(cx + 1f * d, ny - 9f * d, cx + 11f * d, ny - 6.5f * d)
                canvas.drawRect(rect, paint)
            }
            GuideDemo.PERMISSION -> {
                val s = min(w, h) * 0.28f
                path.reset()
                path.moveTo(cx, cy - s)
                path.lineTo(cx + s * 0.82f, cy - s * 0.55f)
                path.lineTo(cx + s * 0.82f, cy + s * 0.10f)
                path.cubicTo(cx + s * 0.82f, cy + s * 0.62f, cx + s * 0.30f, cy + s * 0.90f, cx, cy + s * 1.02f)
                path.cubicTo(cx - s * 0.30f, cy + s * 0.90f, cx - s * 0.82f, cy + s * 0.62f, cx - s * 0.82f, cy + s * 0.10f)
                path.lineTo(cx - s * 0.82f, cy - s * 0.55f)
                path.close()
                paint.color = ThemeManager.withAlpha(accent, 0.20f)
                canvas.drawPath(path, paint)
                stroke.color = accent
                stroke.strokeWidth = 2.4f * d
                canvas.drawPath(path, stroke)
                // check mark draws in
                val p2 = ((sin(ph * 2f * PI.toFloat() - PI.toFloat() / 2f) + 1f) / 2f).coerceIn(0.05f, 1f)
                stroke.color = light
                stroke.strokeWidth = 3.2f * d
                path.reset()
                path.moveTo(cx - s * 0.38f, cy + s * 0.02f)
                path.lineTo(cx - s * 0.08f, cy + s * 0.30f)
                if (p2 > 0.4f) {
                    val q = ((p2 - 0.4f) / 0.6f).coerceIn(0f, 1f)
                    path.lineTo(cx - s * 0.08f + s * 0.56f * q, cy + s * 0.30f - s * 0.56f * q)
                }
                canvas.drawPath(path, stroke)
            }
        }
    }

    private fun smooth(v: Float): Float = v * v * (3f - 2f * v)
}
