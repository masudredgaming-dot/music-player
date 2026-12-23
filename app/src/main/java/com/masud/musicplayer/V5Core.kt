package com.masud.musicplayer

import java.io.File
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure v5.0.0 logic. This file has no Android imports, so every rule here is covered by
 * the JVM tests in jvm-tests/Test50.kt.
 */

/** Single source of truth for the version shown in the User-Agent and the docs. */
object AppVersion {
    const val VERSION_NAME = "5.0.0"
    const val VERSION_CODE = 25
    const val USER_AGENT = "MUSIC-PLAYER-Android/$VERSION_NAME (+https://github.com/masudredgaming-dot/music-player)"
}

/** Plain ARGB helpers (same results as android.graphics.Color maths, testable on a JVM). */
object ArgbMath {
    fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        ((a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or
            (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255))

    fun rgb(r: Int, g: Int, b: Int): Int = argb(255, r, g, b)
    fun alpha(c: Int): Int = (c ushr 24) and 0xFF
    fun red(c: Int): Int = (c shr 16) and 0xFF
    fun green(c: Int): Int = (c shr 8) and 0xFF
    fun blue(c: Int): Int = c and 0xFF

    fun withAlpha(color: Int, fraction: Float): Int {
        val a = (alpha(color) * fraction).roundToInt().coerceIn(0, 255)
        return argb(a, red(color), green(color), blue(color))
    }

    fun lighten(color: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        return rgb(
            (red(color) + (255 - red(color)) * f).roundToInt(),
            (green(color) + (255 - green(color)) * f).roundToInt(),
            (blue(color) + (255 - blue(color)) * f).roundToInt()
        )
    }

    fun blend(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        return argb(
            (alpha(a) + (alpha(b) - alpha(a)) * f).roundToInt(),
            (red(a) + (red(b) - red(a)) * f).roundToInt(),
            (green(a) + (green(b) - green(a)) * f).roundToInt(),
            (blue(a) + (blue(b) - blue(a)) * f).roundToInt()
        )
    }

    fun shiftChannels(color: Int, amount: Int): Int = rgb(
        red(color) + amount, green(color) + amount, blue(color) + amount
    )
}

/** Motion tokens from the v5 brief. Pure numbers so they can be checked on a JVM. */
object MotionSpec {
    const val MICRO_MS = 120L
    const val STANDARD_MS = 220L
    const val LARGE_MS = 380L
    const val MAX_TWEEN_MS = 400L

    class Spring(val stiffness: Float, val damping: Float) {
        /** Critically damped feel at t in 0..1 (normalised time, 0 = start, 1 = settled). */
        fun value(t: Float, seconds: Float = 0.45f, initialVelocity: Float = 0f): Float {
            val x = t.coerceIn(0f, 1f)
            val time = x * seconds
            val omega = sqrt(stiffness.coerceAtLeast(1f))
            val zeta = damping.coerceIn(0.05f, 1f)
            if (zeta >= 0.999f) return 1f - (1f + omega * time) * expNeg(omega * time)
            val wd = omega * sqrt(1f - zeta * zeta)
            val a = 1f
            val b = (zeta * omega * a - initialVelocity) / wd
            return 1f - expNeg(zeta * omega * time) * (a * cos(wd * time) + b * sin(wd * time))
        }

        private fun expNeg(x: Float): Float = kotlin.math.exp(-x.toDouble()).toFloat()

        fun isSettled(): Boolean = abs(value(1f, seconds = 0.9f) - 1f) < 0.01f
    }

    val SNAPPY = Spring(520f, 0.82f)
    val SMOOTH = Spring(300f, 0.9f)
    val GENTLE = Spring(160f, 0.95f)

