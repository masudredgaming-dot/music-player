package com.masud.musicplayer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Listening Stats screen (v3.0.0): total listening time, songs played, top 5 artists, albums
 * and songs, a real 7-day bar chart and a 30-day total. All data is local (StatsStore).
 */
class ListeningStatsActivity : Activity() {

    private lateinit var totalValue: TextView
    private lateinit var playsValue: TextView
    private lateinit var day30Value: TextView
    private lateinit var weekTotal: TextView
    private lateinit var chart: BarChartView
    private lateinit var artistsBox: LinearLayout
    private lateinit var albumsBox: LinearLayout
    private lateinit var songsBox: LinearLayout
    private lateinit var historyBox: LinearLayout
    private var uiReady = false

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        buildUi()
        ThemeManager.apply(this)
        render()
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.apply(this)
        render()
    }

    private fun buildUi() {
        val root = FrameLayout(this)
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(28))
        }

        // top bar
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = ImageButton(this).apply {
            setImageResource(R.drawable.ic_back)
            background = null
            contentDescription = "Back"
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { finish() }
        }
        bar.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), 0, 0, 0)
        }
        titles.addView(GradientTextView(this).apply {
            text = "Listening Stats"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 25f)
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            gradientAnimated = true
        })
        titles.addView(TextView(this).apply {
            text = "Saved on this phone • updates as songs play"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        })
        bar.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(bar, LinearLayout.LayoutParams(-1, -2))

        // summary card
        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        }
        summary.addView(label("TOTAL LISTENING TIME", this))
        totalValue = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            setTextColor(ThemeManager.palette(this@ListeningStatsActivity).accent)
        }
        summary.addView(totalValue)
        val playsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        playsValue = statBox(playsRow, "SONGS PLAYED")
        day30Value = statBox(playsRow, "LAST 30 DAYS")
        summary.addView(playsRow, LinearLayout.LayoutParams(-1, -2))
        col.addView(summary, LinearLayout.LayoutParams(-1, -2))

        // chart card
        val chartCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        }
        chartCard.addView(label("LAST 7 DAYS", this))
        weekTotal = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(2), 0, dp(6))
        }
        chartCard.addView(weekTotal)
        chart = BarChartView(this)
        chartCard.addView(chart, LinearLayout.LayoutParams(-1, dp(130)))
        col.addView(chartCard, LinearLayout.LayoutParams(-1, -2))

        // top lists
        val topCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        }
        topCard.addView(label("TOP 5 SONGS", this))
        songsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        topCard.addView(songsBox)
        topCard.addView(label("TOP 5 ARTISTS", this).apply { setPadding(0, dp(14), 0, 0) })
        artistsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        topCard.addView(artistsBox)
        topCard.addView(label("TOP 5 ALBUMS", this).apply { setPadding(0, dp(14), 0, 0) })
        albumsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        topCard.addView(albumsBox)
        col.addView(topCard, LinearLayout.LayoutParams(-1, -2))

        // v4.0.0 recent plays card
        val historyCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        }
        historyCard.addView(label("RECENT PLAYS", this))
        historyBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        historyCard.addView(historyBox)
        col.addView(historyCard, LinearLayout.LayoutParams(-1, -2))

        // reset
        val reset = Button(this).apply {
            text = "Reset stats"
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setOnClickListener { confirmReset() }
        }
        col.addView(reset, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(18) })
        col.addView(TextView(this).apply {
            text =             "Resetting clears the listening time, recent plays, the play counts in Playlist → Most Played and this chart."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(8), dp(4), 0)
        }, LinearLayout.LayoutParams(-1, -2))

        scroll.addView(col)
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        MotionEngine.installEdgeBack(this)
        uiReady = true
    }

    private fun label(caption: String, ctx: Context): TextView = TextView(ctx).apply {
        text = caption
        letterSpacing = 0.08f
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        setTextColor(ThemeManager.palette(ctx).accent)
    }

    private fun statBox(parent: LinearLayout, caption: String): TextView {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(8), 0)
        }
        box.addView(label(caption, this))
        val value = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            setTextColor(ThemeManager.palette(this@ListeningStatsActivity).textPrimary)
        }
        box.addView(value)
        parent.addView(box, LinearLayout.LayoutParams(0, -2, 1f))
        return value
    }

    private fun render() {
        if (!uiReady) return
        val p = ThemeManager.palette(this)
        val snap = StatsStore.snapshot(this)
        val today = StatsMath.dayKey(System.currentTimeMillis())
        totalValue.text = StatsMath.formatListening(snap.totalMs)
        totalValue.setTextColor(p.accent)
        playsValue.text = "${snap.plays}"
        playsValue.setTextColor(p.textPrimary)
        day30Value.text = StatsMath.formatListening(StatsMath.sumLastDays(snap.days, today, 30))
        day30Value.setTextColor(p.textPrimary)
        weekTotal.text = "This week: ${StatsMath.formatListening(StatsMath.sumLastDays(snap.days, today, 7))}  •  ${Lang.t(this, "streak")}: ${StreakMath.current(snap.days.keys, today)} ${Lang.t(this, "streak_days")} (${Lang.t(this, "streak_best")}: ${StreakMath.best(snap.days.keys)})"
        weekTotal.setTextColor(p.textSecondary)
        chart.setData(StatsMath.lastNDays(snap.days, today, 7), p)

        // Play counts: v3 stats plus the all-time counts kept since v1.
        val legacy = UserData.playCounts(this)
        val counts = LinkedHashMap<Long, Int>()
        legacy.forEach { (k, v) -> counts[k] = v }
        snap.songPlays.forEach { (k, v) -> counts[k] = maxOf(counts[k] ?: 0, v) }

        val topSongs = StatsMath.topN(counts, 5)
        fillTop(
            songsBox,
            topSongs.map { (id, n) ->
                val s = LibraryRepository.songById(id)
                val name = if (s != null) "${s.uiTitle} — ${s.uiArtist.ifBlank { "Unknown" }}" else "Removed song"
                name to "$n play" + (if (n == 1) "" else "s")
            },
            "No plays yet. Play a song and it will appear here."
        )

        val artistCounts = LinkedHashMap<Long, Int>()
        val albumCounts = LinkedHashMap<Long, Int>()
        val artistNames = HashMap<Long, String>()
        val albumNames = HashMap<Long, String>()
        var nextArtistKey = -1L
        var nextAlbumKey = -1L
        val artistKeyByName = HashMap<String, Long>()
        val albumKeyByName = HashMap<String, Long>()
        counts.forEach { (songId, n) ->
            val s = LibraryRepository.songById(songId) ?: return@forEach
            val artist = s.uiArtist.ifBlank { "Unknown artist" }
            val aKey = artistKeyByName.getOrPut(artist) { nextArtistKey-- }
            artistNames[aKey] = artist
            artistCounts[aKey] = (artistCounts[aKey] ?: 0) + n
            val album = s.uiAlbum.ifBlank { "Unknown album" }
            val alKey = albumKeyByName.getOrPut(album) { nextAlbumKey-- }
            albumNames[alKey] = album
            albumCounts[alKey] = (albumCounts[alKey] ?: 0) + n
        }
        fillTop(
            artistsBox,
            StatsMath.topN(artistCounts, 5).map { (k, n) -> (artistNames[k] ?: "Unknown artist") to "$n play" + (if (n == 1) "" else "s") },
            "No artist data yet."
        )
        fillTop(
            albumsBox,
            StatsMath.topN(albumCounts, 5).map { (k, n) -> (albumNames[k] ?: "Unknown album") to "$n play" + (if (n == 1) "" else "s") },
            "No album data yet."
        )

        // v4.0.0 recent plays with relative time.
        val history = HistoryMath.latest(StatsStore.history(this), 15)
        val now = System.currentTimeMillis()
        fillTop(
            historyBox,
            history.map { e ->
                val s = LibraryRepository.songById(e.songId)
                val name = if (s != null) "${s.uiTitle} — ${s.uiArtist.ifBlank { "Unknown" }}" else "Removed song"
                name to HistoryMath.relativeLabel(e.atMs, now)
            },
            "No plays yet. Start a song and it will appear here."
        )
    }

    private fun fillTop(box: LinearLayout, rows: List<Pair<String, String>>, empty: String) {
        box.removeAllViews()
        val p = ThemeManager.palette(this)
        if (rows.isEmpty()) {
            box.addView(TextView(this).apply {
                text = empty
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(p.textSecondary)
                setPadding(0, dp(6), 0, dp(2))
            })
            return
        }
        rows.forEachIndexed { i, (name, count) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(7), 0, dp(3))
            }
            row.addView(TextView(this).apply {
                text = "${i + 1}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
                setTextColor(p.accent)
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(dp(26), -2))
            row.addView(TextView(this).apply {
                text = name
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(p.textPrimary)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(TextView(this).apply {
                text = count
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(p.textSecondary)
                setPadding(dp(8), 0, 0, 0)
            })
            box.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle("Reset stats?")
            .setMessage("Listening time, the 7-day chart and play counts are cleared. Your songs, favorites and playlists stay.")
            .setPositiveButton("Reset") { _, _ ->
                StatsStore.reset(this)
                UserData.resetPlayCounts(this)
                ClaySnack.show(this, "Stats reset")
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Seven rounded gradient bars with day letters under them. */
    private class BarChartView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        private var values: List<Pair<Long, Long>> = emptyList()
        private var palette: ThemeManager.Palette = ThemeManager.palette(context)
        private val rect = RectF()

        // v4.0.0: bars grow in with a short ease-out when the chart is shown.
        private var grow = 1f
        private var growAnim: android.animation.ValueAnimator? = null

        fun setData(data: List<Pair<Long, Long>>, p: ThemeManager.Palette) {
            values = data
            palette = p
            try { growAnim?.cancel() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            growAnim = null
            if (isAttachedToWindow && !UserData.effectsOff(context)) {
                val a = android.animation.ValueAnimator.ofFloat(0f, 1f)
                a.duration = 560L
                a.interpolator = android.view.animation.DecelerateInterpolator()
                a.addUpdateListener {
                    grow = it.animatedValue as Float
                    invalidate()
                }
                grow = 0f
                growAnim = a
                a.start()
            } else {
                grow = 1f
            }
            invalidate()
        }

        override fun onDetachedFromWindow() {
            try { growAnim?.cancel() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            growAnim = null
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val p = palette
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val d = resources.displayMetrics.density
            val labelH = 22f * d
            val chartH = (h - labelH).coerceAtLeast(1f)
            val n = 7
            val slot = w / n
            val barW = slot * 0.46f
            val valuesList = values.map { it.second }
            val fractions = StatsMath.barFractions(valuesList)
            val maxVal = valuesList.maxOrNull() ?: 0L
            for (i in 0 until n) {
                val frac = fractions.getOrElse(i) { 0f }
                val value = valuesList.getOrElse(i) { 0L }
                val dayKey = values.getOrNull(i)?.first
                val cx = slot * i + slot / 2f
                // track
                paint.color = ThemeManager.withAlpha(p.textMuted, if (p.dark) 0.16f else 0.12f)
                rect.set(cx - barW / 2f, 4f * d, cx + barW / 2f, chartH - 4f * d)
                canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint)
                // bar
                val growNow = grow.coerceIn(0f, 1f)
                if (value > 0L && growNow > 0.01f) {
                    val bh = maxOf(((chartH - 8f * d) * frac * growNow), 2f * d)
                    val top = chartH - 4f * d - bh
                    rect.set(cx - barW / 2f, top, cx + barW / 2f, chartH - 4f * d)
                    paint.shader = android.graphics.LinearGradient(
                        0f, top, 0f, chartH,
                        ThemeManager.lighten(p.accent, 0.25f),
                        ThemeManager.blend(p.accent, p.accent2, 0.55f),
                        android.graphics.Shader.TileMode.CLAMP
                    )
                    canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint)
                    paint.shader = null
                    // value label above the bar when it is the tallest or big enough
                    if (growNow > 0.75f && (value == maxVal || frac > 0.55f)) {
                        textPaint.textSize = 9.5f * d
                        textPaint.color = p.textSecondary
                        canvas.drawText(StatsMath.formatListening(value), cx, (top - 3f * d).coerceAtLeast(9f * d), textPaint)
                    }
                }
                // day letter
                textPaint.textSize = 11f * d
                textPaint.color = if (i == n - 1) p.accent else p.textMuted
                val letter = if (dayKey != null) StatsMath.dayLetter(dayKey) else "·"
                canvas.drawText(letter, cx, h - 5f * d, textPaint)
            }
        }
    }
}
