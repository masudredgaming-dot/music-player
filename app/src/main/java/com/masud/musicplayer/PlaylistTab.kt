package com.masud.musicplayer

import android.app.AlertDialog
import android.app.Fragment
import android.content.Context
import android.content.Intent
import android.content.ContentValues
import android.database.Cursor
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileOutputStream
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView

/** Home: hero card, quick tiles, recently played and recently added. */

class PlaylistTab : Fragment() {

    private var rootView: View? = null
    private var adapter: RowAdapter? = null
    private val rows = mutableListOf<Row>()
    private val listener: () -> Unit = { refresh() }
    private var pendingExportIds: List<Long> = emptyList()
    private var pendingExportName: String = "playlist"

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val root = inflater.inflate(R.layout.fragment_playlist, container, false)
        val ctx = inflater.context
        val lv = root.findViewById<ListView>(R.id.list)
        val ad = RowAdapter(ctx, rows)
        ad.onRowClick = { row ->
            if (row.key == "smart:unfav") {
                ctx.startActivity(Intent(ctx, UnfavActivity::class.java))
            } else {
                SongListActivity.start(ctx, row.title, row.songIds, row.playlistId)
            }
        }
        ad.onRowLongClick = { row, _ ->
            val pid = row.playlistId
            if (pid != null) {
                playlistMenu(row, pid)
                true
            } else false
        }
        lv.adapter = ad
        root.findViewById<View>(R.id.btn_new_playlist).setOnClickListener {
            showNewPlaylistDialog(ctx) { refresh() }
        }
        root.findViewById<View>(R.id.btn_import_m3u).setOnClickListener {
            try {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(pick, REQ_IMPORT_M3U)
            } catch (t: Throwable) {
                CrashLog.handled(ctx, t, "m3u import picker")
                ctx.toast("No file picker is available")
            }
        }
        rootView = root
        adapter = ad
        activity?.let { ThemeManager.apply(it, root) }
        ClayMotion.install(root)
        return root
    }

    private fun playlistMenu(row: Row, pid: String) {
        val ctx = context ?: return
        val items = arrayOf("Export as M3U", "Rename", "Delete")
        AlertDialog.Builder(ctx)
            .setTitle(row.title)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        pendingExportIds = row.songIds
                        pendingExportName = row.title
                        val safe = row.title.replace(Regex("[^A-Za-z0-9 _-]"), "_").trim().ifEmpty { "playlist" }
                        try {
                            val create = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "audio/x-mpegurl"
                                putExtra(Intent.EXTRA_TITLE, "$safe.m3u")
                            }
                            startActivityForResult(create, REQ_EXPORT_M3U)
                        } catch (t: Throwable) {
                            CrashLog.handled(ctx, t, "m3u export picker")
                            ctx.toast("No file picker is available")
                        }
                    }
                    1 -> renamePlaylist(ctx, pid, row.title)
                    2 -> AlertDialog.Builder(ctx)
                        .setTitle("Delete playlist?")
                        .setMessage("Songs stay on your phone. Only this playlist is removed.")
                        .setPositiveButton("Delete") { _, _ ->
                            UserData.deletePlaylist(ctx, pid)
                            refresh()
                        }
                        .setNegativeButton("Cancel", null).show()
                }
            }
            .show()
    }

    private fun renamePlaylist(ctx: android.content.Context, pid: String, oldName: String) {
        val input = EditText(ctx).apply {
            setText(oldName)
            setSingleLine()
        }
        val pad = (16 * ctx.resources.displayMetrics.density).toInt()
        input.setPadding(pad, pad, pad, pad)
        AlertDialog.Builder(ctx)
            .setTitle("Rename playlist")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    val all = UserData.playlists(ctx)
                    all.find { it.id == pid }?.let {
                        it.name = name
                        UserData.updatePlaylist(ctx, it)
                        refresh()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val ctx = context ?: return
        if (resultCode != android.app.Activity.RESULT_OK || data?.data == null) return
        val uri = data.data ?: return
        if (requestCode == REQ_EXPORT_M3U) {
            try {
                val songs = LibraryRepository.songsFor(pendingExportIds)
                val text = buildString {
                    appendLine("#EXTM3U")
                    appendLine("#PLAYLIST:${pendingExportName}")
                    songs.forEach { s ->
                        appendLine("#EXTINF:${s.durationMs / 1000},${s.artist} - ${s.title}")
                        appendLine(s.path ?: s.title)
                    }
                }
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                ctx.toast("Exported ${songs.size} songs to M3U")
            } catch (t: Throwable) {
                CrashLog.handled(ctx, t, "m3u export")
                ctx.toast("Could not export the playlist")
            }
        } else if (requestCode == REQ_IMPORT_M3U) {
            AppExecutors.bg {
                var added = 0
                var playlistName = "Imported M3U"
                try {
                    val text = ctx.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    } ?: ""
                    val all = LibraryRepository.songs
                    val byPath = HashMap<String, Long>()
                    val byBase = HashMap<String, Long>()
                    val byTitle = HashMap<String, Long>()
                    all.forEach { s ->
                        s.path?.let { p ->
                            byPath[p] = s.id
                            byBase[p.substringAfterLast('/').lowercase()] = s.id
                        }
                        byTitle[(s.artist + " - " + s.title).lowercase()] = s.id
                        byTitle[s.title.lowercase()] = s.id
                    }
                    val ids = LinkedHashSet<Long>()
                    text.lineSequence().forEach { rawLine ->
                        val line = rawLine.trim()
                        if (line.isEmpty()) return@forEach
                        if (line.startsWith("#PLAYLIST:")) {
                            playlistName = line.removePrefix("#PLAYLIST:").trim().ifEmpty { playlistName }
                            return@forEach
                        }
                        if (line.startsWith("#")) return@forEach
                        val id = byPath[line]
                            ?: byBase[line.substringAfterLast('/').lowercase()]
                            ?: byTitle[line.replace('\\', '/').substringAfterLast('/').removeSuffix(".mp3")
                                .removeSuffix(".m4a").lowercase()]
                        if (id != null) ids.add(id)
                    }
                    added = ids.size
                    if (ids.isNotEmpty()) {
                        var name = playlistName
                        val existing = UserData.playlists(ctx).map { it.name }.toSet()
                        var n = 2
                        while (name in existing) {
                            name = "$playlistName ($n)"
                            n++
                        }
                        val p = UserData.createPlaylist(ctx, name)
                        p.songIds.addAll(ids)
                        UserData.updatePlaylist(ctx, p)
                    }
                } catch (t: Throwable) {
                    CrashLog.handled(ctx, t, "m3u import")
                }
                activity?.runOnUiThread {
                    if (activity?.isFinishing == true || activity?.isDestroyed == true) return@runOnUiThread
                    if (added > 0) ctx.toast("Imported $added songs into a new playlist")
                    else ctx.toast("No songs matched the M3U file")
                    refresh()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        LibraryRepository.addListener(listener)
        refresh()
    }

    override fun onPause() {
        super.onPause()
        LibraryRepository.removeListener(listener)
    }

    override fun onDestroyView() {
        rootView = null
        adapter = null
        super.onDestroyView()
    }

    private fun refresh() {
        val ctx = context ?: return
        if (rootView == null) return
        val favorites = UserData.favorites(ctx)
        val recent = UserData.recent(ctx)
        val added = LibraryRepository.recentlyAddedIds()
        val counts = UserData.playCounts(ctx)
        val mostPlayed = counts.entries.sortedByDescending { it.value }.map { it.key }
            .mapNotNull { id -> LibraryRepository.songById(id)?.id }
        val neverPlayed = LibraryRepository.songs.filter { !counts.containsKey(it.id) }.map { it.id }

        rows.clear()
        rows.add(smartRow("smart:favorites", "Favorites", favorites, R.drawable.ic_heart))
        rows.add(smartRow("smart:recent", "Recently Played", recent, R.drawable.ic_clock))
        rows.add(smartRow("smart:added", "Recently Added", added, R.drawable.ic_add))
        rows.add(smartRow("smart:most", "Most Played", mostPlayed.take(100), R.drawable.ic_star))
        rows.add(smartRow("smart:never", "Never Played", neverPlayed, R.drawable.ic_moon))
        rows.add(
            Row(
                key = "smart:unfav",
                title = "Unfav (blocked, manual only)",
                subtitle = "${UserData.unfavIds(ctx).size} songs",
                songIds = emptyList(),
                iconRes = R.drawable.ic_unfav
            )
        )
        UserData.playlists(ctx).forEach { p ->
            rows.add(
                Row(
                    key = p.id,
                    title = p.name,
                    subtitle = "${p.songIds.size} songs",
                    songIds = p.songIds.toList(),
                    playlistId = p.id,
                    iconRes = R.drawable.ic_playlist,
                    collageIds = p.songIds.toList()
                )
            )
        }
        adapter?.notifyDataSetChanged()
    }

    private fun smartRow(key: String, title: String, ids: List<Long>, iconRes: Int): Row = Row(
        key = key,
        title = title,
        subtitle = "${ids.size} songs",
        songIds = ids,
        iconRes = iconRes
    )

    companion object {
        private const val REQ_EXPORT_M3U = 7501
        private const val REQ_IMPORT_M3U = 7502
    }
}

/** Settings: library tools, appearance, playback options, backup and about. */
