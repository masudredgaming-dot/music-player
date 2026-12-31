package com.masud.musicplayer

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Small in-app snackbar drawn in the clay style instead of a plain system Toast.
 * One message shows at a time. Falls back to a Toast when there is no activity window.
 */
object ClaySnack {
    private var current: View? = null
    private var currentDecor: ViewGroup? = null

    fun show(context: Context?, message: String) {
        if (context == null || message.isBlank()) return
        val translated = Localizer.text(context, message)
        val activity = findActivity(context)
        if (activity == null || activity.isFinishing) {
            try {
                Toast.makeText(context.applicationContext, translated, Toast.LENGTH_SHORT).show()
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            return
        }
        try {
            val decor = activity.window.decorView as? ViewGroup ?: return
            removeCurrent()
            val p = ThemeManager.palette(activity)
            val density = activity.resources.displayMetrics.density
            val tv = TextView(activity).apply {
                text = translated
                textSize = 14f
                setTextColor(p.textPrimary)
                maxLines = 3
                gravity = Gravity.CENTER
                setPadding((18 * density).toInt(), (12 * density).toInt(), (18 * density).toInt(), (12 * density).toInt())
                background = ThemeManager.clayPanelDrawable(activity, 26f)
                elevation = 10f * density
            }
            val lp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                bottomMargin = (104 * density).toInt()
                marginStart = (24 * density).toInt()
                marginEnd = (24 * density).toInt()
            }
            decor.addView(tv, lp)
            current = tv
            currentDecor = decor
            ClayMotion.springIn(tv, offsetDp = 18f, duration = 260L, fromScale = 0.94f)
            tv.postDelayed({
                if (current === tv) {
                    tv.animate().cancel()
                    tv.animate().alpha(0f).translationY(12f * density).setDuration(180L)
                        .withEndAction { removeCurrent() }.start()
                }
            }, 2400L)
        } catch (_: Throwable) {
            try {
                Toast.makeText(context.applicationContext, translated, Toast.LENGTH_SHORT).show()
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
    }

    private fun removeCurrent() {
        val old = current
        current = null
        try {
            (old?.parent as? ViewGroup)?.removeView(old)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        currentDecor = null
    }

    private fun findActivity(context: Context): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }
}
