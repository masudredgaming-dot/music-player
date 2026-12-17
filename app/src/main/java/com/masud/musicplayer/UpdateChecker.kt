package com.masud.musicplayer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** One newer GitHub release with an APK asset. */
data class UpdateInfo(
    val versionName: String,
    val tag: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val notes: String
) {
    fun sizeText(): String {
        if (sizeBytes <= 0L) return ""
        val mb = sizeBytes / 1048576.0
        return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb)
        else String.format(java.util.Locale.US, "%.0f KB", sizeBytes / 1024.0)
    }
}

/**
 * In-app update check against the public GitHub Releases API (pure Kotlin, org.json).
 * It never throws: offline or rate-limited means "no answer" and the UI stays quiet.
 */
object UpdateChecker {
    private const val API = "https://api.github.com/repos/masudredgaming-dot/music-player/releases/latest"
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var checking = false

    fun installedVersion(context: Context): String = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.versionName ?: "0"
    } catch (_: Throwable) {
        "0"
    }

    /** Turns a GitHub release body (markdown headings, bullets, numbered lines) into clean
     *  numbered points: "1. ...\n2. ...\n3. ...". */
    fun numberedNotes(body: String): List<String> {
        val out = ArrayList<String>()
        var inCode = false
        for (raw in body.replace("\r\n", "\n").lines()) {
            val line = raw.trim()
            if (line.startsWith("```")) {
                inCode = !inCode
                continue
            }
            if (inCode || line.isEmpty()) continue
            if (line.startsWith("<!--")) continue
            // Drop pure separators, markdown tables and asset/file-only lines.
            if (line.matches(Regex("^[-_*]{3,}$"))) continue
            if (line.startsWith("|")) continue
            val isHeading = line.startsWith("#")
            val isBullet = Regex("^[-*+]\\s+").containsMatchIn(line)
            val isNumber = Regex("^\\d+[.)]\\s+").containsMatchIn(line)
            if (!isHeading && !isBullet && !isNumber && !line.startsWith(">")) continue
            var text = line
                .replace(Regex("^#{1,6}\\s*"), "")
                .replace(Regex("^[-*+>]\\s+"), "")
                .replace(Regex("^\\d+[.)]\\s+"), "")
            text = cleanInline(text)
            if (text.length < 2) continue
            val lower = text.lowercase()
            if (lower == "assets" || lower == "downloads" || lower == "what's new" || lower == "whats new") continue
            if (Regex("^[A-Za-z0-9._-]+\\.(apk|zip|txt|md)\\b").containsMatchIn(text)) continue
            if (text.length > 170) text = text.take(167).trimEnd() + "…"
            if (out.none { it.equals(text, true) }) out.add(text)
            if (out.size >= 12) break
        }
        return out
    }

    /** Release body as one numbered text block, ready for a TextView or dialog. */
    fun numberedNotesText(body: String): String {
        val points = numberedNotes(body)
        if (points.isEmpty()) return "Bug fixes and improvements."
        return points.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
    }

    private fun cleanInline(s: String): String {
        var t = s
        t = Regex("!?\\[([^\\]]*)\\]\\([^)]*\\)").replace(t) { it.groupValues[1] }
        t = t.replace(Regex("\\*\\*([^*]+)\\*\\*")) { it.groupValues[1] }
        t = t.replace(Regex("__([^_]+)__")) { it.groupValues[1] }
        t = t.replace(Regex("`([^`]*)`")) { it.groupValues[1] }
        t = t.replace(Regex("(?<!\\w)[*_]([^*_]+)[*_](?!\\w)")) { it.groupValues[1] }
        t = t.replace(Regex("\\s+"), " ").trim()
        return FormatPicker.sanitizeText(t)
    }

    /** A finished, version-matching update APK already in the cache, or null. */
    fun cachedApk(context: Context, info: UpdateInfo?): File? {
        if (info == null) return null
        val dir = File(context.applicationContext.cacheDir, "updates")
        val apk = File(dir, "update.apk")
        val ver = File(dir, "update.version")
        if (!apk.exists() || apk.length() <= 0L) return null
        val saved = try { ver.readText().trim() } catch (_: Throwable) { "" }
        if (saved != info.versionName) return null
        if (info.sizeBytes > 0L && apk.length() != info.sizeBytes) return null
        return apk
    }

    /** Numeric compare: "2.1.0" is newer than "2.0.0". */
    fun isNewer(latest: String, current: String): Boolean {
        val a = Regex("\\d+").findAll(latest).map { it.value.toIntOrNull() ?: 0 }.toList()
        val b = Regex("\\d+").findAll(current).map { it.value.toIntOrNull() ?: 0 }.toList()
        if (a.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /**
     * Checks GitHub for the latest release. Calls [onResult] on the main thread.
     * [UpdateInfo] is non-null only when a newer APK exists. [reachable] is false when the
     * check could not reach GitHub (offline, no permission, rate limit).
     */
    fun check(context: Context, onResult: (UpdateInfo?, Boolean) -> Unit) {
        val app = context.applicationContext
        if (checking) {
            main.post { onResult(null, false) }
            return
        }
        checking = true
        worker.execute {
            var found: UpdateInfo? = null
            var ok = false
            try {
                val conn = URL(API).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.useCaches = false
                conn.setRequestProperty("User-Agent", "MusicPlayer-Android")
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                val code = conn.responseCode
                if (code in 200..299) {
                    val text = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                    conn.disconnect()
                    val o = JSONObject(text)
                    val tag = o.optString("tag_name").trim()
                    val name = o.optString("name").trim()
                    val version = tag.removePrefix("v").ifBlank { name.removePrefix("v") }.trim()
                    var url = ""
                    var size = 0L
                    val assets = o.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val a = assets.optJSONObject(i) ?: continue
                            val n = a.optString("name")
                            if (n.endsWith(".apk", true)) {
                                url = a.optString("browser_download_url")
                                size = a.optLong("size", 0L)
                                break
                            }
                        }
                    }
                    ok = true
                    if (url.isNotBlank() && version.isNotBlank() && isNewer(version, installedVersion(app))) {
                        found = UpdateInfo(version, tag, url, size, o.optString("body"))
                    }
                } else {
                    conn.disconnect()
                }
            } catch (_: Throwable) {
                found = null
                ok = false
            }
            checking = false
            main.post { onResult(found, ok) }
        }
    }

    interface DownloadCallback {
        fun onProgress(percent: Int, done: Long, total: Long)
        fun onDone(file: File)
        fun onError(message: String)
    }

    /** Downloads the release APK into the app cache with progress (main-thread callbacks). */
    fun download(context: Context, info: UpdateInfo, cb: DownloadCallback) {
        val app = context.applicationContext
        worker.execute {
            val dir = File(app.cacheDir, "updates")
            try {
                if (!dir.exists()) dir.mkdirs()
                val tmp = File(dir, "update.apk.part")
                val out = File(dir, "update.apk")
                if (tmp.exists()) tmp.delete()
                val conn = URL(info.apkUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                conn.instanceFollowRedirects = true
                conn.useCaches = false
                conn.setRequestProperty("User-Agent", "MusicPlayer-Android")
                conn.setRequestProperty("Accept", "application/octet-stream")
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    main.post { cb.onError("The server returned HTTP $code") }
                    return@execute
                }
                val total = conn.contentLengthLong.takeIf { it > 0L } ?: info.sizeBytes
                conn.inputStream.use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buf = ByteArray(32 * 1024)
                        var done = 0L
                        var last = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            val now = System.currentTimeMillis()
                            if (now - last >= 200L) {
                                last = now
                                val pct = if (total > 0L) ((done * 100L) / total).toInt().coerceIn(0, 100) else -1
                                main.post { cb.onProgress(pct, done, total) }
                            }
                        }
                        output.flush()
                    }
                }
                conn.disconnect()
                if (tmp.length() <= 0L) {
                    main.post { cb.onError("The downloaded file is empty") }
                    return@execute
                }
                if (out.exists()) out.delete()
                if (!tmp.renameTo(out)) {
                    tmp.copyTo(out, true)
                    tmp.delete()
                }
                try {
                    File(dir, "update.version").writeText(info.versionName)
                } catch (_: Throwable) {
                }
                main.post {
                    cb.onProgress(100, out.length(), out.length())
                    cb.onDone(out)
                }
            } catch (t: Throwable) {
                try { File(dir, "update.apk.part").delete() } catch (_: Throwable) {}
                main.post { cb.onError(t.message ?: "No connection") }
            }
        }
    }

    /**
     * Opens the Android installer for the downloaded APK. When the phone has not allowed
     * installs from this app yet, it opens that settings page and returns false.
     */
    fun install(activity: Activity, apk: File): Boolean {
        val ctx = activity.applicationContext
        return try {
            if (!apk.exists() || apk.length() <= 0L) return false
            if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                try {
                    activity.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    )
                } catch (_: Throwable) {
                }
                return false
            }
            val uri = Uri.parse("content://${ctx.packageName}.updates/update.apk")
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(intent)
            true
        } catch (t: Throwable) {
            CrashLog.handled(ctx, t, "update install")
            false
        }
    }
}
