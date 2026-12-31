package com.masud.musicplayer

import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

/**
 * v7.0.0 pure logic: no Android imports, so every rule here is JVM-tested by Test70.
 * Covers the Termux bridge (intent extras, command escaping, job ids), the status JSON
 * written by downloader/download.py, percent/speed/ETA text, the shared sites.json copy,
 * the Aurora Glass design tokens, playlist collage picking, lyric timing and listening streak.
 */

object AppVersion7 {
    const val VERSION_NAME = "7.0.0"
    const val VERSION_CODE = 27
    const val USER_AGENT = "MusicPlayer/$VERSION_NAME (Android; com.masud.musicplayer)"
    const val TOOL_URL = AppVersion6.TOOL_URL
    const val DOWNLOADER_VERSION = "7.0.0"
}

/** Aurora Glass: the v7 design tokens (spacing, type scale, radii, glass alpha, accent stops). */
object AuroraGlass {
    const val NAME = "Aurora Glass"
    const val VERSION = "7.0.0"
    val spacing = listOf(4, 8, 12, 16, 20, 24, 32)
    val typeScale = listOf(11, 12, 13, 15, 18, 22, 28)
    val radii = listOf(12, 16, 20, 28, 36)
    const val GLASS_ALPHA_DARK = 0.62f
    const val GLASS_ALPHA_LIGHT = 0.74f
    /** Default theme keeps the neon-pink and black glass identity: pink to violet to cyan. */
    val accentStops = intArrayOf(0xFFFF5FB8.toInt(), 0xFF9B7BFF.toInt(), 0xFF4FD8FF.toInt())
    val cardElevationDp = listOf(0, 2, 6)
    fun spacingStep(index: Int): Int = spacing[index.coerceIn(0, spacing.size - 1)]
    fun radiusStep(index: Int): Int = radii[index.coerceIn(0, radii.size - 1)]
    fun typeStep(index: Int): Float = typeScale[index.coerceIn(0, typeScale.size - 1)].toFloat()
    fun isOrdered(): Boolean =
        spacing.zipWithNext().all { it.first < it.second } &&
            typeScale.zipWithNext().all { it.first < it.second } &&
            radii.zipWithNext().all { it.first < it.second }
}

/** Termux RUN_COMMAND contract and shared tool paths. Mirrors sites.json "termux". */
object TermuxSpec {
    const val PACKAGE = "com.termux"
    const val SERVICE_COMPONENT = "com.termux/.app.RunCommandService"
    const val ACTION_RUN_SERVICE = "com.termux.RUN_COMMAND"
    const val PERMISSION = "com.termux.permission.RUN_COMMAND"
    const val EXTRA_SERVICE = "com.termux.RUN_COMMAND_SERVICE"
    const val EXTRA_PATH = "com.termux.RUN_COMMAND_PATH"
    const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
    const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
    const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
    const val EXTRA_SESSION_ACTION = "com.termux.RUN_COMMAND_SESSION_ACTION"
    /** 1 = start a new session and keep it running (do not kill other jobs). */
    const val SESSION_KEEP_RUNNING = "1"
    const val SHELL = "/data/data/com.termux/files/usr/bin/bash"
    const val HOME = "/data/data/com.termux/files/home"
    const val WORKDIR = HOME
    const val PORT = 8765
    const val INSTALL_DIR = "$HOME/music-player-downloader"
    const val SCRIPT = "$INSTALL_DIR/downloader/download.py"
    const val STATUS_DIR = "$HOME/.music-player-status"
    const val OUT_DIR = "$HOME/storage/shared/Music/Music+"
    const val APP_OUT_DIR = "$HOME/storage/shared/Android/data/com.masud.musicplayer/files/Music/Music+"
    const val JOB_PATTERN = "^[A-Za-z0-9_-]{4,40}$"
    const val SETUP_COMMAND =
        "pkg install -y python git && termux-setup-storage && " +
            "git clone --depth 1 https://github.com/masudredgaming-dot/music-player \$HOME/music-player-downloader && " +
            "bash \$HOME/music-player-downloader/downloader/install.sh && " +
            "grep -q 'allow-external-apps' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps = true' >> ~/.termux/termux.properties && " +
            "termux-reload-settings"
    const val TERMUX_GITHUB = "https://github.com/termux/termux-app/releases"