    /** Cubic bezier easing used for entrances and exits when a spring is not needed. */
    class CubicBezier(
        private val x1: Float, private val y1: Float,
        private val x2: Float, private val y2: Float
    ) {
        fun at(t: Float): Float {
            val x = t.coerceIn(0f, 1f)
            var u = x
            repeat(8) {
                val fx = sample(u, x1, x2) - x
                val dx = dSample(u, x1, x2)
                if (abs(dx) < 1e-5f) return@repeat
                u = (u - fx / dx).coerceIn(0f, 1f)
            }
            return sample(u, y1, y2).coerceIn(0f, 1f)
        }

        private fun sample(u: Float, a: Float, b: Float): Float {
            val v = 1f - u
            return 3f * v * v * u * a + 3f * v * u * u * b + u * u * u
        }

        private fun dSample(u: Float, a: Float, b: Float): Float {
            val v = 1f - u
            return 3f * v * v * a + 6f * v * u * (b - a) + 3f * u * u * (1f - b)
        }
    }

    val EASE_IN = CubicBezier(0.2f, 0.0f, 0.0f, 1.0f)
    val EASE_OUT = CubicBezier(0.4f, 0.0f, 1.0f, 1.0f)

    const val PRESS_SCALE = 0.94f
    const val PARALLAX = 0.30f
    const val OLD_SCREEN_DIM = 0.12f
    const val EDGE_DP = 20f
    const val SWIPE_COMPLETE_FRACTION = 0.40f
    const val SWIPE_COMPLETE_VELOCITY_DP = 800f
    const val RUBBER_BAND = 0.35f
    const val TAB_SCALE_IN = 0.04f
    const val PILL_STRETCH = 0.08f
    const val RESUMED_FADE_MS = 300L
    const val COLOR_FPS = 30
    const val COLOR_FRAME_MS = 1000L / COLOR_FPS
    const val SHADOW_SOFT_DP = 4f
    const val SHADOW_MEDIUM_DP = 10f
    const val SHADOW_DEEP_DP = 18f
    const val MAX_PARTICLES = 24
    const val LOW_POWER_PARTICLES = 8
    const val DISC_REV_PER_SEC = 0.25f
    const val DISC_STOP_MS = 400L
    const val SWEEP_PERIOD_MS = 6000L
}

/** Sheet detent snapping (peek 25%, half 55%, full 92%). Visible fraction of the screen. */
object SheetMath {
    val DETENTS = floatArrayOf(0.25f, 0.55f, 0.92f)
    const val DEFAULT_INDEX = 1
    const val SNAP_VELOCITY_DP = 500f

    /** Smallest and largest visible fraction. */
    val MIN: Float get() = DETENTS.first()
    val MAX: Float get() = DETENTS.last()

    fun heightPx(screenHeight: Int, index: Int): Int =
        (screenHeight * DETENTS[index.coerceIn(0, DETENTS.lastIndex)]).roundToInt()

    /** Fraction of the screen covered when the sheet is dragged to [translationY] px. */
    fun fractionFor(screenHeight: Int, sheetHeight: Int, translationY: Float): Float {
        if (screenHeight <= 0 || sheetHeight <= 0) return 0f
        return ((sheetHeight - translationY) / screenHeight.toFloat()).coerceIn(0f, 1f)
    }

    /** Resistance 0.35 beyond the top and bottom limits. */
    fun rubberBand(fraction: Float): Float = when {
        fraction > MAX -> MAX + (fraction - MAX) * MotionSpec.RUBBER_BAND
        fraction < MIN -> MIN - (MIN - fraction) * MotionSpec.RUBBER_BAND
        else -> fraction
    }

    /** Snaps to the nearest detent, with a velocity bias (dp/s, positive = downward drag). */
    fun snapIndex(fraction: Float, velocityDpPerSec: Float = 0f): Int {
        if (velocityDpPerSec <= -SNAP_VELOCITY_DP) {
            // Fast upward flick: open to the next larger detent.
            for (i in DETENTS.indices) if (DETENTS[i] > fraction + 0.01f) return i
            return DETENTS.lastIndex
        }
        if (velocityDpPerSec >= SNAP_VELOCITY_DP) {
            // Fast downward flick: close to the next smaller detent.
            for (i in DETENTS.indices.reversed()) if (DETENTS[i] < fraction - 0.01f) return i
            return 0
        }
        var best = 0
        var bestDist = Float.MAX_VALUE
        for (i in DETENTS.indices) {
            val d = abs(DETENTS[i] - fraction)
            if (d < bestDist) {
                bestDist = d
                best = i
            }
        }
        return best
    }
}

/** Edge-swipe back rules: start in the left 20 dp, complete past 40% or 800 dp/s. */
object EdgeSwipeMath {
    fun edgePx(density: Float): Float = MotionSpec.EDGE_DP * density

