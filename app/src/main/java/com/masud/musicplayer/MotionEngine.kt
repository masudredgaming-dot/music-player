package com.masud.musicplayer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.Interpolator
import android.widget.AbsListView
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.TextView
import java.util.concurrent.Executors
import kotlin.math.abs

/** One shared background executor for small jobs (screen building, file copy). */
object AppExecutors {
    private val pool = Executors.newFixedThreadPool(2)
    fun bg(task: () -> Unit) {
        pool.execute {
            try {
                task()
            } catch (t: Throwable) {
                CrashLog.handled(null, t, "background task")
            }
        }
    }
}

/**
 * One shared motion engine for v5.0.0.
 *  - Physics springs (snappy, smooth, gentle) using the same values as MotionSpec.
 *  - One global switch: Animations off, Low power, or Android "Remove animations" jumps
 *    straight to the end state.
 *  - Push and pop transitions, interactive edge-swipe back, shared element morph helper,
 *    collapsing title helper, row swipe actions and blur-behind for sheets.
 * Everything only animates translation, scale, alpha and colour.
 */
object MotionEngine {

    class SpringInterpolator(private val spec: MotionSpec.Spring) : Interpolator {
        override fun getInterpolation(input: Float): Float {
            if (input >= 1f) return 1f
            return spec.value(input, seconds = 0.40f).coerceIn(-0.25f, 1.35f)
        }
    }

    val snappy: Interpolator = SpringInterpolator(MotionSpec.SNAPPY)
    val smooth: Interpolator = SpringInterpolator(MotionSpec.SMOOTH)
    val gentle: Interpolator = SpringInterpolator(MotionSpec.GENTLE)

    /** Echo of Settings.Global.ANIMATOR_DURATION_SCALE (0 = Remove animations). */
    fun animatorScale(context: Context): Float = try {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    } catch (_: Throwable) {
        1f
    }

    /** True only when motion is allowed: Animations on, Low power off, system scale not 0. */
    fun motionOn(context: Context): Boolean {
        if (animatorScale(context) == 0f) return false
        return try {
            !UserData.effectsOffFlag && !UserData.effectsOff(context)
        } catch (_: Throwable) {
            false
        }
    }

    fun haptic(view: View, medium: Boolean = false) {
        try {
            if (UserData.haptics(view.context)) {
                view.performHapticFeedback(
                    if (medium) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY
                )
            }
        } catch (_: Throwable) {
            // harmless: haptics are optional on some devices
        }
    }

    fun pressIn(view: View) {
        if (!motionOn(view.context)) return
        view.animate().cancel()
        view.animate().scaleX(MotionSpec.PRESS_SCALE).scaleY(MotionSpec.PRESS_SCALE)
            .setDuration(90L).setInterpolator(smooth).start()
    }

    fun pressOut(view: View, spring: Interpolator = snappy) {
        view.animate().cancel()
        val d = if (motionOn(view.context)) 280L else 0L
        view.animate().scaleX(1f).scaleY(1f).setDuration(d).setInterpolator(spring).start()
    }

    // ---------------------------------------------------------------- transitions

    /** Push: new screen slides in from the right (30% parallax on the old screen). */
    fun push(activity: Activity) {
        if (animatorScale(activity) == 0f) {
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(0, 0)
            return
        }
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(R.anim.v5_push_in, R.anim.v5_push_out)
    }

    /** Pop: mirror of push, used by the edge swipe and push screens. */
    fun pop(activity: Activity) {
        if (animatorScale(activity) == 0f) {
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(0, 0)
            return
        }
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(R.anim.v5_pop_in, R.anim.v5_pop_out)
    }

    fun startPush(activity: Activity, intent: Intent) {
        activity.startActivity(intent)
        push(activity)
    }

