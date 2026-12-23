package com.masud.musicplayer

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes crash reports and handled runtime errors to Download/appcrash.txt.
 * Every report keeps the 80-line stack cap so the file cannot grow without limit.
 */
object CrashLog {

    private const val MAX_TRACE_LINES = 80

    @Synchronized
    fun write(context: Context, thread: Thread, error: Throwable, label: String = "CRASH") {
        val app = context.applicationContext
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
        val report = buildString {
            appendLine("============================================================")
            appendLine("MUSIC PLAYER $label REPORT")
            appendLine("Time: $timestamp")
            appendLine("App: ${app.packageName}")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Thread: ${thread.name} (id=${thread.id})")
            appendLine("Exception: ${error.javaClass.name}: ${error.message}")
            appendLine("Stack trace:")
            val trace = StringWriter()
            error.printStackTrace(PrintWriter(trace))
            appendLine(trace.toString().lineSequence().take(MAX_TRACE_LINES).joinToString("\n"))
            appendLine()
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appendToPublicDownloads(app, report)
            } else {
                appendToLegacyDownloads(app, report)
            }
        } catch (_: Throwable) {
            // Never let logging fail the caller.
        }
    }

    /** Logs a handled error (sound screen, service, callbacks) without closing the app. */
    fun handled(context: Context?, error: Throwable, where: String) {
        val ctx = context?.applicationContext ?: return
        try {
            write(ctx, Thread.currentThread(), error, "HANDLED ($where)")
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun appendToPublicDownloads(context: Context, report: String) {
        val resolver = context.contentResolver
        val relativePath = Environment.DIRECTORY_DOWNLOADS + "/"
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Downloads._ID)
        val selection = "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?"
        val selectionArgs = arrayOf("appcrash.txt", relativePath)

        var reportUri: Uri? = null
        resolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID))
                reportUri = android.content.ContentUris.withAppendedId(collection, id)
            }
        }
        if (reportUri == null) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, "appcrash.txt")
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            }
            reportUri = resolver.insert(collection, values) ?: return
        }
        val target = reportUri ?: return
        try {
            resolver.openOutputStream(target, "wa")?.bufferedWriter(Charsets.UTF_8)?.use {
                it.append(report)
            }
        } catch (t: Throwable) {
            // Report write failure must never crash the app.
        }
    }

    private fun appendToLegacyDownloads(context: Context, report: String) {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val target = File(downloads, "appcrash.txt")
        try {
            if (!downloads.exists()) downloads.mkdirs()
            FileOutputStream(target, true).bufferedWriter(Charsets.UTF_8).use { it.append(report) }
        } catch (_: Throwable) {
            FileOutputStream(File(context.filesDir, "appcrash.txt"), true)
                .bufferedWriter(Charsets.UTF_8).use { it.append(report) }
        }
    }
}