    fun isEdgeStart(xPx: Float, density: Float): Boolean =
        xPx >= 0f && xPx <= edgePx(density)

    fun dragFraction(dxPx: Float, widthPx: Int): Float {
        if (widthPx <= 0) return 0f
        return (dxPx / widthPx.toFloat()).coerceIn(0f, 1f)
    }

    fun shouldComplete(dxFraction: Float, velocityDpPerSec: Float): Boolean =
        dxFraction > MotionSpec.SWIPE_COMPLETE_FRACTION ||
            velocityDpPerSec > MotionSpec.SWIPE_COMPLETE_VELOCITY_DP

    fun oldScreenTranslation(widthPx: Int, dxPx: Float): Float {
        val f = dragFraction(dxPx, widthPx)
        return -widthPx * MotionSpec.PARALLAX * f
    }

    fun oldScreenDim(dxFraction: Float): Float =
        1f - MotionSpec.OLD_SCREEN_DIM * dxFraction.coerceIn(0f, 1f)
}

/**
 * 360 degree colour cycle maths.
 *  - OKLCH to sRGB, chroma kept in the pleasant 0.12 to 0.18 band.
 *  - Lightness is searched so text contrast stays at least 4.5:1 on the worst background
 *    of the current mode (lightest dark surface in Dark mode, pure white in Light mode).
 *  - The 180 step palette (2 degree resolution) is precomputed once.
 */
object OklchMath {
    const val CHROMA_MIN = 0.12f
    const val CHROMA_MAX = 0.18f
    const val CHROMA_MID = 0.15f
    const val MIN_CONTRAST = 4.5f
    const val SEARCH_CONTRAST = 4.8f

    /** Dark mode worst background (the brightest raised card surface). */
    const val DARK_WORST_BG = 0xFF3A2030.toInt()
    /** Light mode worst background (white card top). */
    const val LIGHT_WORST_BG = 0xFFD8C4F8.toInt()

    private fun encode(v: Float): Float {
        val c = v.coerceIn(0f, 1f)
        return if (c <= 0.0031308f) 12.92f * c else 1.055f * c.pow(1f / 2.4f) - 0.055f
    }

    private fun decode(v: Float): Float {
        val c = v.coerceIn(0f, 1f)
        return if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    }

    /** OKLCH to opaque ARGB. Out of gamut values are clamped per channel. */
    fun toArgb(lightness: Float, chroma: Float, hueDeg: Float): Int {
        val rad = Math.toRadians(hueDeg.toDouble())
        val a = chroma * cos(rad).toFloat()
        val b = chroma * sin(rad).toFloat()
        val l_ = lightness + 0.3963377774f * a + 0.2158037573f * b
        val m_ = lightness - 0.1055613458f * a - 0.0638541728f * b
        val s_ = lightness - 0.0894841775f * a - 1.2914855480f * b
        val l = l_ * l_ * l_
        val m = m_ * m_ * m_
        val s = s_ * s_ * s_
        val r = 4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s
        val g = -1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s
        val bl = -0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s
        return ArgbMath.rgb(
            (encode(r) * 255f).roundToInt(),
            (encode(g) * 255f).roundToInt(),
            (encode(bl) * 255f).roundToInt()
        )
    }