    /** Quotes one shell word for bash. Safe tokens stay bare, everything else gets single quotes. */
    fun shellQuote(value: String): String {
        if (value.isEmpty()) return "''"
        if (Regex("^[A-Za-z0-9_./:@%+=,-]+$").matches(value)) return value
        return "'" + value.replace("'", "'\\''") + "'"
    }

    fun shellJoin(args: List<String>): String = args.joinToString(" ") { shellQuote(it) }

    /** Arguments passed to download.py for one Termux job. Pure, easy to test. */
    fun downloadArgs(url: String, kind: String, quality: String, jobId: String, lang: String, port: Int = PORT): List<String> {
        val k = if (kind == "video") "video" else "audio"
        val q = if (k == "video") {
            if (V6Spec.videoQualities.contains(quality)) quality else V6Spec.videoQualities.last()
        } else {
            if (V6Spec.audioQualities.contains(quality.uppercase(Locale.US))) quality.uppercase(Locale.US) else "BEST"
        }
        return listOf(
            SCRIPT, "--job", jobId, "--serve-port", port.toString(), "--status-dir", STATUS_DIR,
            "--lang", if (lang == LangStrings.BN) LangStrings.BN else LangStrings.EN,
            if (k == "video") "--video" else "--audio", q, "--out", OUT_DIR, url
        )
    }

    /** Full bash command line run in Termux for one download job. */
    fun downloadCommand(url: String, kind: String, quality: String, jobId: String, lang: String, port: Int = PORT): String {
        val args = downloadArgs(url, kind, quality, jobId, lang, port)
        return "python3 " + shellJoin(args)
    }

    /** Command line that asks the local progress server to stop a job. */
    fun stopCommand(jobId: String, port: Int = PORT): String {
        val code = "import urllib.request;print(urllib.request.urlopen('http://127.0.0.1:$port/stop?job=$jobId',timeout=5).read().decode())"
        return "python3 -c " + shellQuote(code)
    }

    /** Extras for the RUN_COMMAND intent. Strings, string array, booleans as text for tests. */
    data class TermuxIntent(
        val action: String,
        val component: String,
        val extras: Map<String, Any>
    )

    fun intentFor(command: String, background: Boolean = true): TermuxIntent {
        val extras = LinkedHashMap<String, Any>()
        extras[EXTRA_SERVICE] = SERVICE_COMPONENT
        extras[EXTRA_PATH] = SHELL
        extras[EXTRA_ARGUMENTS] = listOf("-lc", command)
        extras[EXTRA_WORKDIR] = WORKDIR
        extras[EXTRA_BACKGROUND] = background
        extras[EXTRA_SESSION_ACTION] = SESSION_KEEP_RUNNING
        return TermuxIntent(ACTION_RUN_SERVICE, SERVICE_COMPONENT, extras)
    }

    fun downloadIntent(url: String, kind: String, quality: String, jobId: String, lang: String, port: Int = PORT): TermuxIntent =
        intentFor(downloadCommand(url, kind, quality, jobId, lang, port), true)

    fun stopIntent(jobId: String, port: Int = PORT): TermuxIntent =
        intentFor(stopCommand(jobId, port), true)
}

/** Job ids shared with the local progress server. Same pattern as sites.json "termux.jobPattern". */
object JobIds {
    private val RE = Regex(TermuxSpec.JOB_PATTERN)

    fun isValid(id: String?): Boolean = id != null && RE.matches(id)

    fun newId(nowMs: Long = System.currentTimeMillis(), suffix: Int = 0): String {
        val base = "job-" + java.lang.Long.toString(nowMs, 36).lowercase(Locale.US)
        val tail = suffix.toString(36)
        return (base + "-" + tail).take(40)
    }

