package com.masud.musicplayer

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * In-app update chain (v2.6, rebuilt):
 *
 *  - GitHub API first with retry, then the public Atom feed as fallback, so a rate limit
 *    (HTTP 403/429) or a blocked API never hides a new release;
 *  - the "checking" flag always clears: every path finishes, a slow worker times out after
 *    25 seconds and a newer check wins over an older one;
 *  - the download is verified (size, zip header, package name, version, signing
 *    certificate) and downloaded again once when it is bad;
 *  - the installer Intent carries ClipData + FLAG_GRANT_READ_URI_PERMISSION;
 *  - "Install unknown apps" opens the system page, remembers the APK, and continues the
 *    install automatically when the user comes back;
 *  - every release can also be opened in the system browser as a fallback;
 *  - all progress and error text is clear Bengali.
 */
object UpdateChecker {
    private const val CHECK_TIMEOUT_MS = 25_000L
    private const val PREFS = "updates_prefs"
    private const val KEY_PENDING_APK = "pending_apk"
    private const val KEY_PENDING_AT = "pending_at"
    private const val CACHE_FILE = "releases_cache.json"
    private const val APK_MIME = "application/vnd.android.package-archive"

    private val worker = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()

    @Volatile
    private var checking = false
    private var checkStartedAt = 0L
    private var checkToken = 0
    private var releasesToken = 0

    data class CheckResult(
        val info: UpdateInfo?,
        val ok: Boolean,
        val fallback: Boolean,
        val errorBn: String?,
        val busy: Boolean = false
    )

    data class ReleasesResult(
        val releases: List<UpdateInfo>,
        val ok: Boolean,
        val fromCache: Boolean,
        val fallback: Boolean,
        val errorBn: String?
    )

    enum class InstallOutcome { OPENED, NEED_PERMISSION, BAD_APK, FAILED }

    interface InstallListener {
        fun onStage(text: String) {}
        fun onProgress(percent: Int) {}
        fun onFinished(outcome: InstallOutcome, messageBn: String)
    }

    private data class HttpResult(val code: Int, val text: String, val error: String?)

