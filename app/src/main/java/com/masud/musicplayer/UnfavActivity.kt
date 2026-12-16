package com.masud.musicplayer

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.ListView
import android.widget.TextView

/**
 * The Unfav list. Songs here never start automatically from shuffle, next, previous,
 * play all, repeat, queue rebuild or auto-advance. Tap the crossed heart on a row to
 * remove it from the list; tap the row itself to play that one song manually.
 */
class UnfavActivity : Activity() {

    private val rows = mutableListOf<Row>()
    private var songs: List<Song> = emptyList()
    private lateinit var adapter: RowAdapter
    private lateinit var emptyView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tool_list)
        ThemeManager.apply(this)
        findViewById<TextView>(R.id.title).text = "Unfav"
        findViewById<TextView>(R.id.subtitle).text = "Blocked from autoplay. Tap a song to play it once."
        findViewById<ImageButton>(R.id.btn_back).setOnClickListener { finish() }
        emptyView = findViewById(R.id.empty)
        emptyView.text = "No blocked songs.\nTap the crossed-heart icon on a song to block it from autoplay."
        adapter = RowAdapter(this, rows)
        adapter.onUnfavToggled = { _, _ -> reload() }
        adapter.onRowClick = click@{ row ->
            val songId = row.songId ?: return@click
            val song = songs.firstOrNull { it.id == songId }
                ?: LibraryRepository.songById(songId)
                ?: return@click
            val allowed = LibraryRepository.songs.filter { !UserData.isUnfav(this, it.id) }
            Player.playManual(this, song, allowed)
        }
        val list = findViewById<ListView>(R.id.list)
        list.adapter = adapter
        ClayMotion.install(window.decorView)
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.apply(this)
        reload()
    }

    private fun reload() {
        val ids = UserData.unfavIds(this)
        songs = LibraryRepository.songsFor(ids)
        rows.clear()
        rows.addAll(songs.map { songRow(it, ids) })
        adapter.notifyDataSetChanged()
        ClayMotion.setVisible(emptyView, songs.isEmpty())
    }
}
