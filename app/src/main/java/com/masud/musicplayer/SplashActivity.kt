package com.masud.musicplayer

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/**
 * Live opening scene: a Canvas animation drawn from the saved theme colours.
 * Tapping skips it. When music is already playing from the service the splash is short,
 * and the hand-off to the main screen uses a cross fade so no blank frame shows.
 */
class SplashActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private var opened = false
    private var splash: SplashView? = null

    private val openMain = Runnable { openMainScreen() }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        try {
            Player.init(this)
            val playing = try {
                Player.current != null && Player.wantsPlay
            } catch (_: Throwable) {
                false
            }
            handler.postDelayed(openMain, if (playing) 520L else 1650L)

            // Paint the window first so the hand-off never flashes an empty colour.
            ThemeManager.apply(this)
            setContentView(R.layout.activity_splash)
            val view = findViewById<SplashView>(R.id.splash_view)
            splash = view
            view.durationMs = if (playing) 480L else 1400L
            view.onFinished = { openMainScreen() }
            view.start()
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "splash")
            openMainScreen()
        }
    }

    private fun openMainScreen() {
        if (opened || isFinishing) return
        opened = true
        handler.removeCallbacks(openMain)
        try {
            startActivity(Intent(this, MainActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "splash open main")
        }
        try {
            finish()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(openMain)
        splash?.onFinished = null
        super.onDestroy()
    }
}
