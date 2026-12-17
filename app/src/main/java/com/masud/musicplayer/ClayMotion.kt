package com.masud.musicplayer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.Interpolator
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Cheap native motion helpers for the clay surfaces.
 *
 * Everything here only touches scale, alpha, translation, rotation and colour, so a frame
 * never triggers a layout pass or a bitmap decode. Tickers stop when a view goes away.
 */
object ClayMotion {

    /** Hand-written damped spring: starts fast and settles with a small overshoot. */
    class SpringInterpolator(
        private val damping: Float = 7.5f,
        private val frequency: Float = 5.2f
    ) : Interpolator {
        override fun getInterpolation(input: Float): Float {
            val t = input.coerceIn(0f, 1f)
            val e = exp(-damping * t)
            return (1f - e * (cos(frequency * t) + (damping / frequency) * sin(frequency * t))).toFloat()
        }
    }

    private val spring = SpringInterpolator()
    private val softDecel = DecelerateInterpolator()
    private const val PRESS_SCALE = 0.96f
    private const val PRESS_MS = 80L
    private const val RELEASE_MS = 220L

    /**
     * Adds spring press feedback to every clickable view in one pass, plus a subtle 3D
     * parallax tilt on cards and tiles while a finger moves over them.
     */
    fun install(root: View?) {
        if (root == null) return
        if (root.isClickable && root.getTag(R.id.tag_clay_motion) != true) {
            root.setTag(R.id.tag_clay_motion, true)
            // v2.3: no 3D tilt on cards, so text and icons stay crisp and upright.
            val tilt = false
            if (tilt) {
                root.cameraDistance = 9000f * root.resources.displayMetrics.density
            }
            root.setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        try {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                        } catch (_: Throwable) {
                        }
                        view.animate().cancel()
                        view.animate().scaleX(PRESS_SCALE).scaleY(PRESS_SCALE)
                            .setDuration(PRESS_MS).setInterpolator(softDecel).start()
                    }
                    MotionEvent.ACTION_MOVE -> if (tilt) {
                        val w = view.width.coerceAtLeast(1)
                        val h = view.height.coerceAtLeast(1)
                        val dx = (event.x / w - 0.5f).coerceIn(-0.5f, 0.5f)
                        val dy = (event.y / h - 0.5f).coerceIn(-0.5f, 0.5f)
                        view.rotationY = dx * 7f
                        view.rotationX = -dy * 6f
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> release(view)
                }
                false
            }
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) install(root.getChildAt(i))
        }
    }

    private fun isTiltable(view: View): Boolean {
        val name = try {
            if (view.id == View.NO_ID) "" else view.resources.getResourceEntryName(view.id)
        } catch (_: Exception) {
            ""
        }
        return name == "hero_card" || name == "studio_card" || name == "fx_card" ||
            name == "continue_card" || name == "dl_card" || name == "sheet_panel" ||
            name.startsWith("row_") || name.startsWith("tile_") || name == "stat_card"
    }

    fun release(view: View) {
        view.animate().cancel()
        val a = view.animate().scaleX(1f).scaleY(1f)
            .setDuration(RELEASE_MS).setInterpolator(spring)
        if (view.rotationX != 0f || view.rotationY != 0f) {
            a.rotationX(0f).rotationY(0f)
        }
        a.start()
    }

    fun pulse(view: View) {
        view.animate().cancel()
        view.scaleX = 1f
        view.scaleY = 1f
        view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(70L)
            .setInterpolator(softDecel)
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).setDuration(260L)
                    .setInterpolator(spring).start()
            }.start()
    }

    /** Lifts a view into place with a spring: rise + fade + small scale settle. */
    fun springIn(
        view: View,
        offsetDp: Float = 14f,
        duration: Long = 300L,
        delay: Long = 0L,
        fromScale: Float = 0.96f
    ) {
        val dy = view.resources.displayMetrics.density * offsetDp
        view.animate().cancel()
        view.alpha = 0f
        view.translationY = dy
        view.scaleX = fromScale
        view.scaleY = fromScale
        view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setStartDelay(delay).setDuration(duration).setInterpolator(spring).start()
    }

    fun animateIn(view: View, offsetDp: Float = 10f, duration: Long = 260L, delay: Long = 0L) {
        springIn(view, offsetDp, duration, delay, 1f)
    }

    /** Page swap: the new content rises with a soft spring. */
    fun pageTransition(container: View?) {
        if (container == null) return
        val d = container.resources.displayMetrics.density
        container.animate().cancel()
        container.alpha = 0.2f
        container.translationY = d * 16f
        container.scaleX = 0.992f
        container.scaleY = 0.992f
        container.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setDuration(260L).setInterpolator(spring).start()
    }

    /** Staggered header entrance. Offsets are capped so it never feels slow. */
    fun stagger(vararg views: View) {
        views.forEachIndexed { index, view ->
            springIn(view, offsetDp = 12f, duration = 300L, delay = index * 55L, fromScale = 0.97f)
        }
    }

    /** Staggered list row entrance, capped to the first visible rows. */
    fun rowIn(view: View, position: Int) {
        val delay = (position.coerceIn(0, 9)) * 22L
        view.animate().cancel()
        view.alpha = 0f
        view.translationY = view.resources.displayMetrics.density * 10f
        view.animate().alpha(0.94f).translationY(0f)
            .setStartDelay(delay).setDuration(240L).setInterpolator(spring).start()
    }

    fun show(view: View) {
        view.animate().cancel()
        view.animate().setListener(null)
        view.visibility = View.VISIBLE
        view.alpha = 0f
        view.translationY = view.resources.displayMetrics.density * 10f
        view.scaleX = 0.97f
        view.scaleY = 0.97f
        view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setDuration(280L).setInterpolator(spring).start()
    }

    fun setVisible(view: View, visible: Boolean) {
        if (visible) {
            if (view.visibility != View.VISIBLE) show(view)
        } else if (view.visibility == View.VISIBLE) {
            hide(view)
        }
    }

    fun hide(view: View) {
        if (view.visibility != View.VISIBLE) return
        view.animate().cancel()
        view.animate().setListener(null)
        view.animate().alpha(0f).translationY(view.resources.displayMetrics.density * 6f)
            .setDuration(140L).setInterpolator(softDecel)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    view.visibility = View.GONE
                    view.alpha = 1f
                    view.translationY = 0f
                    view.animate().setListener(null)
                }
            }).start()
    }

    /** Quick fade out/in when a setting state label changes text. */
    fun swapText(view: TextView, text: String) {
        if (view.text?.toString() == text) return
        view.animate().cancel()
        view.animate().alpha(0f).setDuration(80L).withEndAction {
            view.text = text
            view.animate().alpha(1f).setDuration(170L).start()
        }.start()
    }

    /** Smooth colour morph for tab labels, toggles and chips. */
    fun animateColor(from: Int, to: Int, duration: Long = 200L, onColor: (Int) -> Unit) {
        val anim = ValueAnimator.ofObject(ArgbEvaluator(), from, to)
        anim.duration = duration
        anim.interpolator = softDecel
        anim.addUpdateListener { onColor(it.animatedValue as Int) }
        anim.start()
    }

    /** Subtle breathing scale for the main play button while music plays. */
    fun breathe(view: View, on: Boolean) {
        val tag = R.id.tag_breath
        (view.getTag(tag) as? ValueAnimator)?.let { it.cancel() }
        if (!on) {
            view.setTag(tag, null)
            view.animate().cancel()
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        val anim = ValueAnimator.ofFloat(1f, 1.035f, 1f).apply {
            duration = 1900L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                val v = it.animatedValue as Float
                view.scaleX = v
                view.scaleY = v
            }
        }
        view.setTag(tag, anim)
        anim.start()
    }

    /** Gentle idle float used for the artwork when playback is paused. */
    fun float(view: View, on: Boolean) {
        val tag = R.id.tag_float
        (view.getTag(tag) as? ValueAnimator)?.let { it.cancel() }
        if (!on) {
            view.setTag(tag, null)
            view.animate().cancel()
            view.translationY = 0f
            return
        }
        val amp = view.resources.displayMetrics.density * 5f
        val anim = ValueAnimator.ofFloat(0f, -amp, 0f).apply {
            duration = 2800L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { view.translationY = it.animatedValue as Float }
        }
        view.setTag(tag, anim)
        anim.start()
    }
}
