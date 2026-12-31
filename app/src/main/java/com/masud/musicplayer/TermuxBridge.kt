package com.masud.musicplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One Termux download job started from the app. Saved so polling resumes after reopen. */
data class TermuxJob(
    val id: String,
    val url: String,
    val kind: String,
    val quality: String,
    val title: String,
    val startedAt: Long,
    val port: Int = TermuxSpec.PORT
)

/**
 * Termux bridge (v7.0.0). Sends a download to the open-source tool through the Termux
 * RUN_COMMAND service, stores job ids in SharedPreferences, polls the localhost progress
 * server off the main thread and keeps the progress notification up to date.
 */
object TermuxBridge {
    private const val PREFS = "termux_jobs_v7"
    private const val KEY_JOBS = "active_jobs"
    private const val KEY_CONNECTED = "connected"
    private const val CH_PROGRESS = "termux_progress"
    const val NOTIF_BASE = 4300
    const val EXTRA_JOB = "termux_job_id"
    const val EXTRA_PORT = "termux_job_port"

    enum class SendResult { SENT, NOT_INSTALLED, DENIED, FAILED }

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isInstalled(ctx: Context): Boolean = try {
        ctx.packageManager.getPackageInfo(TermuxSpec.PACKAGE, 0)
        true
    } catch (_: Throwable) {
        false
    }

    fun isConnected(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_CONNECTED, false)

    fun markConnected(ctx: Context) {
        prefs(ctx).edit().putBoolean(KEY_CONNECTED, true).apply()
    }

    /** Sends one link to Termux. Returns the result and the saved job when it was sent. */
    fun send(ctx: Context, url: String, kind: String, quality: String, title: String): Pair<SendResult, TermuxJob?> {
        val app = ctx.applicationContext
        if (!isInstalled(app)) return SendResult.NOT_INSTALLED to null
        val jobId = JobIds.newId(System.currentTimeMillis(), (System.nanoTime() and 0x3F).toInt())
        if (!JobIds.isValid(jobId)) return SendResult.FAILED to null
        val lang = Lang.code(app)
        // v7.1.0: one free port per active job so a second job reports progress too.
        val port = TermuxPorts.choosePort(activeJobs(app).map { it.port }.toSet())
        val spec = TermuxSpec.downloadIntent(url, kind, quality, jobId, lang, port)
        val result = runIntent(app, spec)
        if (result != SendResult.SENT) return result to null
        val job = TermuxJob(jobId, url, kind, quality, title.ifBlank { url }, System.currentTimeMillis(), port)
        addActive(app, job)
        markConnected(app)
        return SendResult.SENT to job
    }

    /** Starts the Termux RUN_COMMAND service for one prepared intent. */
    fun runIntent(ctx: Context, spec: TermuxSpec.TermuxIntent): SendResult {
        if (!isInstalled(ctx)) return SendResult.NOT_INSTALLED
        return try {
            val appCtx = ctx.applicationContext
            val i = Intent().apply {
                action = spec.action
                component = ComponentName(TermuxSpec.PACKAGE, "com.termux.app.RunCommandService")
                putExtra(TermuxSpec.EXTRA_SERVICE, TermuxSpec.SERVICE_COMPONENT)
                putExtra(TermuxSpec.EXTRA_PATH, spec.extras[TermuxSpec.EXTRA_PATH] as String)
                val args = (spec.extras[TermuxSpec.EXTRA_ARGUMENTS] as List<*>).map { it.toString() }.toTypedArray()
                putExtra(TermuxSpec.EXTRA_ARGUMENTS, args)
                putExtra(TermuxSpec.EXTRA_WORKDIR, spec.extras[TermuxSpec.EXTRA_WORKDIR] as String)
                putExtra(TermuxSpec.EXTRA_BACKGROUND, spec.extras[TermuxSpec.EXTRA_BACKGROUND] as Boolean)
                putExtra(TermuxSpec.EXTRA_SESSION_ACTION, spec.extras[TermuxSpec.EXTRA_SESSION_ACTION] as String)
            }
            appCtx.startService(i)
            SendResult.SENT
        } catch (e: SecurityException) {
            CrashLog.handled(ctx, e, "termux permission")
            SendResult.DENIED
        } catch (e: Throwable) {
            CrashLog.handled(ctx, e, "termux send")
            if (e is IllegalArgumentException) SendResult.FAILED else SendResult.FAILED
        }
    }

    /** Asks the progress server to stop a job. Returns true when the command was sent. */
    fun stop(ctx: Context, jobId: String, port: Int = TermuxSpec.PORT): Boolean {
        if (!JobIds.isValid(jobId)) return false
        return runIntent(ctx, TermuxSpec.stopIntent(jobId, port)) == SendResult.SENT
    }

