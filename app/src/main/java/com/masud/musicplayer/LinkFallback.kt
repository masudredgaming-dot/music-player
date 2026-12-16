package com.masud.musicplayer

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Hand-off for links the in-app downloader could not open.
 * Shows the phone's own app chooser so the user can pass the link to a browser or another
 * downloader app. Pure framework intents; nothing leaves the phone unless the user picks it.
 */
object LinkFallback {

    /** Opens the link chooser (view first, then share). Returns false when no app exists. */
    fun openExternal(context: Context, url: String): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
        val uri = try {
            Uri.parse(clean)
        } catch (_: Exception) {
            null
        } ?: return false
        // 1. View chooser: browsers, YouTube and other link-handling apps.
        if (uri.scheme == "http" || uri.scheme == "https") {
            try {
                val view = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val chooser = Intent.createChooser(view, "Open link in another app")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
                return true
            } catch (t: Throwable) {
                CrashLog.handled(context, t, "fallback view")
            }
        }
        // 2. Share chooser: hand the link text to a downloader app that accepts shared text.
        return shareExternal(context, clean)
    }

    /** Opens the link in the phone's browser. Falls back to the app chooser. */
    fun openBrowser(context: Context, url: String): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
        return try {
            val view = Intent(Intent.ACTION_VIEW, Uri.parse(clean))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(view)
            true
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "fallback browser")
            openExternal(context, clean)
        }
    }

    /** Shares the raw link text through the system share sheet. */
    fun shareExternal(context: Context, url: String): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
        return try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, clean)
                putExtra(Intent.EXTRA_SUBJECT, "Music link")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(send, "Share link to another app")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "fallback share")
            false
        }
    }
}