    fun installedVersion(context: Context): String = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.versionName ?: "0"
    } catch (_: Throwable) {
        "0"
    }

    fun installedVersionCode(context: Context): Long = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode
        else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    } catch (_: Throwable) {
        0L
    }

    fun numberedNotes(body: String): List<String> = ReleaseParser.numberedNotes(body)

    fun numberedNotesText(body: String): String = ReleaseParser.numberedNotesText(body)

    fun isNewer(latest: String, current: String): Boolean = ReleaseParser.isNewer(latest, current)

    // ---------------------------------------------------------------- latest release check

    /**
     * Checks GitHub for the latest release. [onResult] runs on the main thread.
     * [CheckResult.info] is non-null only when a newer APK exists. [CheckResult.ok] is false
     * when neither the API nor the Atom feed could be read.
     */
    fun check(context: Context, onResult: (CheckResult) -> Unit) {
        val app = context.applicationContext
        val token: Int
        synchronized(lock) {
            val now = SystemClock.elapsedRealtime()
            if (checking && now - checkStartedAt < CHECK_TIMEOUT_MS) {
                main.post {
                    onResult(CheckResult(null, false, false, "চেক চলছে… একটু পরে আবার চেষ্টা করো।", true))
                }
                return
            }
            // A stuck older call never blocks new checks.
            checking = true
            checkStartedAt = now
            token = ++checkToken
        }
        val timeout = Runnable {
            val fire: Boolean
            synchronized(lock) {
                if (checkToken == token && checking) {
                    checking = false
                    checkStartedAt = 0L
                    checkToken++
                    fire = true
                } else {
                    fire = false
                }
            }
            if (fire) {
                onResult(CheckResult(null, false, false, "চেক করতে অনেক দেরি হচ্ছে। ইন্টারনেট চেক করে আবার চেষ্টা করো।"))
            }
        }
        main.postDelayed(timeout, CHECK_TIMEOUT_MS + 500L)
        worker.execute {
            var info: UpdateInfo? = null
            var ok = false
            var fallback = false
            var error: String? = null
            try {
                val current = installedVersion(app)
                var lastCode = -1
                var lastReason = ""
                // 1) GitHub REST API, two tries.
                for (attempt in 1..2) {
                    val r = httpGet(ReleaseParser.API_LATEST, "application/vnd.github+json", 8000, 8000)
                    if (r.code in 200..299) {
                        val rel = ReleaseParser.parseLatest(r.text)
                        if (rel != null) {
                            ok = true
                            if (ReleaseParser.isNewer(rel.versionName, current)) info = rel
                            break
                        }
                        lastReason = "উত্তর বোঝা যাচ্ছে না"
                    } else {
                        lastCode = r.code
                        lastReason = r.error ?: "HTTP ${r.code}"
                    }
                    if (attempt == 1) sleepQuietly(500L)
                }
                // 2) Public Atom feed fallback (works when the API is rate limited or blocked).
                if (!ok) {
                    for (attempt in 1..2) {
                        val r = httpGet(ReleaseParser.ATOM, "application/atom+xml, application/xml, text/xml", 10_000, 10_000)
                        if (r.code in 200..299) {
                            val rel = ReleaseParser.parseAtom(r.text).firstOrNull()
                            if (rel != null) {
                                ok = true
                                fallback = true
                                if (ReleaseParser.isNewer(rel.versionName, current)) info = rel
                                break
                            }
                            lastReason = "ফিডে কোনো রিলিজ নেই"
                        } else {
                            lastCode = r.code
                            lastReason = r.error ?: "HTTP ${r.code}"
                        }
                        if (attempt == 1) sleepQuietly(500L)
                    }
                }
                if (!ok) {
                    val reason = when {
                        lastCode == 403 || lastCode == 429 -> "GitHub API সীমা (rate limit) শেষ"
                        lastCode < 0 -> "ইন্টারনেট নেই বা GitHub-এ পৌঁছানো যাচ্ছে না"
                        lastCode > 0 -> "GitHub উত্তর দিচ্ছে না (HTTP $lastCode)"
                        else -> lastReason.ifBlank { "ইন্টারনেট সমস্যা" }
                    }
                    error = "আপডেট চেক করা যায়নি: $reason। ইন্টারনেট চেক করে আবার চেষ্টা করো।"
                }
            } catch (t: Throwable) {
                error = "আপডেট চেক করা যায়নি: ${t.message ?: "ইন্টারনেট সমস্যা"}। আবার চেষ্টা করো।"
                ok = false
            }
            val finalInfo = info
            val finalOk = ok
            val finalFallback = fallback
            val finalError = error
            main.post {
                main.removeCallbacks(timeout)
                val deliver: Boolean
                synchronized(lock) {
                    if (checkToken == token && checking) {
                        checking = false
                        checkStartedAt = 0L
                        deliver = true
                    } else {
                        deliver = false
                    }
                }
                if (deliver) onResult(CheckResult(finalInfo, finalOk, finalFallback, finalError))
            }
        }
    }

    // ---------------------------------------------------------------- all releases list

    fun cacheFile(context: Context): File =
        File(File(context.applicationContext.cacheDir, "updates"), CACHE_FILE)

    /** Last fetched release list; parse errors give an empty list, never a crash. */
    fun cachedReleases(context: Context): List<UpdateInfo> = try {
        val f = cacheFile(context)
        if (f.exists() && f.length() > 0L) ReleaseParser.parseReleases(f.readText()) else emptyList()
    } catch (_: Throwable) {
        emptyList()
    }

    private fun saveCache(context: Context, list: List<UpdateInfo>) {
        try {
            val f = cacheFile(context)
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, "$CACHE_FILE.tmp")
            tmp.writeText(ReleaseParser.toCacheJson(list))
            if (f.exists()) f.delete()
            if (!tmp.renameTo(f)) {
                tmp.copyTo(f, true)
                tmp.delete()
            }
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    /**
     * Fetches every release, newest first. API first, then Atom feed merged with the cached
     * older releases. When both fail, returns the cached list and a clear Bengali error.
     */
    fun fetchReleases(context: Context, onResult: (ReleasesResult) -> Unit) {
        val app = context.applicationContext
        val token: Int
        synchronized(lock) { token = ++releasesToken }
        worker.execute {
            val cached = cachedReleases(app)
            var list: List<UpdateInfo> = emptyList()
            var ok = false
            var fallback = false
            var error: String? = null
            var lastCode = -1
            var lastReason = ""
            try {
                for (attempt in 1..2) {
                    val r = httpGet(ReleaseParser.API_RELEASES, "application/vnd.github+json", 10_000, 10_000)
                    if (r.code in 200..299) {
                        val parsed = ReleaseParser.parseReleases(r.text)
                        if (parsed.isNotEmpty()) {
                            list = parsed
                            ok = true
                            saveCache(app, list)
                            break
                        }
                        lastReason = "রিলিজ তালিকা খালি"
                    } else {
                        lastCode = r.code
                        lastReason = r.error ?: "HTTP ${r.code}"
                    }
                    if (attempt == 1) sleepQuietly(500L)
                }
                if (!ok) {
                    for (attempt in 1..2) {
                        val r = httpGet(ReleaseParser.ATOM, "application/atom+xml, application/xml, text/xml", 10_000, 10_000)
                        if (r.code in 200..299) {
                            val feed = ReleaseParser.parseAtom(r.text)
                            if (feed.isNotEmpty()) {
                                val known = feed.map { it.versionName }.toSet()
                                list = ReleaseParser.sortReleases(
                                    feed + cached.filter { it.versionName !in known }
                                )
                                ok = true
                                fallback = true
                                saveCache(app, list)
                                break
                            }
                            lastReason = "ফিডে কোনো রিলিজ নেই"
                        } else {
                            lastCode = r.code
                            lastReason = r.error ?: "HTTP ${r.code}"
                        }
                        if (attempt == 1) sleepQuietly(500L)
                    }
                }
                if (!ok) {
                    val reason = when {
                        lastCode == 403 || lastCode == 429 -> "GitHub API সীমা (rate limit) শেষ"
                        lastCode < 0 -> "ইন্টারনেট নেই বা GitHub-এ পৌঁছানো যাচ্ছে না"
                        lastCode > 0 -> "GitHub উত্তর দিচ্ছে না (HTTP $lastCode)"
                        else -> lastReason.ifBlank { "ইন্টারনেট সমস্যা" }
                    }
                    error = "আপডেটের তালিকা আনা যায়নি: $reason।"
                }
            } catch (t: Throwable) {
                ok = false
                error = "আপডেটের তালিকা আনা যায়নি: ${t.message ?: "ইন্টারনেট সমস্যা"}।"
            }
            val finalList = if (ok) list else cached
            val finalOk = ok
            val finalFallback = fallback
            val finalError = error
            main.post {
                val current: Boolean
                synchronized(lock) { current = releasesToken == token }
                if (current) onResult(ReleasesResult(finalList, finalOk, !finalOk && finalList.isNotEmpty(), finalFallback, finalError))
            }
        }
    }

    // ---------------------------------------------------------------- download + verify + install

    private fun updateDir(context: Context): File = File(context.applicationContext.cacheDir, "updates")

    /** A finished, version-matching update APK already in the cache, or null. */
    fun cachedApk(context: Context, info: UpdateInfo?): File? {
        if (info == null) return null
        val dir = updateDir(context)
        val apk = File(dir, "update.apk")
        val ver = File(dir, "update.version")
        if (!apk.exists() || apk.length() <= 0L) return null
        val saved = try { ver.readText().trim() } catch (_: Throwable) { "" }
        if (saved != info.versionName) return null
        if (info.sizeBytes > 0L && apk.length() != info.sizeBytes) return null
        return apk
    }

    private fun clearCached(context: Context) {
        try { File(updateDir(context), "update.apk").delete() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try { File(updateDir(context), "update.version").delete() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    interface DownloadCallback {
        fun onProgress(percent: Int, done: Long, total: Long)
        fun onStage(text: String) {}
        fun onDone(file: File)
        fun onError(message: String)
    }

    /** Downloads and verifies the release APK with up to two attempts (main-thread callbacks). */
    fun download(context: Context, info: UpdateInfo, cb: DownloadCallback) {
        val app = context.applicationContext
        // v5.0.0 safety: fixed GitHub release URL only and never a version downgrade.
        if (!UpdateSecurity.isAllowedDownloadUrl(info.apkUrl, info)) {
            main.post { cb.onError("আপডেটের লিংক অনুমোদিত নয়। শুধু এই অ্যাপের GitHub release লিংক থেকে আপডেট নামে।") }
            return
        }
        val installed = installedVersion(app)
        if (UpdateSecurity.isDowngrade(info.versionName, installed)) {
            main.post { cb.onError("এই আপডেট পুরোনো সংস্করণ (${info.versionName}), তাই নামানো হবে না।") }
            return
        }
        worker.execute {
            var lastError = "ইন্টারনেট সমস্যা"
            for (attempt in 1..2) {
                if (attempt == 2) {
                    main.post { cb.onStage("ফাইল ঠিক নেই। আবার ডাউনলোড হচ্ছে…") }
                    sleepQuietly(500L)
                }
                val result = downloadOnce(app, info, cb)
                if (result == null) {
                    // Valid APK ready at cacheDir/updates/update.apk.
                    val out = File(updateDir(app), "update.apk")
                    main.post {
                        cb.onProgress(100, out.length(), out.length())
                        cb.onDone(out)
                    }
                    return@execute
                }
                lastError = result
            }
            main.post { cb.onError(lastError) }
        }
    }

    /** Returns null when the APK is downloaded and verified, otherwise the Bengali error. */
    private fun downloadOnce(app: Context, info: UpdateInfo, cb: DownloadCallback): String? {
        val dir = updateDir(app)
        try {
            if (!dir.exists()) dir.mkdirs()
            val tmp = File(dir, "update.apk.part")
            val out = File(dir, "update.apk")
            if (tmp.exists()) tmp.delete()
            main.post { cb.onStage("সংযোগ করা হচ্ছে…") }
            val conn = URL(info.apkUrl).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", AppVersion10.USER_AGENT)
            conn.setRequestProperty("Accept", "application/octet-stream")
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return "সার্ভার HTTP $code দিয়েছে"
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
                tmp.delete()
                return "ডাউনলোড করা ফাইল খালি"
            }
            main.post { cb.onStage("যাচাই করা হচ্ছে…") }
            // v5.0.0: verify the published SHA-256 before the file is accepted.
            val sha = Sha256.ofFile(tmp)
            if (info.apkSha256.isBlank()) {
                tmp.delete()
                return "রিলিজে SHA-256 দেওয়া নেই, তাই ফাইল যাচাই করা যায়নি।"
            }
            if (!Sha256.matches(info.apkSha256, sha)) {
                tmp.delete()
                return "ফাইলের SHA-256 মিলছে না, তাই আপডেট বাতিল হয়েছে।"
            }
            if (out.exists()) out.delete()
            if (!tmp.renameTo(out)) {
                tmp.copyTo(out, true)
                tmp.delete()
            }
            val bad = validateApk(app, out, info)
            if (bad != null) {
                out.delete()
                return bad
            }
            try { File(dir, "update.version").writeText(info.versionName) } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            return null
        } catch (t: Throwable) {
            try { File(dir, "update.apk.part").delete() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            try { File(dir, "update.apk").delete() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            return t.message?.takeIf { it.isNotBlank() } ?: "ইন্টারনেট সমস্যা"
        }
    }

    /**
     * Full check of a downloaded APK before it goes to the installer.
     * Returns null when good, otherwise a clear Bengali reason.
     */
    fun validateApk(context: Context, file: File, info: UpdateInfo?): String? {
        val pm = context.packageManager
        if (!file.exists() || file.length() <= 0L) return "ডাউনলোড করা APK পাওয়া যায়নি"
        if (info != null && info.sizeBytes > 0L && file.length() != info.sizeBytes) {
            return "ডাউনলোড অসম্পূর্ণ: সাইজ মিলছে না (${file.length()} / ${info.sizeBytes})"
        }
        try {
            file.inputStream().use { input ->
                val a = input.read()
                val b = input.read()
                if (a != 'P'.code || b != 'K'.code) return "ফাইলটি ঠিক APK নয়"
            }
        } catch (_: Throwable) {
            return "ফাইলটি পড়া যায়নি"
        }
        val archive: PackageInfo? = try {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(file.absolutePath, 0)
        } catch (_: Throwable) {
            null
        }
        if (archive == null) return "APK-টি পড়া যায়নি, ফাইলটি ঠিক নেই"
        if (archive.packageName != context.packageName) {
            return "এই APK অন্য অ্যাপের (${archive.packageName}), তাই ইনস্টল হবে না"
        }
        val installedCode = installedVersionCode(context)
        val archiveCode = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else {
            @Suppress("DEPRECATION")
            archive.versionCode.toLong()
        }
        if (archiveCode > 0L && installedCode > 0L && archiveCode < installedCode) {
            return "এই APK পুরোনো সংস্করণ, তাই ইনস্টল হবে না"
        }
        val archiveVer = archive.versionName ?: ""
        val installedVer = installedVersion(context)
        if (archiveCode <= 0L && archiveVer.isNotBlank() && ReleaseParser.compareVersions(archiveVer, installedVer) < 0) {
            return "এই APK পুরোনো সংস্করণ ($archiveVer), তাই ইনস্টল হবে না"
        }
        if (archiveVer.isBlank() || archiveCode <= 0L) {
            return "APK-এর সংস্করণ পড়া যায়নি"
        }
        if (info != null && info.versionName.isNotBlank() &&
            ReleaseParser.compareVersions(archiveVer, info.versionName) != 0
        ) {
            return "APK-এর ভার্সন মিলছে না ($archiveVer, দরকার ${info.versionName})"
        }
        // Same signing certificate as the installed app is required, or Android says
        // "App not installed". Check it early and explain it clearly. API 28+ uses the
        // modern signing info; the old signatures field is the fallback.
        val installedSigs = installedCertificates(context)
        val archiveSigs = archiveCertificates(context, file)
        if (installedSigs.isNotEmpty() && archiveSigs.isNotEmpty()) {
            val same = archiveSigs.any { a -> installedSigs.any { i -> i.contentEquals(a) } }
            if (!same) {
                return "এই APK অন্য চাবিতে সই করা, তাই পুরোনো অ্যাপের উপর ইনস্টল হবে না"
            }
        }
        return null
    }

    private fun installedCertificates(context: Context): List<ByteArray> {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val si = info.signingInfo
                val arr = si?.apkContentsSigners ?: si?.signingCertificateHistory
                if (arr != null && arr.isNotEmpty()) return arr.map { it.toByteArray() }
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
        return try {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures?.map { it.toByteArray() } ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun archiveCertificates(context: Context, file: File): List<ByteArray> {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                val info = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
                val si = info?.signingInfo
                val arr = si?.apkContentsSigners ?: si?.signingCertificateHistory
                if (arr != null && arr.isNotEmpty()) return arr.map { it.toByteArray() }
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
        return try {
            @Suppress("DEPRECATION")
            val info = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info?.signatures?.map { it.toByteArray() } ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Opens the Android installer. When installs from this app are not allowed, opens that
     * settings page, remembers the APK and continues automatically on return.
     */
    fun install(activity: Activity, apk: File, info: UpdateInfo? = null): InstallOutcome {
        val ctx = activity.applicationContext
        return try {
            val bad = validateApk(ctx, apk, info)
            if (bad != null) {
                if (apk.exists()) apk.delete()
                clearCached(ctx)
                return InstallOutcome.BAD_APK
            }
            if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                rememberPending(ctx, apk)
                try {
                    activity.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    )
                } catch (_: Throwable) {
                    openInBrowser(activity, ReleaseParser.RELEASES_PAGE)
                }
                return InstallOutcome.NEED_PERMISSION
            }
            clearPending(ctx)
            return launchInstaller(activity, ctx, apk)
        } catch (t: Throwable) {
            CrashLog.handled(ctx, t, "update install")
            InstallOutcome.FAILED
        }
    }

    private fun launchInstaller(activity: Activity, ctx: Context, apk: File): InstallOutcome {
        return try {
            val uri = Uri.parse("content://${ctx.packageName}.updates/update.apk")
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            // Android 11+ package installer often reads the grant from ClipData only.
            intent.clipData = ClipData.newRawUri("update.apk", uri)
            activity.startActivity(intent)
            InstallOutcome.OPENED
        } catch (t: Throwable) {
            CrashLog.handled(ctx, t, "update install launch")
            InstallOutcome.FAILED
        }
    }

    private fun rememberPending(context: Context, apk: File) {
        try {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_PENDING_APK, apk.absolutePath)
                .putLong(KEY_PENDING_AT, System.currentTimeMillis())
                .apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    fun pendingApk(context: Context): File? {
        val path = try {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_PENDING_APK, null)
        } catch (_: Throwable) {
            null
        } ?: return null
        val f = File(path)
        return if (f.exists() && f.length() > 0L) f else null
    }

    fun clearPending(context: Context) {
        try {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_PENDING_APK).remove(KEY_PENDING_AT).apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    /**
     * Called from onResume. If an install waited for the "Install unknown apps" setting and
     * the permission is now granted, opens the installer right away. Never loops back to
     * settings when the permission is still off.
     */
    fun resumePendingInstall(activity: Activity): InstallOutcome? {
        val ctx = activity.applicationContext
        val apk = pendingApk(ctx) ?: return null
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) return null
        val bad = validateApk(ctx, apk, null)
        if (bad != null) {
            clearPending(ctx)
            if (apk.exists()) apk.delete()
            clearCached(ctx)
            return InstallOutcome.BAD_APK
        }
        clearPending(ctx)
        return launchInstaller(activity, ctx, apk)
    }

    fun outcomeMessage(outcome: InstallOutcome): String = when (outcome) {
        InstallOutcome.OPENED -> "ইনস্টলার খোলা হয়েছে। Install ট্যাপ করো।"
        InstallOutcome.NEED_PERMISSION -> "উপরের সেটিংসে অনুমতি দাও, ফিরে এলে ইনস্টল নিজেই চলবে।"
        InstallOutcome.BAD_APK -> "ডাউনলোড করা APK যাচাইয়ে পাশ করেনি। আবার চেষ্টা করো বা ব্রাউজারে ডাউনলোড করো।"
        InstallOutcome.FAILED -> "ইনস্টলার খোলা যায়নি। ব্রাউজারে ডাউনলোড করে ইনস্টল করো।"
    }

    /** Opens any URL (APK, ZIP or release page) in the phone's system browser. */
    fun openInBrowser(activity: Activity, url: String): Boolean {
        if (url.isBlank()) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(intent)
            true
        } catch (t: Throwable) {
            CrashLog.handled(activity, t, "update browser")
            false
        }
    }

    /**
     * One call for the whole "download + verify + install" flow. Uses a valid cached APK
     * at once, otherwise downloads with verification and retry. All callbacks run on the
     * main thread.
     */
    fun downloadAndInstall(activity: Activity, info: UpdateInfo, listener: InstallListener) {
        val app = activity.applicationContext
        val cached = cachedApk(app, info)
        if (cached != null) {
            val bad = validateApk(app, cached, info)
            if (bad == null) {
                listener.onStage("যাচাই সম্পন্ন। ইনস্টলার খোলা হচ্ছে…")
                finishInstall(activity, cached, info, listener)
                return
            }
            clearCached(app)
        }
        listener.onStage("সংযোগ করা হচ্ছে…")
        download(app, info, object : DownloadCallback {
            override fun onProgress(percent: Int, done: Long, total: Long) {
                listener.onProgress(percent)
            }

            override fun onStage(text: String) {
                listener.onStage(text)
            }

            override fun onDone(file: File) {
                if (activity.isFinishing) {
                    listener.onFinished(InstallOutcome.FAILED, "স্ক্রিন বন্ধ ছিল, তাই ইনস্টল হয়নি। আবার চেষ্টা করো।")
                    return
                }
                listener.onStage("যাচাই সম্পন্ন। ইনস্টলার খোলা হচ্ছে…")
                finishInstall(activity, file, info, listener)
            }

            override fun onError(message: String) {
                clearCached(app)
                listener.onFinished(InstallOutcome.FAILED, "আপডেট ডাউনলোড হয়নি: $message। ইন্টারনেট চেক করে আবার চেষ্টা করো।")
            }
        })
    }

    private fun finishInstall(activity: Activity, apk: File, info: UpdateInfo, listener: InstallListener) {
        val outcome = install(activity, apk, info)
        listener.onFinished(outcome, outcomeMessage(outcome))
    }

    // ---------------------------------------------------------------- network helper

    private fun httpGet(url: String, accept: String, connectMs: Int, readMs: Int): HttpResult {
        return try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = connectMs
            conn.readTimeout = readMs
            conn.instanceFollowRedirects = true
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", AppVersion6.USER_AGENT)
            conn.setRequestProperty("Accept", accept)
            conn.setRequestProperty("Cache-Control", "no-cache")
            if (url.contains("api.github.com")) conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = try {
                stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            } catch (_: Throwable) {
                ""
            }
            conn.disconnect()
            val err = when {
                code in 200..299 -> null
                code == 403 || code == 429 -> "GitHub API সীমা (rate limit) শেষ"
                code == 404 -> "রিলিজ পাওয়া যায়নি (HTTP 404)"
                else -> "HTTP $code"
            }
            HttpResult(code, text, err)
        } catch (t: Throwable) {
            HttpResult(-1, "", t.message ?: "নেটওয়ার্ক সমস্যা")
        }
    }

    private fun sleepQuietly(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }
}