    /**
     * Interactive edge-swipe back: a transparent 20 dp strip on the left edge follows the
     * finger 1:1 and moves the screen. Release past 40% width or above 800 dp/s completes
     * the pop; otherwise the screen springs back.
     */
    fun installEdgeBack(activity: Activity) {
        val decor = activity.window.decorView as? ViewGroup ?: return
        val density = activity.resources.displayMetrics.density
        val stripWidth = EdgeSwipeMath.edgePx(density).toInt().coerceAtLeast(12)
        val strip = View(activity)
        strip.contentDescription = "Edge back"
        strip.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0f
            private var startY = 0f
            private var startT = 0L
            private var dragging = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                val content: View = activity.findViewById(android.R.id.content) ?: return false
                val width = content.width.coerceAtLeast(1)
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = event.rawX
                        startY = event.rawY
                        startT = System.currentTimeMillis()
                        dragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - startX).coerceAtLeast(0f)
                        val dy = event.rawY - startY
                        if (!dragging && dx > 8f * density && abs(dx) > abs(dy)) dragging = true
                        if (dragging && motionOn(activity)) {
                            content.translationX = dx.coerceAtMost(width.toFloat())
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val dx = (event.rawX - startX).coerceAtLeast(0f)
                        val dt = (System.currentTimeMillis() - startT).coerceAtLeast(1L)
                        val fraction = EdgeSwipeMath.dragFraction(dx, width)
                        val velocityDp = (dx / density) / (dt / 1000f)
                        if (dragging && event.actionMasked == MotionEvent.ACTION_UP &&
                            EdgeSwipeMath.shouldComplete(fraction, velocityDp)
                        ) {
                            if (motionOn(activity)) {
                                content.animate().translationX(width.toFloat()).setDuration(200L)
                                    .setInterpolator(smooth)
                                    .setListener(object : AnimatorListenerAdapter() {
                                        override fun onAnimationEnd(animation: Animator) {
                                            content.translationX = 0f
                                            content.animate().setListener(null)
                                            activity.finish()
                                            pop(activity)
                                        }
                                    }).start()
                            } else {
                                content.translationX = 0f
                                activity.finish()
                                pop(activity)
                            }
                        } else {
                            content.animate().translationX(0f).setDuration(
                                if (motionOn(activity)) 260L else 0L
                            ).setInterpolator(snappy).start()
                        }
                        dragging = false
                        return true
                    }
                    else -> return false
                }
            }
        })
        try {
            decor.addView(
                strip,
                FrameLayout.LayoutParams(stripWidth, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START or Gravity.TOP)
            )
        } catch (_: Throwable) {
            // harmless: decor is not a FrameLayout on some OEM skins
        }
    }

    /** API 31+ blur behind the window (sound sheet, top bar host). Older versions keep the dim. */
    fun blurBehind(activity: Activity, radiusDp: Float = 22f) {
        if (Build.VERSION.SDK_INT < 31) return
        if (!motionOn(activity)) return
        try {
            val lp = activity.window.attributes
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            lp.blurBehindRadius = (radiusDp * activity.resources.displayMetrics.density).toInt()
            activity.window.attributes = lp
        } catch (_: Throwable) {
            // harmless: blur is optional on low end devices
        }
    }

    // ---------------------------------------------------------------- shared element morph

    private const val EXTRA_LEFT = "morph_left"
    private const val EXTRA_TOP = "morph_top"
    private const val EXTRA_WIDTH = "morph_width"
    private const val EXTRA_HEIGHT = "morph_height"

    /** Copies the mini artwork rectangle into the intent before opening Now Playing. */
    fun putMorphSource(intent: Intent, source: View?) {
        if (source == null) return
        try {
            val loc = IntArray(2)
            source.getLocationOnScreen(loc)
            if (source.width <= 0 || source.height <= 0) return
            intent.putExtra(EXTRA_LEFT, loc[0])
            intent.putExtra(EXTRA_TOP, loc[1])
            intent.putExtra(EXTRA_WIDTH, source.width)
            intent.putExtra(EXTRA_HEIGHT, source.height)
        } catch (_: Throwable) {
            // harmless: no morph source, screen opens normally
        }
    }

    /**
     * Grows the album art from the mini player rectangle to the Now Playing disc with the
     * snappy spring. Title and artist cross-fade in. Safe when the song changes during the
     * morph: only translation and scale are animated, so the normal cover cross-fade runs.
     */
    fun playHeroMorph(activity: Activity, art: View, vararg fadeIn: View) {
        val intent = activity.intent
        if (!intent.hasExtra(EXTRA_WIDTH) || !motionOn(activity)) return
        val sx = intent.getIntExtra(EXTRA_LEFT, 0)
        val sy = intent.getIntExtra(EXTRA_TOP, 0)
        val sw = intent.getIntExtra(EXTRA_WIDTH, 0)
        val sh = intent.getIntExtra(EXTRA_HEIGHT, 0)
        intent.removeExtra(EXTRA_LEFT)
        intent.removeExtra(EXTRA_TOP)
        intent.removeExtra(EXTRA_WIDTH)
        intent.removeExtra(EXTRA_HEIGHT)
        if (sw <= 0 || sh <= 0) return
        art.post {
            if (activity.isFinishing || activity.isDestroyed) return@post
            val w = art.width
            val h = art.height
            if (w <= 0 || h <= 0) return@post
            val loc = IntArray(2)
            art.getLocationOnScreen(loc)
            val targetCx = loc[0] + w / 2f
            val targetCy = loc[1] + h / 2f
            val startCx = sx + sw / 2f
            val startCy = sy + sh / 2f
            val scale = (sw.toFloat() / w.toFloat()).coerceIn(0.3f, 1.2f)
            art.animate().cancel()
            art.translationX = startCx - targetCx
            art.translationY = startCy - targetCy
            art.scaleX = scale
            art.scaleY = scale
            // Corner radius is the disc oval, so the round shape already matches both ends.
            art.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(360L).setInterpolator(snappy).start()
            fadeIn.forEachIndexed { index, view ->
                view.animate().cancel()
                view.alpha = 0f
                view.animate().alpha(1f).setStartDelay(70L + index * 30L)
                    .setDuration(MotionSpec.STANDARD_MS).start()
            }
        }
    }

    // ---------------------------------------------------------------- collapsing title

    /**
     * Home title collapses from 34 sp to 17 sp as the list scrolls. Once the title is in
     * its small state it stays there while the list moves, like a large title bar.
     */
    fun attachCollapsingTitle(list: ListView, title: TextView) {
        val d = title.resources.displayMetrics.density
        val bigPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 34f, title.resources.displayMetrics)
        val smallPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 17f, title.resources.displayMetrics)
        val range = 120f * d
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, bigPx)
        list.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView?, scrollState: Int) {}
            override fun onScroll(
                view: AbsListView?, firstVisibleItem: Int, visibleItemCount: Int, totalItemCount: Int
            ) {
                if (view == null || view.childCount == 0) return
                val top = view.getChildAt(0)?.top ?: 0
                val scrolled = if (firstVisibleItem > 0) range + abs(top) else abs(top).toFloat()
                val t = (scrolled / range).coerceIn(0f, 1f)
                val px = bigPx + (smallPx - bigPx) * t
                if (abs(title.textSize - px) > 0.5f) {
                    title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
                }
            }
        })
    }

    // ---------------------------------------------------------------- row swipe actions

    /** Draws the swipe action strip over a song row: blue Play next, pink Favorite. */
    class RowSwipeDrawable(private val density: Float) : Drawable() {
        var progress = 0f
            set(value) {
                val v = value.coerceIn(0f, 1f)
                if (v == field) return
                field = v
                invalidateSelf()
            }
        private val region = 128f * density
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 12f * density
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF2F7BFF.toInt()
        }
        private val fav = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFF4D9A.toInt()
        }
        private val radius = 18f * density

        override fun draw(canvas: Canvas) {
            if (progress <= 0.01f) return
            val b = bounds
            val w = region * progress.coerceAtMost(1f)
            val right = b.right.toFloat()
            val top = b.top + 3f * density
            val bottom = b.bottom - 3f * density
            // Blue Play next runs from the right to the middle; pink Favorite takes the
            // last part of a full swipe.
            val split = right - w * 0.5f
            bg.color = fill.color
            canvas.drawRoundRect(split, top, right, bottom, radius, radius, bg)
            if (progress > 0.5f) {
                bg.color = fav.color
                val favLeft = right - w
                canvas.drawRoundRect(favLeft, top, split + radius, bottom, radius, radius, bg)
            }
            if (progress > 0.35f) {
                val cy = (top + bottom) / 2f - (text.ascent() + text.descent()) / 2f
                canvas.drawText("Play next", (split + right) / 2f, cy, text)
            }
            if (progress > 0.62f) {
                val cy = (top + bottom) / 2f - (text.ascent() + text.descent()) / 2f
                canvas.drawText("Favorite", right - w * 0.25f, cy, text)
            }
        }

        override fun setAlpha(alpha: Int) {
            bg.alpha = alpha
            text.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            bg.colorFilter = colorFilter
            text.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /**
     * Swipe a song row left: the blue Play next zone appears first, then the pink Favorite
     * zone. Release past 50% runs Play next; past 85% runs Favorite. A haptic fires at the
     * action point. Taps and long presses keep working.
     */
    fun installRowSwipe(row: View, onPlayNext: () -> Unit, onFavorite: () -> Unit) {
        val density = row.resources.displayMetrics.density
        val slop = 10f * density
        val drawable = RowSwipeDrawable(density)
        row.foreground = drawable
        var actionArmed = 0
        row.setOnTouchListener(object : View.OnTouchListener {
            private var downX = 0f
            private var downY = 0f
            private var downT = 0L
            private var dragging = false
            private var longFired = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX
                        downY = e.rawY
                        downT = System.currentTimeMillis()
                        dragging = false
                        longFired = false
                        actionArmed = 0
                        pressIn(v)
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (!dragging && dx < -slop && abs(dx) > abs(dy)) {
                            dragging = true
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                            pressOut(v)
                        }
                        if (dragging) {
                            drawable.progress = (-dx) / (128f * density)
                            val armed = when {
                                drawable.progress > 0.85f -> 2
                                drawable.progress > 0.50f -> 1
                                else -> 0
                            }
                            if (armed > actionArmed) {
                                haptic(v, medium = armed == 2)
                            }
                            actionArmed = maxOf(actionArmed, armed)
                        } else if (!longFired && System.currentTimeMillis() - downT >= 420L) {
                            longFired = true
                            haptic(v, medium = true)
                            v.performLongClick()
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        val dt = System.currentTimeMillis() - downT
                        pressOut(v)
                        when {
                            dragging && drawable.progress > 0.85f -> {
                                drawable.progress = 0f
                                onFavorite()
                                haptic(v)
                            }
                            dragging && drawable.progress > 0.50f -> {
                                drawable.progress = 0f
                                onPlayNext()
                                haptic(v)
                            }
                            dragging -> drawable.progress = 0f
                            !longFired && dt < 420L -> v.performClick()
                        }
                        dragging = false
                        return true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        drawable.progress = 0f
                        pressOut(v)
                        dragging = false
                        return true
                    }
                }
                return false
            }
        })
    }

    /** Small squash at the end of travel for a toggle thumb, using the snappy spring. */
    fun toggleSquash(view: View) {
        if (!motionOn(view.context)) return
        view.animate().cancel()
        view.animate().scaleX(0.94f).scaleY(1.06f).setDuration(80L).setInterpolator(smooth)
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).setDuration(240L)
                    .setInterpolator(snappy).start()
            }.start()
    }

    /** Pop-in for value chips on sliders: scale from 0.8 and fade. */
    fun chipPop(view: View) {
        if (!motionOn(view.context)) {
            view.alpha = 1f
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        view.animate().cancel()
        view.alpha = 0f
        view.scaleX = 0.8f
        view.scaleY = 0.8f
        view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(MotionSpec.MICRO_MS)
            .setInterpolator(snappy).start()
    }
}
