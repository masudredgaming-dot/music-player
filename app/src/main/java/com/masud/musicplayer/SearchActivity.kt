package com.masud.musicplayer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/**
 * Global search (v3.0.0): one box finds songs, albums, artists, playlists and folders.
 * Results are grouped and filter as you type. Recent searches are kept locally.
 */
class SearchActivity : Activity() {

    companion object {
        private const val RECENT_PREFS = "search_recent_v3"
        private const val KEY_RECENT = "recent"
        private const val RECENT_LIMIT = 8

        fun open(context: Context) {
            context.startActivity(Intent(context, SearchActivity::class.java))
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val rows = mutableListOf<Row>()
    private lateinit var adapter: RowAdapter
    private lateinit var input: EditText
    private lateinit var summary: TextView
    private lateinit var emptyView: TextView
    private var query = ""
    private val applyFilter = Runnable { refresh() }
    private val libraryListener: () -> Unit = {
        main.removeCallbacks(applyFilter)
        main.postDelayed(applyFilter, 80L)
    }
    private var lastResults: List<Row> = emptyList()

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        buildUi()
        ThemeManager.apply(this)
        if (LibraryRepository.songs.isEmpty() && hasAudioPermission(this)) LibraryRepository.refresh(this)
        refresh()
    }

    override fun onStart() {
        super.onStart()
        LibraryRepository.addListener(libraryListener)
    }

    override fun onStop() {
        LibraryRepository.removeListener(libraryListener)
        main.removeCallbacks(applyFilter)
        super.onStop()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), 0)
        }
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
        val title = GradientTextView(this).apply {
            text = "Search"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 25f)
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            gradientAnimated = true
        }
        bar.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(bar, LinearLayout.LayoutParams(-1, -2))

        input = EditText(this).apply {
            hint = "Songs, albums, artists, playlists, folders"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    rememberQuery(query)
                    refresh()
                    hideKeyboard()
                    true
                } else false
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    query = s?.toString().orEmpty()
                    main.removeCallbacks(applyFilter)
                    main.postDelayed(applyFilter, 110L)
                }
            })
        }
        root.addView(input, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        summary = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(4), dp(8), dp(4), dp(4))
            text = "Type to search your library"
        }
        root.addView(summary, LinearLayout.LayoutParams(-1, -2))

        adapter = RowAdapter(this, rows)
        adapter.onRowClick = click@{ row ->
            if (row.key.startsWith("h:")) return@click
            if (row.key == "recent:clear") {
                saveRecent(emptyList())
                refresh()
                return@click
            }
            if (row.key.startsWith("recent:")) {
                input.setText(row.title)
                input.setSelection(input.text.length)
                return@click
            }
            rememberQuery(query)
            val songId = row.songId
            if (songId != null) {
                val song = LibraryRepository.songById(songId) ?: return@click
                val list = LibraryRepository.songsFor(row.songIds)
                Player.playManual(this, song, if (list.isNotEmpty()) list else listOf(song))
            } else {
                val ids = row.songIds
                val playlist = row.playlistId
                if (ids.isNotEmpty() || playlist != null) {
                    SongListActivity.start(this, row.title, ids, playlist)
                }
            }
        }
        adapter.onRowLongClick = long@{ row, _ ->
            val song = row.songId?.let { LibraryRepository.songById(it) } ?: return@long false
            showSongMenu(this, song)
            true
        }
        val list = ListView(this).apply {
            adapter = this@SearchActivity.adapter
            divider = null
            dividerHeight = 0
            clipToPadding = false
            setPadding(0, 0, 0, dp(24))
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(4) }
        }
        root.addView(list)

        emptyView = TextView(this).apply {
            text = "No songs match your search."
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(12), dp(20), dp(12), dp(20))
            visibility = View.GONE
        }
        val frame = FrameLayout(this)
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))
        frame.addView(emptyView, FrameLayout.LayoutParams(-1, dp(160), Gravity.CENTER))
        setContentView(frame)
        MotionEngine.installEdgeBack(this)
        input.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.apply(this)
        refresh()
    }

    private fun refresh() {
        val all = LibraryRepository.songs
        val q = query.trim().lowercase()
        rows.clear()
        lastResults = emptyList()
        if (q.isEmpty()) {
            summary.text = if (all.isEmpty()) {
                "No songs loaded yet. Grant audio permission in the app first."
            } else {
                "${all.size} songs • albums, artists, playlists and folders are searched too"
            }
            val recents = recentList(this)
            if (recents.isNotEmpty()) {
                rows.add(Row(key = "h:recent", title = "RECENT SEARCHES"))
                recents.forEach { r ->
                    rows.add(Row(key = "recent:$r", title = r, subtitle = "Tap to search again", iconRes = R.drawable.ic_clock))
                }
                rows.add(Row(key = "recent:clear", title = "Clear recent searches", iconRes = R.drawable.ic_close))
            }
            adapter.notifyDataSetChanged()
            emptyView.visibility = View.GONE
            return
        }
        val matches = all.filter { s ->
            s.uiTitle.lowercase().contains(q) || s.uiArtist.lowercase().contains(q) ||
                s.uiAlbum.lowercase().contains(q) || s.folderName.lowercase().contains(q)
        }
        val songHits = matches.take(25)
        val songIds = songHits.map { it.id }
        if (songHits.isNotEmpty()) {
            rows.add(Row(key = "h:songs", title = "SONGS (${matches.size})"))
            rows.addAll(songHits.map { songRow(it, songIds) })
            lastResults = lastResults + songHits.map { songRow(it, songIds) }
        }
        val albums = LibraryRepository.albumGroups().filter { it.title.lowercase().contains(q) }.take(10)
        if (albums.isNotEmpty()) {
            rows.add(Row(key = "h:albums", title = "ALBUMS (${albums.size})"))
            albums.forEach { g ->
                rows.add(Row(key = g.key, title = g.title, subtitle = g.subtitle, songIds = g.songIds, art = g.artwork))
            }
        }
        val artists = LibraryRepository.artistGroups().filter { it.title.lowercase().contains(q) }.take(10)
        if (artists.isNotEmpty()) {
            rows.add(Row(key = "h:artists", title = "ARTISTS (${artists.size})"))
            artists.forEach { g ->
                rows.add(Row(key = g.key, title = g.title, subtitle = g.subtitle, songIds = g.songIds, art = g.artwork))
            }
        }
        val playlists = UserData.playlists(this).filter { it.name.lowercase().contains(q) }.take(10)
        if (playlists.isNotEmpty()) {
            rows.add(Row(key = "h:playlists", title = "PLAYLISTS (${playlists.size})"))
            playlists.forEach { p ->
                rows.add(
                    Row(
                        key = "pl:" + p.id, title = p.name, subtitle = "${p.songIds.size} songs",
                        songIds = p.songIds.toList(), playlistId = p.id, iconRes = R.drawable.ic_playlist
                    )
                )
            }
        }
        val folders = LibraryRepository.folderGroups().filter {
            it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
        }.take(10)
        if (folders.isNotEmpty()) {
            rows.add(Row(key = "h:folders", title = "FOLDERS (${folders.size})"))
            folders.forEach { g ->
                rows.add(Row(key = g.key, title = g.title, subtitle = g.subtitle, songIds = g.songIds, iconRes = R.drawable.ic_folder))
            }
        }
        val total = rows.count { !it.key.startsWith("h:") }
        summary.text = if (total == 0) "Nothing found" else "$total result" + (if (total == 1) "" else "s") + " for \"${query.trim()}\""
        adapter.notifyDataSetChanged()
        emptyView.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun rememberQuery(q: String) {
        val text = q.trim()
        if (text.length < 2) return
        val list = recentList(this).toMutableList()
        list.remove(text)
        list.add(0, text)
        saveRecent(list.take(RECENT_LIMIT))
    }

    private fun saveRecent(list: List<String>) {
        getSharedPreferences(RECENT_PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_RECENT, list.joinToString("\n")).apply()
    }

    private fun recentList(ctx: Context): List<String> {
        val raw = ctx.getSharedPreferences(RECENT_PREFS, Context.MODE_PRIVATE).getString(KEY_RECENT, null) ?: return emptyList()
        return raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun hideKeyboard() {
        try {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }
}