    fun clean(raw: String?): String? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return null
        if (isValid(s)) return s
        val cleaned = s.replace(Regex("[^A-Za-z0-9_-]"), "").take(40)
        return if (isValid(cleaned)) cleaned else null
    }
}

/** One status record from the Termux progress server (status JSON file). */
data class TermuxStatus(
    val job: String,
    val state: String,
    val percent: Int,
    val speedBps: Double,
    val etaSec: Int,
    val title: String,
    val filename: String,
    val filepath: String,
    val error: String
) {
    val isActive: Boolean get() = state == TermuxStatusMath.DOWNLOADING || state == TermuxStatusMath.STARTING
    val isDone: Boolean get() = state == TermuxStatusMath.DONE
    val isError: Boolean get() = state == TermuxStatusMath.ERROR
    val isPaused: Boolean get() = state == TermuxStatusMath.PAUSED
    val isFinished: Boolean get() = isDone || isError || isPaused
}

object TermuxStatusMath {
    const val DOWNLOADING = "downloading"
    const val STARTING = "starting"
    const val DONE = "done"
    const val ERROR = "error"
    const val PAUSED = "paused"
    const val UNKNOWN = "unknown"

    private fun str(o: JSONObject, key: String): String {
        if (!o.has(key) || o.isNull(key)) return ""
        val v = o.opt(key)
        return if (v == null || v == JSONObject.NULL) "" else v.toString().trim()
    }

    private fun num(o: JSONObject, key: String): Double {
        if (!o.has(key) || o.isNull(key)) return 0.0
        val d = o.optDouble(key, 0.0)
        if (!d.isNaN() && !d.isInfinite()) return d
        return str(o, key).toDoubleOrNull() ?: 0.0
    }

