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
        val list = findViewById<ListView>(R.id.list)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            val song = rows.getOrNull(position)?.songId?.let { LibraryRepository.songById(it) } ?: return@setOnItemClickListener
            val allowed = LibraryRepository.songs.filter { !UserData.isUnfav(this, it.id) }
            Player.playManual(this, song, allowed)
        }
        ClayMotion.install(window.decorView)
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.apply(this)
        reload()
    }

    private fun reload() {
        val ids = UserData.unfavIds(this)
        val songs = LibraryRepository.songsFor(ids)
        rows.clear()
        rows.addAll(songs.map { songRow(it, ids) })
        adapter.notifyDataSetChanged()
        ClayMotion.setVisible(emptyView, songs.isEmpty())
    }
}