    fun channelLuminance(c: Int): Float {
        val r = decode(ArgbMath.red(c) / 255f)
        val g = decode(ArgbMath.green(c) / 255f)
        val b = decode(ArgbMath.blue(c) / 255f)
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    fun relativeLuminance(c: Int): Float = channelLuminance(c)

    /** WCAG contrast ratio between two opaque colours (1.0 to 21.0). */
    fun contrast(a: Int, b: Int): Float {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    /**
     * Picks an accent for [hueDeg] that reads clearly on [dark] mode backgrounds.
     * Dark mode: bright accent, lightness raised until contrast passes.
     * Light mode: deep accent, lightness lowered until contrast passes.
     */
    fun accentForHue(hueDeg: Float, dark: Boolean): Int {
        val hue = ((hueDeg % 360f) + 360f) % 360f
        val chroma = CHROMA_MID.coerceIn(CHROMA_MIN, CHROMA_MAX)
        val bg = if (dark) DARK_WORST_BG else LIGHT_WORST_BG
        return if (dark) {
            var l = 0.80f
            while (l < 0.99f && contrast(toArgb(l, chroma, hue), bg) < SEARCH_CONTRAST) l += 0.01f
            toArgb(l.coerceAtMost(0.99f), chroma, hue)
        } else {
            var l = 0.62f
            while (l > 0.15f && contrast(toArgb(l, chroma, hue), bg) < SEARCH_CONTRAST) l -= 0.01f
            toArgb(l.coerceAtLeast(0.15f), chroma, hue)
        }
    }

    /** Stage background hue is always 120 degrees from the accent. */
    fun stageHue(accentHueDeg: Float): Float = ((accentHueDeg + 120f) % 360f + 360f) % 360f
}

/** Precomputed 180 step (2 degree) cycle palette, plus the shared Choreographer clock rules. */
object CycleMath {
    const val STEPS = 180
    const val STEP_DEG = 2f
    const val PERIOD_DEFAULT_S = 60
    const val STAGE_OFFSET_DEG = 120f
    const val RESUMED_FADE_MS = 300L

    private val darkPalette: IntArray by lazy {
        IntArray(STEPS) { i -> OklchMath.accentForHue(i * STEP_DEG, true) }
    }
    private val lightPalette: IntArray by lazy {
        IntArray(STEPS) { i -> OklchMath.accentForHue(i * STEP_DEG, false) }
    }

    fun palette(dark: Boolean): IntArray = if (dark) darkPalette else lightPalette

    fun stepForHue(hueDeg: Float): Int {
        val h = ((hueDeg % 360f) + 360f) % 360f
        return ((h / STEP_DEG).roundToInt() % STEPS + STEPS) % STEPS
    }

    fun hueForStep(step: Int): Float = (step.coerceIn(0, STEPS - 1)) * STEP_DEG

    fun colorAtStep(step: Int, dark: Boolean): Int = palette(dark)[step.coerceIn(0, STEPS - 1)]

    fun colorAtHue(hueDeg: Float, dark: Boolean): Int = colorAtStep(stepForHue(hueDeg), dark)

    /** Normalised cycle phase 0..1 from elapsed milliseconds and the period in seconds. */
    fun phaseAt(elapsedMs: Long, periodSec: Int): Float {
        val period = periodSec.coerceAtLeast(1).toLong() * 1000L
        val e = ((elapsedMs % period) + period) % period
        return e.toFloat() / period.toFloat()
    }

    fun hueAtElapsed(elapsedMs: Long, periodSec: Int, startHueDeg: Float = 0f): Float =
        ((startHueDeg + phaseAt(elapsedMs, periodSec) * 360f) % 360f + 360f) % 360f

    /** Index of the accent colour in the precomputed palette for an elapsed time. */
    fun stepAtElapsed(elapsedMs: Long, periodSec: Int, startHueDeg: Float = 0f): Int =
        stepForHue(hueAtElapsed(elapsedMs, periodSec, startHueDeg))

    /** 300 ms fade after resume, so the colour never jumps. */
    fun resumeFade(elapsedSinceResumeMs: Long): Float =
        (elapsedSinceResumeMs.coerceAtLeast(0L).toFloat() / RESUMED_FADE_MS.toFloat()).coerceIn(0f, 1f)

    fun resumeAccent(previous: Int, target: Int, elapsedSinceResumeMs: Long): Int =
        ArgbMath.blend(previous, target, resumeFade(elapsedSinceResumeMs))

    fun shouldPause(background: Boolean, screenOn: Boolean, lowPower: Boolean, batterySaver: Boolean): Boolean =
        background || !screenOn || lowPower || batterySaver

    fun isValidPeriod(sec: Int): Boolean = sec == 30 || sec == 60 || sec == 120

    fun normalizePeriod(sec: Int): Int = if (isValidPeriod(sec)) sec else PERIOD_DEFAULT_S

    const val MODE_OFF = "off"
    const val MODE_ALBUM = "album"
    const val MODE_CYCLE = "cycle"

    fun normalizeMode(raw: String?): String = when (raw) {
        MODE_OFF, MODE_ALBUM, MODE_CYCLE -> raw
        else -> MODE_CYCLE
    }

    fun nextMode(current: String): String = when (normalizeMode(current)) {
        MODE_OFF -> MODE_ALBUM
        MODE_ALBUM -> MODE_CYCLE
        else -> MODE_OFF
    }

    fun nextPeriod(current: Int): Int = when (normalizePeriod(current)) {
        30 -> 60
        60 -> 120
        else -> 30
    }
}

/** Layout maths for Now Playing at common phone sizes (dp). */
object LayoutMath {
    data class NowPlaying(
        val widthDp: Float,
        val heightDp: Float,
        val marginDp: Float,
        val artDp: Float,
        val titleDp: Float,
        val controlsDp: Float,
        val artCenterYDp: Float
    ) {
        val fits: Boolean
            get() = artDp >= 88f && artDp <= widthDp - marginDp * 2f &&
                titleDp + controlsDp + artDp + marginDp * 3f <= heightDp
    }

    fun nowPlaying(widthDp: Float, heightDp: Float): NowPlaying {
        val margin = (widthDp * 0.065f).coerceIn(14f, 28f)
        val art = minOf(widthDp - margin * 2f, heightDp * 0.32f).coerceAtLeast(88f)
        val title = 86f
        val controls = 190f
        val top = margin + 44f
        return NowPlaying(
            widthDp = widthDp,
            heightDp = heightDp,
            marginDp = margin,
            artDp = art,
            titleDp = title,
            controlsDp = controls,
            artCenterYDp = top + art / 2f
        )
    }

    /** Height available for a sheet at a detent, capped so the content stays usable. */
    fun sheetHeightDp(screenHeightDp: Float, detentIndex: Int): Float {
        val f = SheetMath.DETENTS[detentIndex.coerceIn(0, SheetMath.DETENTS.lastIndex)]
        return screenHeightDp * f
    }

    /** Number of list rows that fit under a collapsing title without clipping. */
    fun visibleRows(contentHeightDp: Float, rowHeightDp: Float = 68f): Int =
        if (rowHeightDp <= 0f) 0 else (contentHeightDp / rowHeightDp).toInt().coerceAtLeast(0)
}

/** SHA-256 helpers used by the update system. */
object Sha256 {
    private val hex = "0123456789abcdef".toCharArray()

    fun of(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val out = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            out[i * 2] = hex[v ushr 4]
            out[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(out)
    }

    fun ofFile(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        val digest = md.digest()
        val out = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            out[i * 2] = hex[v ushr 4]
            out[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(out)
    }

    fun normalize(s: String?): String =
        (s ?: "").trim().lowercase().removePrefix("sha256:").removePrefix("sha-256:")

    fun matches(expected: String?, actual: String?): Boolean {
        val e = normalize(expected)
        val a = normalize(actual)
        return e.length == 64 && a.length == 64 && constantTimeEquals(e, a)
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }

    /** Reads the first "SHA-256: <64 hex>" line from release notes. */
    fun fromNotes(body: String?): String {
        if (body.isNullOrBlank()) return ""
        val m = Regex("(?i)SHA-?256\\s*[:=]\\s*([0-9a-f]{64})").find(body) ?: return ""
        return m.groupValues[1].lowercase()
    }
}

/** Pure sanitizers used by downloads, folder names and file names. */
object V5Sanitizer {
    private val bad = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    private val spaces = Regex("\\s+")

    fun folderName(raw: String?, fallback: String = "Music+"): String {
        val cleaned = (raw ?: "").trim().replace(bad, "_").replace(spaces, " ")
            .trim('.', ' ')
        val safe = cleaned.take(60).ifBlank { fallback }
        return safe.ifBlank { "Music+" }
    }

    fun fileName(raw: String?, fallback: String = "audio.mp3"): String {
        val base = (raw ?: "").substringAfterLast('/').substringAfterLast('\\')
            .replace(bad, "_").trim('.', ' ')
        val safe = base.take(100).ifBlank { fallback }
        val ext = safe.substringAfterLast('.', "").lowercase()
        val allowed = ext in setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac", "mp4", "m4v", "webm")
        return if (allowed) safe else "$safe.mp3"
    }

    fun rejectScheme(url: String?): Boolean {
        val u = (url ?: "").trim().lowercase()
        return u.startsWith("javascript:") || u.startsWith("file:") || u.startsWith("content:") ||
            u.startsWith("data:")
    }
}

/** Update URL allow-list: only the fixed GitHub release download URL of this repository. */
object UpdateSecurity {
    fun isAllowedDownloadUrl(url: String?, info: UpdateInfo): Boolean {
        val u = url?.trim().orEmpty()
        if (u.isEmpty()) return false
        val canonical = ReleaseParser.apkUrl(info.tag, info.versionName)
        if (u == canonical) return true
        // Allow the asset name with the tag as published (vX.Y.Z) when version has no v.
        val alt = ReleaseParser.apkUrl("v${info.versionName}", info.versionName)
        return u == alt
    }

    fun isDowngrade(candidateVersion: String, installedVersion: String): Boolean =
        ReleaseParser.compareVersions(candidateVersion, installedVersion) < 0
}

/** v5.0.0 What's new card text (11 points, English, no em dash). */
object WhatsNew50 {
    const val VERSION = "5.0.0"
    val points: List<String> = listOf(
        "New Motion Engine: springs on presses, sheets, sliders and page moves (snappy, smooth and gentle). Every animation jumps to its end state when Animations is off, Low power is on or Android has Remove animations on.",
        "iOS feel: push screens slide in with parallax and dim, swipe from the left edge (20 dp) to go back, sheets snap to peek, half and full, and tabs cross-fade with a gliding nav pill.",
        "Shared element morph: tapping the mini player grows the round artwork into the Now Playing disc, and closing it shrinks back. It keeps working when the song changes during the morph.",
        "360 degree Colour cycle: a new setting with Off, Album and Cycle 360 (30, 60 or 120 seconds). Colours move smoothly in OKLCH, text contrast stays at least 4.5:1, and the clock pauses in the background, on Low power and on battery saver.",
        "Living Now Playing: the stage gradient sits 120 degrees from the accent, the disc spins at 0.25 turns per second and eases to a stop, the glass sweep runs every 6 seconds and there are up to 24 particles (8 in Low power).",
        "Collapsing titles on Home: the big title shrinks from 34 sp to 17 sp as the list scrolls. Row swipe actions: swipe a song row left for Play next (blue) and Favorite (pink), with a haptic at the action point.",
        "Safer updates: downloads only from the fixed GitHub release URL, SHA-256 is checked before install, version downgrades are refused, and one version constant drives the User-Agent.",
        "Bug and safety sweep: null checks replace force unwraps, Player queue and order have one owner with immutable snapshots, and background work uses a shared executor that checks if the screen is still alive.",
        "Downloader consent: a one time consent screen explains that you must own the rights to any file you download. No new sites were added.",
        "New 'নতুন (v5.0.0)' group in Settings and the Feature Guide, plus fresh What's new card.",
        "Version 5.0.0 (versionCode 25). All v4.0.0 features still work and every APK is signed with the same fixed debug key."
    )

    fun numberedText(): String = points.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
}
