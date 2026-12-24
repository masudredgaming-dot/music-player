package com.masud.musicplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import java.util.Locale

/**
 * Foreground service (dataSync type) that keeps the download queue alive while the app is in
 * the background and shows real progress in the notification shade.
 */
class DownloadService : Service() {

    companion object {
        const val ACTION_START = "com.masud.musicplayer.downloads.START"
        const val ACTION_CANCEL = "com.masud.musicplayer.downloads.CANCEL"
        const val ACTION_PAUSE = "com.masud.musicplayer.downloads.PAUSE"
        const val EXTRA_ID = "task_id"
        private const val CH_PROGRESS = "downloads_progress"
        private const val CH_DONE = "downloads_done"
        private const val NOTIF_ID = 4101

        @Volatile
        private var instance: DownloadService? = null

        fun kick(context: Context) {
            val ctx = context.applicationContext
            Downloads.init(ctx)
            try {
                val intent = Intent(ctx, DownloadService::class.java).setAction(ACTION_START)
                if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(intent) else ctx.startService(intent)
            } catch (t: Throwable) {
                // A background start can be refused by Android 12+. The in-app queue still
                // runs while the app is visible; report it instead of crashing.
                CrashLog.handled(ctx, t, "download service start")
            }
        }

        fun syncFromManager(context: Context) {
            val svc = instance
            if (svc != null) svc.refresh()
            else if (Downloads.hasActive()) kick(context)
        }

        /** Completion notification with a tap-through to the download screen. */
        fun notifyDone(context: Context, task: DlTask?) {
            if (task == null) return
            try {
                val ctx = context.applicationContext
                val nm = ctx.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= 26) {
                    nm.createNotificationChannel(
                        NotificationChannel(CH_DONE, "Download complete", NotificationManager.IMPORTANCE_DEFAULT)
                    )
                }
                val open = Intent(ctx, DownloadActivity::class.java)
                    .putExtra(DownloadActivity.EXTRA_TASK_ID, task.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val pi = PendingIntent.getActivity(
                    ctx, 7, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, CH_DONE)
                else {
                    @Suppress("DEPRECATION")
                    Notification.Builder(ctx)
                }
                val n = builder
                    .setSmallIcon(R.drawable.ic_download)
                    .setContentTitle("Download complete")
                    .setContentText("${task.title} saved to ${UserData.downloadsFolder(ctx)}")
                    .setContentIntent(pi)
                    .addAction(
                        Notification.Action.Builder(
                            android.graphics.drawable.Icon.createWithResource(ctx, R.drawable.ic_download),
                            Lang.t(ctx, "open"), pi
                        ).build()
                    )
                    .setAutoCancel(true)
                    .setColor(ThemeManager.notificationAccent(ctx))
                    .build()
                nm.notify(4200 + (task.id.hashCode() and 0xFF), n)
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
    }

    private var foreground = false
    private val listener: () -> Unit = { refresh() }

    override fun onCreate() {
        super.onCreate()
        instance = this
        Downloads.init(this)
        createChannels()
        Downloads.addListener(listener)
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CH_PROGRESS, "Downloads", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Progress of music downloads"
                    setShowBadge(false)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_DONE, "Download complete", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForegroundCompat(buildProgress(Downloads.snapshot()))
            if (intent?.action == ACTION_CANCEL) {
                intent.getStringExtra(EXTRA_ID)?.let { Downloads.cancel(this, it) }
            } else if (intent?.action == ACTION_PAUSE) {
                intent.getStringExtra(EXTRA_ID)?.let { Downloads.pause(this, it) }
            }
            refresh()
        } catch (t: Throwable) {
            CrashLog.write(applicationContext, Thread.currentThread(), t, "DOWNLOAD SERVICE")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        foreground = true
    }

    private fun refresh() {
        try {
            val active = Downloads.snapshot().filter { it.isActive }
            if (active.isEmpty()) {
                if (foreground) {
                    if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else {
                        @Suppress("DEPRECATION")
                        stopForeground(true)
                    }
                    foreground = false
                }
                stopSelf()
                return
            }
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, buildProgress(active))
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun buildProgress(active: List<DlTask>): Notification {
        val first = active.firstOrNull()
        val open = PendingIntent.getActivity(
            this, 6,
            Intent(this, DownloadActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CH_PROGRESS)
        else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        builder
            .setSmallIcon(R.drawable.ic_download)
            .setContentIntent(open)
            .setColor(ThemeManager.notificationAccent(this))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
        if (first == null) {
            builder.setContentTitle("Download music").setContentText("Starting...")
            return builder.build()
        }
        val more = if (active.size > 1) "  (+${active.size - 1} more)" else ""
        val title = shorten(first.title, 38)
        when (first.status) {
            DlTask.RESOLVING, DlTask.QUEUED -> {
                val stage = first.stage.ifBlank { if (first.status == DlTask.QUEUED) "Queued" else "Reading the link..." }
                builder.setContentTitle(title + more)
                    .setContentText(stage)
                    .setProgress(0, 0, true)
                if (first.status == DlTask.QUEUED && first.isActive) addCancel(builder, first.id)
                if (first.isActive) addPause(builder, first.id)
            }
            else -> {
                val pct = first.percent
                val line = buildString {
                    append("$pct%")
                    if (first.total > 0) append(" • ${mb(first.bytes)} / ${mb(first.total)} MB")
                    if (first.speedBps > 0) append(" • ${mb(first.speedBps)} MB/s")
                    val eta = etaSeconds(first)
                    if (eta > 0) append(" • ${etaText(eta)} left")
                }
                builder.setContentTitle(title + more)
                    .setContentText(line)
                    .setProgress(100, pct, false)
                addCancel(builder, first.id)
            }
        }
        return builder.build()
    }

    private fun addPause(builder: Notification.Builder, taskId: String) {
        val pause = PendingIntent.getService(
            this, 9,
            Intent(this, DownloadService::class.java).setAction(ACTION_PAUSE).putExtra(EXTRA_ID, taskId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        builder.addAction(
            Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_close),
                Lang.t(this, "pause"), pause
            ).build()
        )
    }

    private fun addCancel(builder: Notification.Builder, taskId: String) {
        val cancel = PendingIntent.getService(
            this, 8,
            Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_ID, taskId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        builder.addAction(
            Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_close),
                Lang.t(this, "cancel"), cancel
            ).build()
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        Downloads.removeListener(listener)
        if (instance === this) instance = null
        foreground = false
        super.onDestroy()
    }

    private fun shorten(s: String, max: Int): String = if (s.length <= max) s else s.take(max - 1).trimEnd() + "…"

    private fun mb(bytes: Long): String = String.format(Locale.US, "%.1f", bytes / 1048576.0)

    private fun etaSeconds(task: DlTask): Int {
        if (task.speedBps <= 0 || task.total <= task.bytes) return 0
        return ((task.total - task.bytes) / task.speedBps).toInt().coerceIn(1, 86_400)
    }

    private fun etaText(sec: Int): String = if (sec >= 60) "${sec / 60}m ${sec % 60}s" else "${sec}s"
}
