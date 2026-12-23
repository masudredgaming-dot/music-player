package com.masud.musicplayer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * Smooth animated switch used in Settings (v2.5). The thumb glides left/right when the
 * value changes, the track blends from soft surface to the theme accent, and the whole
 * control follows the active palette in every theme preset and Light/Dark mode.
 *
 * The parent row handles the tap, so the switch only displays state. Screen readers get
 * a clear ON/OFF state through the content description.
 */
class ToggleSwitchView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val thumbShadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private var progress = 0f
    private var animator: ValueAnimator? = null

    var isChecked: Boolean = false
        private set

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Updates the visual state; [animate] makes the thumb glide to the new side. */
    fun setChecked(value: Boolean, animate: Boolean = true) {
        if (isChecked == value && animator?.isRunning != true) {
            progress = if (value) 1f else 0f
            contentDescription = if (value) "On" else "Off"
            invalidate()
            return
        }
        isChecked = value
        contentDescription = if (value) "On" else "Off"
        val target = if (value) 1f else 0f
        try { animator?.cancel() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        if (!animate || UserData.lowPowerFlag) {
            progress = target
            invalidate()
            return
        }
        // v5.0.0: snappy spring on the thumb, then a small squash at the end of travel.
        val a = ValueAnimator.ofFloat(progress, target).apply {
            duration = 260L
            interpolator = MotionEngine.snappy
            addUpdateListener {
                progress = (it.animatedValue as Float).coerceIn(0f, 1f)
                invalidate()
            }
        }
        animator = a
        a.start()
        MotionEngine.toggleSquash(this)
    }

    override fun onDetachedFromWindow() {
        try { animator?.cancel() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        val w = resolveSize((50f * d).toInt(), widthMeasureSpec)
        val h = resolveSize((30f * d).toInt(), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val p = ThemeManager.palette(context)
        val d = resources.displayMetrics.density
        val pad = 2f * d
        val th = h - pad * 2f
        val t = progress.coerceIn(0f, 1f)

        rect.set(pad, pad, w - pad, h - pad)
        val radius = rect.height() / 2f

        // Track blends from soft surface (off) to accent (on).
        val offTrack = ThemeManager.blend(p.inputBg, p.cardStroke, 0.55f)
        val onTrack = if (p.dark) ThemeManager.blend(p.accent, p.accentDeep, 0.35f) else p.accent
        val trackColor = ThemeManager.blend(offTrack, onTrack, t)
        trackPaint.color = trackColor
        canvas.drawRoundRect(rect, radius, radius, trackPaint)

        // Inner rim: subtle light when on, card stroke when off.
        trackStroke.strokeWidth = 1.2f * d
        trackStroke.color = ThemeManager.blend(p.cardStroke, ThemeManager.lighten(p.accent, 0.55f), t)
        rect.inset(trackStroke.strokeWidth / 2f, trackStroke.strokeWidth / 2f)
        canvas.drawRoundRect(rect, radius - trackStroke.strokeWidth / 2f, radius - trackStroke.strokeWidth / 2f, trackStroke)
        rect.inset(-trackStroke.strokeWidth / 2f, -trackStroke.strokeWidth / 2f)

        // Gliding thumb with soft drop shadow and a top-left gloss.
        val r = th / 2f - 2.2f * d
        val leftCx = pad + r + 3f * d
        val rightCx = w - pad - r - 3f * d
        val cx = leftCx + (rightCx - leftCx) * t
        val cy = h / 2f
        thumbShadow.color = ThemeManager.withAlpha(android.graphics.Color.BLACK, if (p.dark) 0.42f else 0.20f)
        canvas.drawCircle(cx, cy + 1.4f * d, r, thumbShadow)
        val thumbColor = ThemeManager.blend(
            ThemeManager.lighten(p.cardTop, 0.25f),
            android.graphics.Color.WHITE,
            if (p.dark) 0.10f + 0.55f * t else 0.85f
        )
        thumbPaint.color = thumbColor
        canvas.drawCircle(cx, cy, r, thumbPaint)
        rimPaint.strokeWidth = 1f * d
        rimPaint.color = ThemeManager.withAlpha(android.graphics.Color.WHITE, if (p.dark) 0.30f else 0.65f)
        canvas.drawCircle(cx, cy, r - rimPaint.strokeWidth / 2f, rimPaint)
        // Specular dot.
        thumbPaint.color = ThemeManager.withAlpha(android.graphics.Color.WHITE, if (p.dark) 0.55f else 0.85f)
        canvas.drawCircle(cx - r * 0.32f, cy - r * 0.34f, r * 0.28f, thumbPaint)
    }
}
