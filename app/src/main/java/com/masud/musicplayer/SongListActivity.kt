package com.masud.musicplayer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ListView
import android.widget.TextView
import java.util.Collections

/**
 * A list of songs: an album, artist, folder, Favorites, Recently Played or a user playlist.
 * Playlists can be renamed, deleted, and their songs reordered or removed.
 */
class SongListActivity : Activity() {
    // v5.0.0: interactive edge-swipe back (installed in onCreate below).

    companion object {
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_IDS = "ids"
        private const val EXTRA_PLAYLIST = "playlist"

        fun start(context: Context, title: String, songIds: List<Long>, playlistId: String?) {
            val intent = Intent(context, SongListActivity::class.java)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_IDS, songIds.toLongArray())
                .putExtra(EXTRA_PLAYLIST, playlistId)
            if (context is Activity) MotionEngine.startPush(context, intent) else context.startActivity(intent)
        }
    }

    private var playlistId: String? = null
    private var songs: List<Song> = emptyList()
    private val rows = mutableListOf<Row>()
    private lateinit var adapter: RowAdapter
    private lateinit var titleView: TextView
    private lateinit var subtitleView: TextView
    private lateinit var renameBtn: ImageButton
    private lateinit var deleteBtn: ImageButton
    private lateinit var emptyView: TextView
    private val libraryListener: () -> Unit = { reload() }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_song_list)
        MotionEngine.installEdgeBack(this)
        ThemeManager.apply(this)

        playlistId = intent.getStringExtra(EXTRA_PLAYLIST)
        val editable = playlistId != null

        titleView = findViewById(R.id.title)
        subtitleView = findViewById(R.id.subtitle)
        renameBtn = findViewById(R.id.btn_rename)
        deleteBtn = findViewById(R.id.btn_delete)
        emptyView = findViewById(R.id.empty)
        titleView.text = intent.getStringExtra(EXTRA_TITLE) ?: "Songs"

        renameBtn.visibility = if (editable) View.VISIBLE else View.GONE
        deleteBtn.visibility = if (editable) View.VISIBLE else View.GONE

        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        renameBtn.setOnClickListener { showRenameDialog() }
        deleteBtn.setOnClickListener { confirmDelete() }
        findViewById<Button>(R.id.btn_play_all).setOnClickListener {
            if (songs.isNotEmpty()) Player.playList(this, songs, 0, false)
        }
        findViewById<Button>(R.id.btn_shuffle).setOnClickListener {
            if (songs.isNotEmpty()) Player.playList(this, songs, 0, true)
        }

        adapter = RowAdapter(this, rows)
        adapter.onRowClick = click@{ row ->
            val songId = row.songId ?: return@click
            val song = songs.firstOrNull { it.id == songId } ?: return@click
            // Manual tap: an Unfav song plays once, then allowed songs follow.
            Player.playManual(this, song, songs)
        }
        adapter.onRowLongClick = longClick@{ row, _ ->
            val song = row.songId?.let { id -> songs.firstOrNull { it.id == id } }
            if (song != null) {
                val extras = mutableListOf<Pair<String, () -> Unit>>()
                if (editable) {
                    extras.add("Move up" to { move(song.id, -1) })
                    extras.add("Move down" to { move(song.id, 1) })
                    extras.add("Remove from playlist" to { removeSong(song.id) })
                }
                showSongMenu(this, song, extras)
                true
            } else false
        }
        val list = findViewById<ListView>(R.id.list)
        list.adapter = adapter
        ClayMotion.install(window.decorView)
    }

    override fun onStart() {
        super.onStart()
        LibraryRepository.addListener(libraryListener)
    }

    override fun onStop() {
        LibraryRepository.removeListener(libraryListener)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun playlistOrNull(): Playlist? {
        val pid = playlistId ?: return null
        return UserData.playlists(this).find { it.id == pid }
    }

    private fun reload() {
        val ids: List<Long> = playlistOrNull()?.songIds?.toList()
            ?: intent.getLongArrayExtra(EXTRA_IDS)?.toList()
            ?: emptyList()
        songs = LibraryRepository.songsFor(ids)
        rows.clear()
        // v7.1.0: playlist detail header shows the same 4-tile collage when there is no cover.
        val p = playlistOrNull()
        if (p != null && CollageStore.drawable(this, ids) != null) {
            rows.add(
                Row(
                    key = "collage:header",
                    title = p.name,
                    subtitle = "${songs.size} songs",
                    songIds = emptyList(),
                    collageIds = ids
                )
            )
        }
        rows.addAll(songs.map { songRow(it, ids) })
        adapter.notifyDataSetChanged()
        subtitleView.text = "${songs.size} songs"
        ClayMotion.setVisible(emptyView, songs.isEmpty())
    }

    private fun move(songId: Long, delta: Int) {
        val p = playlistOrNull() ?: return
        val i = p.songIds.indexOf(songId)
        val j = i + delta
        if (i < 0 || j !in p.songIds.indices) return
        Collections.swap(p.songIds, i, j)
        UserData.updatePlaylist(this, p)
        reload()
    }

    private fun removeSong(songId: Long) {
        val p = playlistOrNull() ?: return
        p.songIds.remove(songId)
        UserData.updatePlaylist(this, p)
        reload()
    }

    private fun showRenameDialog() {
        val p = playlistOrNull() ?: return
        val input = EditText(this).apply {
            setText(p.name)
            setSingleLine()
        }
        val pad = (16 * resources.displayMetrics.density).toInt()
        input.setPadding(pad, pad, pad, pad)
        GlassDialog.Builder(this)
            .setTitle("Rename playlist")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    p.name = name
                    UserData.updatePlaylist(this, p)
                    titleView.text = name
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDelete() {
        val pid = playlistId ?: return
        GlassDialog.Builder(this)
            .setTitle("Delete playlist?")
            .setMessage("Songs stay on your phone. Only this playlist is removed.")
            .setPositiveButton("Delete") { _, _ ->
                UserData.deletePlaylist(this, pid)
                finish()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