    /** Blocking status poll. Call from a background thread. Null means polling failed. */
    fun poll(ctx: Context, jobId: String, port: Int = TermuxSpec.PORT): TermuxStatus? {
        if (!JobIds.isValid(jobId)) return null
        var conn: HttpURLConnection? = null
        return try {
            val query = URLEncoder.encode(jobId, "UTF-8")
            val safePort = if (TermuxPorts.isValid(port)) port else TermuxSpec.PORT
            conn = URL(TermuxPorts.statusUrl(safePort, query)).openConnection() as HttpURLConnection
            conn.connectTimeout = 1500
            conn.readTimeout = 1500
            conn.instanceFollowRedirects = false
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            TermuxStatusMath.parse(body)
        } catch (_: Throwable) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Throwable) { }
        }
    }

    // ---------------------------------------------------------------- saved jobs

    private fun encode(j: TermuxJob): JSONObject = JSONObject()
        .put("id", j.id).put("url", j.url).put("kind", j.kind).put("quality", j.quality)
        .put("title", j.title).put("startedAt", j.startedAt).put("port", j.port)

    private fun decode(o: JSONObject?): TermuxJob? {
        if (o == null) return null
        val id = JobIds.clean(o.optString("id")) ?: return null
        return TermuxJob(
            id = id,
            url = o.optString("url"),
            kind = if (o.optString("kind") == "video") "video" else "audio",
            quality = o.optString("quality", "BEST"),
            title = o.optString("title"),
            startedAt = o.optLong("startedAt"),
            port = o.optInt("port", TermuxSpec.PORT).let { if (TermuxPorts.isValid(it)) it else TermuxSpec.PORT }
        )
    }

    fun activeJobs(ctx: Context): List<TermuxJob> {
        val raw = prefs(ctx).getString(KEY_JOBS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<TermuxJob>()
            for (i in 0 until arr.length()) decode(arr.optJSONObject(i))?.let { out.add(it) }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun saveAll(ctx: Context, jobs: List<TermuxJob>) {
        val arr = JSONArray()
        jobs.take(8).forEach { arr.put(encode(it)) }
        prefs(ctx).edit().putString(KEY_JOBS, arr.toString()).apply()
    }

    fun addActive(ctx: Context, job: TermuxJob) {
        val all = activeJobs(ctx).filter { it.id != job.id } + job
        saveAll(ctx, all)
    }

    /** v7: finished job ids are cleaned up so a reopened app never polls an old job. */
    fun removeActive(ctx: Context, jobId: String) {
        saveAll(ctx, activeJobs(ctx).filter { it.id != jobId })
    }

    // ---------------------------------------------------------------- notifications

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CH_PROGRESS) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CH_PROGRESS, "Termux downloads", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Live progress of downloads running in Termux"
                        setShowBadge(false)
                    }
                )
            }
        }
    }

    private fun builder(ctx: Context, channel: String): Notification.Builder =
        if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, channel)
        else {
            @Suppress("DEPRECATION")
            Notification.Builder(ctx)
        }

    private fun notifId(jobId: String): Int = NOTIF_BASE + (jobId.hashCode() and 0x7F)

    private fun cancelPending(ctx: Context, jobId: String, port: Int): PendingIntent {
        val i = Intent(ctx, TermuxStopReceiver::class.java).putExtra(EXTRA_JOB, jobId).putExtra(EXTRA_PORT, port)
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= 23) flags = flags or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(ctx, 40 + (jobId.hashCode() and 0x3F), i, flags)
    }

    private fun openPending(ctx: Context, jobId: String): PendingIntent {
        val i = Intent(ctx, DownloadActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_JOB, jobId)
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= 23) flags = flags or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(ctx, 60 + (jobId.hashCode() and 0x3F), i, flags)
    }

    /** Live progress notification for one Termux job. Null status means polling failed. */
    fun notifyProgress(ctx: Context, job: TermuxJob, status: TermuxStatus?) {
        try {
            ensureChannel(ctx)
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val running = Lang.t(ctx, "termux_running")
            val title = status?.title?.ifBlank { job.title }?.ifBlank { running } ?: job.title.ifBlank { running }
            val text = when {
                status == null -> running
                status.isDone -> Lang.t(ctx, "termux_done") + " • " + (status.filename.ifBlank { status.title })
                status.isError -> status.error.ifBlank { Lang.t(ctx, "termux_failed") }
                status.isPaused -> Lang.t(ctx, "termux_paused")
                else -> TermuxStatusMath.progressText(status, "left")
            }
            val b = builder(ctx, CH_PROGRESS)
                .setSmallIcon(R.drawable.ic_download)
                .setContentIntent(openPending(ctx, job.id))
                .setColor(ThemeManager.notificationAccent(ctx))
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(status == null || status.isActive)
                .setContentTitle(title)
                .setContentText(text)
            if (status == null || status.isActive) {
                if (status == null) b.setProgress(0, 0, true) else b.setProgress(100, status.percent, false)
                b.addAction(
                    Notification.Action.Builder(
                        android.graphics.drawable.Icon.createWithResource(ctx, R.drawable.ic_close),
                        Lang.t(ctx, "cancel"), cancelPending(ctx, job.id, job.port)
                    ).build()
                )
            }
            nm.notify(notifId(job.id), b.build())
        } catch (_: Throwable) {
            // notification permission can be off; the screen card still shows progress
        }
    }

    fun cancelNotification(ctx: Context, jobId: String) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(notifId(jobId))
        } catch (_: Throwable) {
        }
    }

    fun fallbackMessageKey(result: SendResult): String = when (result) {
        SendResult.NOT_INSTALLED -> "termux_not_installed"
        SendResult.DENIED -> "termux_permission_denied"
        else -> "termux_send_failed"
    }
}

/** Cancel action from the Termux progress notification: sends a stop command to Termux. */
class TermuxStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val jobId = intent.getStringExtra(TermuxBridge.EXTRA_JOB) ?: return
        val port = intent.getIntExtra(TermuxBridge.EXTRA_PORT, TermuxSpec.PORT)
        val sent = TermuxBridge.stop(context, jobId, port)
        try {
            android.widget.Toast.makeText(
                context,
                Lang.t(context, if (sent) "termux_stop_sent" else "termux_send_failed"),
                android.widget.Toast.LENGTH_SHORT
            ).show()
        } catch (_: Throwable) {
        }
    }
}
