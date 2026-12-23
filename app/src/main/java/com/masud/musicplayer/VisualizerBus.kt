package com.masud.musicplayer

import android.content.Context
import android.media.audiofx.Visualizer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Real audio visualizer data (v2.4). Uses the framework Visualizer API on our own
 * MediaPlayer audio session, so it needs no extra permission. Every call is guarded:
 * when the device or ROM refuses the Visualizer, [available] stays false and the
 * reactive views hide quietly.
 *
 * The capture listener runs on a binder thread and only writes volatile floats;
 * views poll [spectrum] at a capped frame rate, so CPU use stays low.
 */
object VisualizerBus {

    @Volatile var available: Boolean = false
        private set
    @Volatile var level: Float = 0f
        private set
    @Volatile var bass: Float = 0f
        private set
    @Volatile var mid: Float = 0f
        private set
    @Volatile var high: Float = 0f
        private set

    private val spectrumLock = Any()
    private var spectrum = FloatArray(24)
    private var visualizer: Visualizer? = null
    private var app: Context? = null

    /** Copies the latest spectrum (0..1 per bar) into [out]; returns the number of bars. */
    fun readSpectrum(out: FloatArray): Int {
        synchronized(spectrumLock) {
            val n = min(out.size, spectrum.size)
            System.arraycopy(spectrum, 0, out, 0, n)
            return n
        }
    }

    @Synchronized
    fun attach(context: Context, session: Int) {
        app = context.applicationContext
        releaseInternal()
        if (session <= 0) {
            clear()
            return
        }
        if (UserData.lowPower(context)) {
            clear()
            return
        }
        try {
            // The one-argument constructor is deprecated but present on every API 24+ device.
            @Suppress("DEPRECATION")
            val v = Visualizer(session)
            val range = Visualizer.getCaptureSizeRange()
            var size = 512
            if (range != null && range.size >= 2) {
                size = size.coerceIn(range[0], range[1])
            }
            // Capture size must be a power of two.
            var pow = 1
            while (pow * 2 <= size) pow *= 2
            v.captureSize = pow
            val maxRate = try { Visualizer.getMaxCaptureRate() } catch (_: Throwable) { 20000 }
            val rate = minOf(maxRate, 20000)
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                    // FFT data is enough; keep this empty.
                }

                override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft == null) return
                    try {
                        processFft(fft)
                    } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                }
            }, rate, false, true)
            visualizer = v
            v.enabled = true
            available = true
        } catch (_: Throwable) {
            releaseInternal()
            clear()
        }
    }

    @Synchronized
    fun detach() {
        releaseInternal()
        clear()
    }

    /** Re-attaches with the current session, for example after Low power mode changes. */
    fun refresh(context: Context) {
        try {
            attach(context, Player.audioSessionId)
        } catch (_: Throwable) {
            detach()
        }
    }

    private fun releaseInternal() {
        val v = visualizer
        visualizer = null
        if (v != null) {
            try { v.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            try { v.setDataCaptureListener(null, 0, false, false) } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            try { v.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
    }

    private fun clear() {
        available = false
        level = 0f
        bass = 0f
        mid = 0f
        high = 0f
        synchronized(spectrumLock) {
            for (i in spectrum.indices) spectrum[i] = 0f
        }
    }

    private fun processFft(fft: ByteArray) {
        val pairs = fft.size / 2
        if (pairs < 4) return
        val bins = 24
        val raw = FloatArray(bins)
        // fft[2*i] = real, fft[2*i+1] = imaginary.
        for (i in 0 until pairs) {
            val re = fft[i * 2].toInt()
            val im = fft[i * 2 + 1].toInt()
            val mag = sqrt((re * re + im * im).toFloat()) / 128f
            if (mag > 0f) {
                // Spread low frequencies across more bars (log-like mapping).
                val t = i.toFloat() / pairs.toFloat()
                val idx = (sqrt(t) * (bins - 1)).toInt().coerceIn(0, bins - 1)
                raw[idx] = max(raw[idx], mag)
            }
        }
        // Smooth with the previous frame so bars move like liquid, not like noise.
        val old = synchronized(spectrumLock) { spectrum.copyOf() }
        val out = FloatArray(bins)
        for (i in 0 until bins) {
            val target = raw[i].coerceIn(0f, 1f)
            val prev = old.getOrElse(i) { 0f }
            val attack = if (target > prev) 0.62f else 0.20f
            out[i] = prev + (target - prev) * attack
        }
        synchronized(spectrumLock) {
            spectrum = out
        }
        // Three bands for rings and equalizer bars.
        var b = 0f; var m = 0f; var h = 0f
        for (i in 0 until bins) {
            when {
                i < 7 -> b = max(b, out[i])
                i < 15 -> m = max(m, out[i])
                else -> h = max(h, out[i])
            }
        }
        bass = b
        mid = m
        high = h
        level = max(b, max(m, h))
    }
}
