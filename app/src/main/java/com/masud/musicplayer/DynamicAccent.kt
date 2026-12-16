package com.masud.musicplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/**
 * Dynamic accent colour from the current album cover (optional, default off).
 * The cover is decoded small on a background thread, the dominant vivid colour is picked
 * and passed to ThemeManager. The saved Design Studio accent is not changed.
 */
object DynamicAccent {

    private val pool = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var lastKey: String? = null
    private var generation = 0

    fun apply(context: Context, song: Song?) {
        val app = context.applicationContext
        if (!UserData.optBool(app, UserData.OPT_DYNAMIC_ACCENT, false)) {
            if (ThemeManager.albumAccent != null) {
                ThemeManager.setAlbumAccent(null)
            }
            lastKey = null
            return
        }
        val uri = song?.artworkUri
        if (song == null || uri == null) return
        val key = uri.toString()
        if (key == lastKey) return
        lastKey = key
        val gen = ++generation
        val dark = ThemeManager.isDark(app)
        pool.execute {
            val bitmap = decode(app, uri)
            val color = bitmap?.let { pickAccent(it, dark) } ?: blendFromPreset(app, dark)
            main.post {
                if (gen != generation) return@post
                ThemeManager.setAlbumAccent(color)
                Player.notifyThemeChanged()
            }
        }
    }

    fun refresh(context: Context) {
        lastKey = null
        apply(context, Player.current)
    }

    private fun decode(context: Context, uri: Uri): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 72) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (_: Throwable) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    /** Picks the most common vivid colour from a small cover bitmap. */
    fun pickAccent(bitmap: Bitmap, dark: Boolean): Int {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return neutral(dark)
        val bins = FloatArray(12)
        val sumR = FloatArray(12)
        val sumG = FloatArray(12)
        val sumB = FloatArray(12)
        val stepX = max(1, w / 24)
        val stepY = max(1, h / 24)
        val hsv = FloatArray(3)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val px = bitmap.getPixel(x, y)
                val a = Color.alpha(px)
                if (a < 128) {
                    x += stepX
                    continue
                }
                Color.colorToHSV(px, hsv)
                if (hsv[1] > 0.18f && hsv[2] > 0.15f) {
                    val bin = (hsv[0] / 30f).toInt().coerceIn(0, 11)
                    val weight = hsv[1] * hsv[2]
                    bins[bin] += weight
                    sumR[bin] += Color.red(px) * weight
                    sumG[bin] += Color.green(px) * weight
                    sumB[bin] += Color.blue(px) * weight
                }
                x += stepX
            }
            y += stepY
        }
        var best = -1
        var bestWeight = 0f
        for (i in 0 until 12) {
            if (bins[i] > bestWeight) {
                bestWeight = bins[i]
                best = i
            }
        }
        if (best < 0 || bestWeight <= 0f) return neutral(dark)
        val r = (sumR[best] / bestWeight).toInt().coerceIn(0, 255)
        val g = (sumG[best] / bestWeight).toInt().coerceIn(0, 255)
        val b = (sumB[best] / bestWeight).toInt().coerceIn(0, 255)
        Color.colorToHSV(Color.rgb(r, g, b), hsv)
        val s = min(0.82f, max(0.46f, hsv[1] * 1.15f))
        val v = if (dark) 0.94f else 0.74f
        return Color.HSVToColor(floatArrayOf(hsv[0], s, v))
    }

    private fun neutral(dark: Boolean): Int = if (dark) 0xFFBEA6FF.toInt() else 0xFF7C5CCD.toInt()

    private fun blendFromPreset(app: Context, dark: Boolean): Int {
        // If the cover cannot be read, keep the saved accent for this mode.
        val base = DesignStore.get(app, dark)
        return base.accent
    }
}
