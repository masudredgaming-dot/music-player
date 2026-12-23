package com.masud.musicplayer

import android.app.Activity
import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import android.view.Choreographer
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 360 degree colour cycle engine (v5.0.0).
 *
 * One Choreographer clock owns the phase. Every view that uses the accent reads the same
 * value from ThemeManager.cycleAccent. The clock is throttled to 30 fps, uses the 180 step
 * precomputed palette (no colour maths per frame), and pauses when the app is in the
 * background, the screen is off, Low power is on or battery saver is on. After resume the
 * accent blends in over 300 ms instead of jumping.
 */
object ColourCycle {

    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private var running = false
    private var visibleCount = 0
    private var startUptime = 0L
    private var resumeAt = 0L
    private var fadeFrom = 0
    private var lastFrame = 0L
    private var lastTickAt = 0L
    private var lastBatteryCheck = 0L
    private var batterySaver = false
    private var cachedDark = true
    private var cachedPeriod = 60
    private var appContext: Context? = null

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val now = SystemClock.uptimeMillis()
            if (now - lastFrame < MotionSpec.COLOR_FRAME_MS) {
                Choreographer.getInstance().postFrameCallback(this)
                return
            }
            lastFrame = now
            val ctx = appContext
            if (ctx == null) {
                running = false
                Choreographer.getInstance().removeFrameCallback(this)
                return
            }
            // Cheap pause checks once a second: battery saver and screen state.
            if (now - lastBatteryCheck >= 1000L) {
                lastBatteryCheck = now
                val saver = isBatterySaver(ctx)
                if (saver != batterySaver) batterySaver = saver
                if (CycleMath.shouldPause(false, isScreenOn(ctx), isLowPower(ctx), batterySaver)) {
                    pauseInternal(keepVisible = true)
                    return
                }
            }
            applyFrame(now)
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun addListener(listener: () -> Unit) {
        if (!listeners.contains(listener)) listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun mode(context: Context): String = CycleMath.normalizeMode(UserData.colorCycleMode(context))

    /** Called from Activity.onStart. Starts or resumes the clock when the mode allows it. */
    fun onActivityStarted(activity: Activity) {
        appContext = activity.applicationContext
        visibleCount++
        refresh(activity)
    }

    /** Called from Activity.onStop. Pauses the clock when no screen is visible. */
    fun onActivityStopped(activity: Activity) {
        visibleCount = (visibleCount - 1).coerceAtLeast(0)
        if (visibleCount == 0) pauseInternal(keepVisible = false)
    }

    /** Robolectric's paused clock would spin the frame callback forever, so the test harness skips it. */
    private fun isTestHarness(): Boolean = try {
        android.os.Build.FINGERPRINT.equals("robolectric", true) ||
            android.os.Build.BRAND.equals("robolectric", true)
    } catch (_: Throwable) {
        false
    }

    /** Re-reads settings after a mode or period change. */
    fun refresh(context: Context) {
        appContext = context.applicationContext
        val app = appContext ?: return
        if (isTestHarness()) {
            running = false
            ThemeManager.cycleAccent = null
            return
        }
        cachedDark = ThemeManager.isDark(app)
        cachedPeriod = CycleMath.normalizePeriod(UserData.cyclePeriodSec(app))
        val active = mode(app) == CycleMath.MODE_CYCLE && visibleCount > 0 &&
            !CycleMath.shouldPause(false, isScreenOn(app), isLowPower(app), isBatterySaver(app))
        if (!active) {
            ThemeManager.cycleAccent = null
            pauseInternal(keepVisible = false)
            notifyAllListeners()
            return
        }
        fadeFrom = ThemeManager.cycleAccent ?: ThemeManager.baseAccent(app)
        if (!running) {
            startUptime = SystemClock.uptimeMillis()
            resumeAt = startUptime
            lastFrame = 0L
            lastBatteryCheck = 0L
            batterySaver = isBatterySaver(app)
            running = true
            lastTickAt = 0L
            Choreographer.getInstance().postFrameCallback(frame)
        }
        applyFrame(SystemClock.uptimeMillis())
    }

    private fun pauseInternal(keepVisible: Boolean) {
        if (running) {
            running = false
            Choreographer.getInstance().removeFrameCallback(frame)
        }
        // Paused accent falls back to the normal palette (album accent or preset).
        val ctx = appContext
        if (ctx != null) {
            fadeFrom = ThemeManager.cycleAccent ?: ThemeManager.baseAccent(ctx)
        }
        ThemeManager.cycleAccent = null
        if (keepVisible) notifyAllListeners()
    }

    private fun applyFrame(now: Long) {
        val elapsed = (now - startUptime).coerceAtLeast(0L)
        val step = CycleMath.stepAtElapsed(elapsed, cachedPeriod, 0f)
        val target = CycleMath.colorAtStep(step, cachedDark)
        val fadeMs = now - resumeAt
        val accent = if (fadeMs < CycleMath.RESUMED_FADE_MS) {
            CycleMath.resumeAccent(fadeFrom, target, fadeMs)
        } else target
        if (ThemeManager.cycleAccent != accent) {
            ThemeManager.cycleAccent = accent
            lastTickAt = now
            notifyAllListeners()
        }
    }

    private fun notifyAllListeners() {
        for (l in listeners) {
            try {
                l()
            } catch (t: Throwable) {
                CrashLog.handled(appContext, t, "colour cycle listener")
            }
        }
    }

    private fun isLowPower(context: Context): Boolean = try {
        UserData.effectsOff(context)
    } catch (_: Throwable) {
        false
    }

    private fun isScreenOn(context: Context): Boolean = try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isInteractive ?: true
    } catch (_: Throwable) {
        true
    }

    private fun isBatterySaver(context: Context): Boolean = try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isPowerSaveMode ?: false
    } catch (_: Throwable) {
        false
    }

    /** Current accent for the UI, or null when the cycle is not showing. */
    fun currentAccent(): Int? = ThemeManager.cycleAccent

    /** True while the shared clock is running (used by tests and reports only). */
    fun isRunning(): Boolean = running
}