    /** Parses the status JSON body. Returns null for empty or non-JSON bodies. */
    fun parse(body: String?): TermuxStatus? {
        if (body.isNullOrBlank()) return null
        return try {
            val o = JSONObject(body)
            val state = str(o, "state").lowercase(Locale.US)
            if (state.isEmpty()) return null
            TermuxStatus(
                job = str(o, "job"),
                state = state,
                percent = num(o, "percent").coerceIn(0.0, 100.0).roundToInt(),
                speedBps = num(o, "speed").coerceAtLeast(0.0),
                etaSec = num(o, "eta").coerceAtLeast(0.0).toInt().coerceIn(0, 86_400),
                title = str(o, "title"),
                filename = str(o, "filename"),
                filepath = str(o, "filepath"),
                error = str(o, "error")
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun formatPercent(percent: Int): String = "${percent.coerceIn(0, 100)}%"

    fun formatSpeed(bps: Double): String {
        if (bps <= 0.0) return ""
        return if (bps >= 1048576.0) String.format(Locale.US, "%.1f MB/s", bps / 1048576.0)
        else if (bps >= 1024.0) String.format(Locale.US, "%.0f KB/s", bps / 1024.0)
        else String.format(Locale.US, "%.0f B/s", bps)
    }

    fun formatEta(sec: Int): String {
        if (sec <= 0) return ""
        if (sec >= 3600) return String.format(Locale.US, "%dh %02dm", sec / 3600, (sec % 3600) / 60)
        if (sec >= 60) return String.format(Locale.US, "%dm %02ds", sec / 60, sec % 60)
        return "${sec}s"
    }

    /** One meta line such as "45% • 1.2 MB/s • 1m 05s left". Empty parts are skipped. */
    fun progressText(status: TermuxStatus, leftLabel: String = "left"): String {
        val parts = ArrayList<String>()
        parts.add(formatPercent(status.percent))
        formatSpeed(status.speedBps).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        formatEta(status.etaSec).takeIf { it.isNotEmpty() }?.let { parts.add(if (leftLabel.isBlank()) it else "$it $leftLabel") }
        return parts.joinToString(" • ")
    }

    fun isJobId(id: String?): Boolean = JobIds.isValid(id)
}

/** v7.0.0 language keys (English and Bangla). LangStrings.keys = v6 keys + these keys. */
object V7Extra {
    val keys: Map<String, Pair<String, String>> = mapOf(
        "new_v7" to ("New in v7.0.0" to "নতুন (v7.0.0)"),
        "termux_title" to ("Termux download (background)" to "টার্মাক্স ডাউনলোড (ব্যাকগ্রাউন্ড)"),
        "termux_sub" to (
            "Send the link to the open-source tool in Termux. It keeps running when you close the app and shows live progress here." to
                "লিংকটি Termux-এর ওপেন সোর্স টুলে পাঠান। অ্যাপ বন্ধ করলেও ডাউনলোড চলবে আর লাইভ প্রগ্রেস এখানে দেখাবে।"
            ),
        "termux_mode" to ("Use Termux mode" to "Termux মোড ব্যবহার করুন"),
        "termux_mode_on" to ("Termux mode is ON. Tap Download to send." to "Termux মোড চালু। পাঠাতে ডাউনলোড ট্যাপ করুন।"),
        "termux_status_installed" to ("Termux: installed" to "Termux: ইনস্টল আছে"),
        "termux_status_missing" to ("Termux: not installed" to "Termux: ইনস্টল নেই"),
        "termux_status_connected" to ("Connection: allowed" to "সংযোগ: অনুমোদিত"),
        "termux_status_not_connected" to ("Connection: not allowed yet" to "সংযোগ: এখনো অনুমোদিত নয়"),
        "termux_connect" to ("Connect and setup" to "কানেক্ট ও সেটআপ"),
        "termux_setup_title" to ("One-time Termux setup" to "একবারের Termux সেটআপ"),
        "termux_setup_steps" to (
            "1. Open Termux from the button below.\n2. Paste the setup commands and press Enter.\n3. Allow storage when Termux asks.\n4. Come back here and tap Connect again.\n\nIf a command asks for external apps, add this line to ~/.termux/termux.properties:\nallow-external-apps = true\nthen run: termux-reload-settings" to
                "১. নিচের বাটন থেকে Termux খুলুন।\n২. সেটআপ কমান্ড পেস্ট করে Enter চাপুন।\n৩. Termux স্টোরেজের অনুমতি চাইলে দিন।\n৪. এখানে ফিরে আবার কানেক্ট ট্যাপ করুন।\n\nবাইরের অ্যাপের অনুমতি চাইলে ~/.termux/termux.properties ফাইলে এই লাইন যোগ করুন:\nallow-external-apps = true\nতারপর চালান: termux-reload-settings"
            ),
        "termux_copy_setup" to ("Copy setup commands" to "সেটআপ কমান্ড কপি করুন"),
        "termux_setup_copied" to ("Setup commands copied. Paste them in Termux." to "সেটআপ কমান্ড কপি হয়েছে। Termux-এ পেস্ট করুন।"),
        "termux_open_termux" to ("Open Termux" to "Termux খুলুন"),
        "termux_get_termux" to ("Get Termux" to "Termux আনুন"),
        "termux_sent" to ("Sent to Termux. Live progress shows here." to "Termux-এ পাঠানো হয়েছে। লাইভ প্রগ্রেস এখানে দেখাবে।"),
        "termux_quick_send" to ("Send to Termux" to "টার্মাকে পাঠান"),
        "termux_video_note" to (
            "Termux mode: audio M4A and video MP4 from 144p to 1440p through the tool." to
                "Termux মোড: টুল দিয়ে অডিও M4A আর ভিডিও MP4, ১৪৪p থেকে ১৪৪০p পর্যন্ত।"
            ),
        "termux_setup_note" to (
            "One-time setup: install the tool in Termux, allow external apps, then reload Termux settings." to
                "একবারের সেটআপ: Termux-এ টুলটি ইনস্টল করুন, বাইরের অ্যাপের অনুমতি দিন, তারপর Termux সেটিংস রিলোড করুন।"
            ),
        "termux_use_in_app" to ("Use in-app download" to "অ্যাপে ডাউনলোড করুন"),
        "termux_running" to ("Running in Termux" to "টার্মাক্সে চলছে"),
        "termux_done" to ("Downloaded in Termux" to "টার্মাক্সে ডাউনলোড হয়েছে"),
        "termux_failed" to ("Termux download failed" to "টার্মাক্স ডাউনলোড ব্যর্থ"),
        "termux_paused" to ("Paused in Termux" to "টার্মাক্সে থেমে আছে"),
        "termux_stop_sent" to ("Stop sent to Termux" to "টার্মাকে স্টপ পাঠানো হয়েছে"),
        "termux_job" to ("Termux job" to "Termux জব"),
        "termux_live" to ("TERMUX DOWNLOAD" to "TERMUX ডাউনলোড"),
        "termux_no_job" to ("No Termux job is running." to "কোনো Termux জব চলছে না।"),
        "scan_library" to ("Scanning the library..." to "লাইব্রেরি স্ক্যান হচ্ছে..."),
        "karaoke" to ("Karaoke highlight" to "কারাওকে হাইলাইট"),
        "streak" to ("Listening streak" to "শোনার স্ট্রিক"),
        "streak_days" to ("days" to "দিন"),
        "streak_best" to ("Best" to "সেরা"),
        "collage_covers" to ("Smart playlist covers" to "স্মার্ট প্লেলিস্ট কভার"),
        "folder_browse" to ("Folder browse" to "ফোল্ডার ব্রাউজ"),
        "new_look" to ("Aurora Glass look" to "Aurora Glass লুক"),
        "termux_not_installed" to (
            "Termux is not installed. Install Termux from F-Droid or GitHub, then try again. You can still use the in-app downloader." to
                "Termux ইনস্টল নেই। F-Droid বা GitHub থেকে Termux ইনস্টল করে আবার চেষ্টা করুন। চাইলে অ্যাপের নিজের ডাউনলোডারও ব্যবহার করতে পারেন।"
            ),
        "termux_permission_denied" to (
            "Termux refused the command. Open Termux, allow external apps (allow-external-apps = true in ~/.termux/termux.properties), run termux-reload-settings, then try again." to
                "Termux কমান্ডটি নেয়নি। Termux খুলে বাইরের অ্যাপের অনুমতি দিন (~/.termux/termux.properties-এ allow-external-apps = true), তারপর termux-reload-settings চালিয়ে আবার চেষ্টা করুন।"
            ),
        "termux_send_failed" to (
            "Could not send the download to Termux. Run the one-time setup, then try again. You can also use the in-app download." to
                "ডাউনলোডটি Termux-এ পাঠানো যায়নি। একবারের সেটআপ চালিয়ে আবার চেষ্টা করুন। অ্যাপের নিজের ডাউনলোডও ব্যবহার করতে পারেন।"
            )
    )
}

/** Shared Termux and v7 messages. The same keys and texts live in sites.json "termux.messages". */
object V7Spec {
    const val PORT = TermuxSpec.PORT
    const val JOB_PATTERN = TermuxSpec.JOB_PATTERN
    const val SETUP_COMMAND = TermuxSpec.SETUP_COMMAND
    val messageKeys: List<String> = listOf(
        "termux_not_installed", "termux_permission_denied", "termux_send_failed",
        "termux_running", "termux_done", "termux_failed", "termux_paused",
        "termux_stop_sent", "termux_sent", "termux_setup_note"
    )
    val messages: Map<String, Pair<String, String>> = messageKeys.associateWith { key ->
        V7Extra.keys.getValue(key)
    }
}

/** Smart 4-tile playlist cover picking (pure, cached by key in the UI). */
object CollageMath {
    const val TILES = 4
    fun pick(ids: List<Long>, max: Int = TILES): List<Long> =
        ids.filter { it != 0L }.distinct().take(max.coerceIn(1, TILES))
    fun cacheKey(ids: List<Long>): String = pick(ids).joinToString("-").ifEmpty { "none" }
    fun hasCollage(ids: List<Long>): Boolean = pick(ids).size >= 2
}

/** Karaoke lyric highlight: current line index and fill fraction of that line. */
object KaraokeMath {
    const val DEFAULT_LINE_MS = 4000L

    fun activeIndex(lines: List<LyricLine>, posMs: Long): Int {
        if (lines.isEmpty() || lines.none { it.timeMs >= 0 }) return -1
        var idx = -1
        for (i in lines.indices) {
            val t = lines[i].timeMs
            if (t < 0) continue
            if (t <= posMs) idx = i else break
        }
        return idx
    }

    fun lineDuration(lines: List<LyricLine>, idx: Int): Long {
        if (idx < 0 || idx >= lines.size) return 0L
        val start = lines[idx].timeMs
        val end = if (idx + 1 < lines.size && lines[idx + 1].timeMs > start) lines[idx + 1].timeMs else start + DEFAULT_LINE_MS
        return end - start
    }

    fun highlightFraction(lines: List<LyricLine>, idx: Int, posMs: Long): Float {
        if (idx < 0 || idx >= lines.size) return 0f
        val start = lines[idx].timeMs
        val dur = lineDuration(lines, idx)
        if (dur <= 0L) return 0f
        return ((posMs - start).toFloat() / dur).coerceIn(0f, 1f)
    }
}

/** Listening streak in epoch days (pure). */
object StreakMath {
    fun current(activeDays: Set<Long>, today: Long): Int {
        var day = today
        if (!activeDays.contains(day)) {
            if (!activeDays.contains(today - 1)) return 0
            day = today - 1
        }
        var count = 0
        while (activeDays.contains(day)) {
            count++
            day--
        }
        return count
    }

    fun best(activeDays: Set<Long>): Int {
        var best = 0
        var run = 0
        var prev: Long? = null
        for (d in activeDays.sorted()) {
            run = if (prev != null && d == prev + 1) run + 1 else 1
            if (run > best) best = run
            prev = d
        }
        return best
    }
}

/** v7.0.0 What's new card text (English, 12 points, no em dash). */
object WhatsNew70 {
    const val VERSION = "7.0.0"
    val points: List<String> = listOf(
        "Termux background download: a new card in Download music connects to Termux and sends the link, type and quality to the open-source tool. The download keeps running in Termux after you leave the app.",
        "Live progress: the app polls the local progress server on 127.0.0.1 once a second and shows real percent, speed, ETA and title in the progress card and in the notification, with a Cancel action.",
        "Video in Termux mode: MP4 video from 144p to 1440p is offered in Termux mode through yt-dlp. The in-app grid keeps its real audio formats.",
        "Termux setup helper: one copy button gives the exact setup commands, including the allow-external-apps note, and the card shows if Termux is installed and connected.",
        "Resume after reopen: the app saves the active job id and continues polling when you open Download music again. Finished job ids are cleaned up.",
        "Downloader tool 7.0.0: download.py gains a job id, a status JSON file per job and a localhost progress server on port 8765. It saves to Music/Music+ on shared storage or falls back to the app folder.",
        "Aurora Glass design system: new spacing, type scale, corner radii, glass card alpha and accent gradient stops that follow the album colour cycle. The default theme keeps the neon-pink and black glass look.",
        "Karaoke lyric highlight: synced lyrics show the current line with a live fill that follows playback time.",
        "Listening streak: stats count your current and best daily streak.",
        "Smart playlist collage: playlist covers pick up to four distinct song tiles and cache the result.",
        "New messages in English and বাংলা for every Termux state: not installed, permission refused, running, paused, done and failed. sites.json is shared byte for byte with the Python tool.",
        "Version 7.0.0 (versionCode 27). All earlier features stay, the APK uses the same fixed debug key, and Test70 adds 100 checks for the Termux bridge, status JSON, formatting, tokens, collage, lyrics and streak."
    )

    fun numberedText(): String = points.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
}
