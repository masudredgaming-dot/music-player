package com.masud.musicplayer

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.net.URLDecoder
import java.util.Locale

/** Receives shared URLs and downloads publicly reachable direct media files. */
class LinkImportActivity : Activity() {
    companion object {
        const val EXTRA_SHARED_TEXT = "shared_text"
        const val EXTRA_SHARED_URI = "shared_uri"
        private val MEDIA_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "mp4", "m4v", "webm", "3gp", "mov")
    }

    private lateinit var input: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        buildScreen()
        ThemeManager.apply(this)
        val shared = intent.getStringExtra(EXTRA_SHARED_TEXT)
            ?: intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
        val sharedUri = intent.getStringExtra(EXTRA_SHARED_URI)
        val extracted = extractUrl(shared.orEmpty())
        if (extracted.isNotBlank()) input.setText(extracted)
        else if (!sharedUri.isNullOrBlank()) {
            status.text = "A shared media file was received, but this version accepts shareable links. Paste a public direct media URL below."
        }
    }

    private fun buildScreen() {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(26), dp(22), dp(24))
        }
        scroll.addView(root)
        setContentView(scroll)

        val title = TextView(this).apply {
            text = "Import & Download"
            textSize = 25f
            setTypeface(typeface, Typeface.BOLD)
        }
        root.addView(title, matchWrap())
        val subtitle = TextView(this).apply {
            text = "Share a link from another app, or paste a media URL here."
            textSize = 14f
            setPadding(0, dp(8), 0, dp(20))
        }
        root.addView(subtitle, matchWrap())

        input = EditText(this).apply {
            hint = "https://example.com/song.mp3"
            textSize = 14f
            minLines = 2
            maxLines = 4
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        root.addView(input, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        val download = Button(this).apply {
            text = "Download media"
            isAllCaps = false
            setOnClickListener { beginDownload() }
        }
        root.addView(download, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(10) })

        val open = Button(this).apply {
            text = "Open original link"
            isAllCaps = false
            setOnClickListener { openOriginal() }
        }
        root.addView(open, LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(18) })

        status = TextView(this).apply {
            text = "Supported: public direct MP3, M4A, WAV, FLAC, MP4, WebM and similar media-file URLs."
            textSize = 13f
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        root.addView(status, matchWrap())

        val note = TextView(this).apply {
            text = "Platform links (YouTube, TikTok, Facebook) may open their original app/site instead. Downloading is available only when the platform provides an authorized direct media file. Private, DRM-protected or login-only media cannot be extracted here."
            textSize = 12f
            setPadding(0, dp(18), 0, 0)
        }
        root.addView(note, matchWrap())
        ClayMotion.install(root)
    }

    private fun beginDownload() {
        val raw = input.text?.toString()?.trim().orEmpty()
        val url = extractUrl(raw)
        val uri = try { Uri.parse(url) } catch (_: Exception) { null }
        if (uri == null || (uri.scheme != "https" && uri.scheme != "http") || uri.host.isNullOrBlank()) {
            status.text = "Please enter a valid http:// or https:// media URL."
            return
        }
        val host = uri.host
        if (host.isNullOrBlank()) {
            status.text = "ঠিকানা খালি বা ভুল। একটি http:// অথবা https:// লিংক দিন।"
            return
        }
        if (isKnownPlatform(host.lowercase(Locale.ROOT))) {
            status.text = "This is a ${platformName(host)} page link, not a direct media file. Use the platform's own permitted download/offline option, or share a direct media-file URL you are authorized to download."
            return
        }
        val path = uri.lastPathSegment.orEmpty()
        val extension = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension !in MEDIA_EXTENSIONS) {
            status.text = "This link does not look like a direct supported media file. A webpage URL cannot be treated as an MP3/MP4 download."
            return
        }
        try {
            val decodedName = URLDecoder.decode(path, "UTF-8").substringAfterLast('/').ifBlank { "media.$extension" }
            val safeName = decodedName.replace(Regex("[^A-Za-z0-9._ -]"), "_").take(100).ifBlank { "media.$extension" }
            val request = DownloadManager.Request(uri).apply {
                setTitle(safeName)
                setDescription("Downloading with MUSIC PLAYER")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(false)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "MUSIC PLAYER/$safeName")
                setMimeType(mimeFor(extension))
            }
            val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            hideKeyboard()
            status.text = "Download queued: $safeName\nAndroid will show progress and completion in notifications. File destination: Download/MUSIC PLAYER."
            ClaySnack.show(this, "Download started")
        } catch (e: Exception) {
            status.text = "Could not start download: ${e.localizedMessage ?: "unknown error"}"
        }
    }

    private fun openOriginal() {
        val url = extractUrl(input.text?.toString().orEmpty())
        val uri = try { Uri.parse(url) } catch (_: Exception) { null }
        if (uri == null || (uri.scheme != "https" && uri.scheme != "http") || uri.host.isNullOrBlank()) {
            status.text = "Enter a valid link first."
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: Exception) {
            status.text = "No browser or app is available to open this link."
        }
    }

    private fun extractUrl(value: String): String {
        val match = Regex("https?://[^\\s<>\\\"']+", RegexOption.IGNORE_CASE).find(value.trim()) ?: return ""
        return match.value.trimEnd('.', ',', ')', ']', '}', '!', '?')
    }

    private fun isKnownPlatform(host: String): Boolean {
        val h = host.removePrefix("www.").removePrefix("m.")
        return h == "youtube.com" || h.endsWith(".youtube.com") || h == "youtu.be" ||
            h == "tiktok.com" || h.endsWith(".tiktok.com") ||
            h == "facebook.com" || h.endsWith(".facebook.com") || h == "fb.watch"
    }

    private fun platformName(host: String): String = when {
        host.contains("youtube") || host == "youtu.be" -> "YouTube"
        host.contains("tiktok") -> "TikTok"
        else -> "Facebook"
    }

    private fun mimeFor(ext: String): String = when (ext) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "ogg", "opus" -> "audio/ogg"
        "mp4", "m4v", "3gp" -> "video/mp4"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        else -> "application/octet-stream"
    }

    private fun hideKeyboard() {
        try { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0) } catch (_: Exception) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
}
