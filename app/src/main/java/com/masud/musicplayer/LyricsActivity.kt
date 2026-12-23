package com.masud.musicplayer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Lyrics screen. Reads a sidecar .lrc file next to the song or embedded lyrics, then
 * highlights the current line when timestamps are present and playback is running.
 */
class LyricsActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private val lines = ArrayList<LyricLine>()
    private val lineViews = ArrayList<TextView>()
    private lateinit var scroll: ScrollView
    private lateinit var status: TextView
    private var synced = false
    private var currentIndex = -1

    private val ticker = object : Runnable {
        override fun run() {
            updateHighlight()
            if (synced && Player.wantsPlay) handler.postDelayed(this, 400L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        val songId = intent.getLongExtra("song_id", -1L)
        val song = LibraryRepository.songById(songId)
        buildUi(song?.title ?: intent.getStringExtra("title") ?: "Lyrics")
        ThemeManager.apply(this)
        if (song == null) {
            showMessage("Song not found in the library.")
            return
        }
        status.text = "Loading lyrics..."
        AppExecutors.bg {
            val result = try {
                Lyrics.load(song)
            } catch (_: Throwable) {
                emptyList() // harmless: a missing or broken lyrics file shows "no lyrics"
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                render(result)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (synced) scheduleTick()
    }

    override fun onStop() {
        handler.removeCallbacks(ticker)
        super.onStop()
    }

    private fun buildUi(title: String) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = ImageButton(this).apply {
            setImageResource(R.drawable.ic_back)
            background = null
            contentDescription = "Back"
            setOnClickListener { finish() }
        }
        header.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))
        header.addView(TextView(this).apply {
            text = title
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header, LinearLayout.LayoutParams(-1, -2))

        status = TextView(this).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(status, LinearLayout.LayoutParams(-1, -2))

        scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(8), dp(6), dp(40))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        tagContent = content
        setContentView(root)
    }

    private var tagContent: LinearLayout? = null

    private fun showMessage(message: String) {
        status.text = message
    }

    private fun render(result: List<LyricLine>) {
        lines.clear()
        lines.addAll(result)
        lineViews.clear()
        tagContent?.removeAllViews()
        if (result.isEmpty()) {
            synced = false
            showMessage(
                "No lyrics found for this song.\nAdd a .lrc file with the same name next to the song, or embed lyrics in the file."
            )
            return
        }
        synced = result.any { it.timeMs >= 0 }
        status.text = if (synced) "Synced lyrics • follows playback" else "Lyrics (no timestamps)"
        val p = ThemeManager.palette(this)
        result.forEach { line ->
            val tv = TextView(this).apply {
                text = line.text
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(9), dp(4), dp(9))
                setTextColor(p.textSecondary)
            }
            tagContent?.addView(tv, LinearLayout.LayoutParams(-1, -2))
            lineViews.add(tv)
        }
        currentIndex = -1
        if (synced) scheduleTick()
        updateHighlight()
    }

    private fun scheduleTick() {
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    private fun updateHighlight() {
        if (!synced || lines.isEmpty()) return
        val pos = Player.position.toLong()
        var idx = 0
        for (i in lines.indices) {
            if (lines[i].timeMs <= pos) idx = i else break
        }
        if (pos < lines.firstOrNull()?.timeMs ?: 0L) idx = -1
        if (idx == currentIndex) return
        currentIndex = idx
        val p = ThemeManager.palette(this)
        for (i in lineViews.indices) {
            val tv = lineViews[i]
            val active = i == idx
            tv.setTextColor(if (active) p.accent else p.textSecondary)
            tv.setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
            tv.alpha = if (active) 1f else 0.72f
        }
        if (idx >= 0) {
            val target = lineViews[idx]
            scroll.post {
                val y = target.top - (scroll.height - target.height) / 2
                scroll.smoothScrollTo(0, y.coerceAtLeast(0))
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        fun start(context: Context, song: Song) {
            context.startActivity(
                Intent(context, LyricsActivity::class.java)
                    .putExtra("song_id", song.id)
                    .putExtra("title", song.title)
            )
        }
    }
}
