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

class LibraryTab : Fragment() {

    private var rootView: View? = null
    private var list: ListView? = null
    private var adapter: RowAdapter? = null
    private val rows = mutableListOf<Row>()
    private var tabIndex = 0
    private var query = ""
    private var visible: List<Song> = emptyList()
    private val selected = LinkedHashSet<Long>()
    private val listener: () -> Unit = { refresh() }
    private val REQ_PICK_AUDIO = 7101
    private val REQ_PICK_MUSIC_ROOT = 7102

    private val ui = android.os.Handler(android.os.Looper.getMainLooper())
    private val applyFilter = Runnable { refresh() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val root = inflater.inflate(R.layout.fragment_library, container, false)
        val ctx = inflater.context
        val lv = root.findViewById<ListView>(R.id.list)
        val ad = RowAdapter(ctx, rows)
        lv.adapter = ad
        list = lv
        adapter = ad
        rootView = root
        // v7.1.0: the Library title collapses as the list scrolls.
        AuroraUi.attachCollapsingTitle(lv, root.findViewById(R.id.library_title))

        ad.onRowClick = { row ->
            if (tabIndex == 0) {
                if (selected.isNotEmpty()) {
                    row.songId?.let { toggleSelect(it) }
                } else {
                    val song = visible.firstOrNull { it.id == row.songId }
                    if (song != null) {
                        Player.init(ctx)
                        Player.playManual(ctx, song, visible)
                    }
                }
            } else {
                SongListActivity.start(ctx, row.title, row.songIds, null)
            }
        }
        ad.onRowLongClick = { row, _ ->
            if (tabIndex == 0) {
                row.songId?.let { toggleSelect(it) }
            } else if (tabIndex == 3 && row.subtitle.startsWith("/")) {
                GlassDialog.Builder(ctx)
                    .setTitle("Hide this folder?")
                    .setMessage("${row.title}\n${row.subtitle}\n\nSongs in this folder will be hidden from the library. You can unhide it later in Settings → Hidden folders.")
                    .setPositiveButton("Hide folder") { _, _ ->
                        UserData.setFolderHidden(ctx, row.subtitle, true)
                        LibraryRepository.refresh(ctx)
                        ctx.toast("Folder hidden")
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            true
        }

        val tabViews = listOf(R.id.tab_songs, R.id.tab_albums, R.id.tab_artists, R.id.tab_folders)
        tabViews.forEachIndexed { i, id ->
            root.findViewById<View>(id).setOnClickListener { selectTab(i) }
        }

        root.findViewById<EditText>(R.id.search_input).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString().orEmpty()
                // Debounce: filtering a large library on every keystroke janks the list.
                ui.removeCallbacks(applyFilter)
                ui.postDelayed(applyFilter, 120L)
            }
        })

        root.findViewById<View>(R.id.btn_play_all).setOnClickListener {
            if (visible.isNotEmpty()) Player.playList(ctx, visible, 0, false)
        }
        root.findViewById<View>(R.id.btn_shuffle).setOnClickListener {
            if (visible.isNotEmpty()) Player.playList(ctx, visible, 0, true)
        }
        root.findViewById<View>(R.id.btn_play_selected).setOnClickListener {
            val songs = LibraryRepository.songsFor(selected.toList())
            if (songs.isNotEmpty()) Player.playList(ctx, songs, 0, false)
            clearSelection()
        }
        root.findViewById<View>(R.id.btn_clear_selection).setOnClickListener { clearSelection() }
        // v3.0.0: queue and playlist actions for the selected songs.
        root.findViewById<View>(R.id.btn_queue_selected).setOnClickListener {
            val ids = selected.toList()
            if (ids.isEmpty()) return@setOnClickListener
            val songs = LibraryRepository.songsFor(ids)
            if (songs.isEmpty()) return@setOnClickListener
            val opts = arrayOf("Play next", "Add to queue", "Add to playlist", "Add to favorites", "Unfav (block from autoplay)")
            GlassDialog.Builder(ctx)
                .setTitle("${songs.size} selected song" + (if (songs.size == 1) "" else "s"))
                .setItems(opts) { _, which ->
                    when (which) {
                        0 -> {
                            songs.reversed().forEach { Player.enqueueNext(ctx, it) }
                            ctx.toast("${songs.size} song(s) play next")
                        }
                        1 -> {
                            songs.forEach { Player.enqueueLast(ctx, it) }
                            ctx.toast("${songs.size} song(s) added to queue")
                        }
                        2 -> {
                            val lists = UserData.playlists(ctx)
                            val names = mutableListOf("+ New playlist")
                            names.addAll(lists.map { it.name })
                            GlassDialog.Builder(ctx)
                                .setTitle("Add ${songs.size} songs to playlist")
                                .setItems(names.toTypedArray()) { _, pick ->
                                    if (pick == 0) {
                                        showNewPlaylistDialog(ctx) { pl ->
                                            var n = 0
                                            songs.forEach { if (UserData.addToPlaylist(ctx, pl.id, it.id)) n++ }
                                            ctx.toast("Added $n song(s) to ${pl.name}")
                                        }
                                    } else {
                                        val pl = lists[pick - 1]
                                        var n = 0
                                        songs.forEach { if (UserData.addToPlaylist(ctx, pl.id, it.id)) n++ }
                                        ctx.toast("Added $n song(s) to ${pl.name}")
                                    }
                                }.show()
                        }
                        3 -> {
                            var n = 0
                            songs.forEach { if (!UserData.isFavorite(ctx, it.id)) { UserData.toggleFavorite(ctx, it.id); n++ } }
                            ctx.toast("$n song(s) added to favorites")
                        }
                        4 -> {
                            var n = 0
                            songs.forEach { if (!UserData.isUnfav(ctx, it.id)) { UserData.toggleUnfav(ctx, it.id); n++ } }
                            Player.onUnfavChanged()
                            ctx.toast("$n song(s) added to Unfav. They play only when you tap them.")
                        }
                    }
                }
                .setNegativeButton("Close", null)
                .show()
        }
        root.findViewById<View>(R.id.btn_sort).setOnClickListener {
            val ctx = context ?: return@setOnClickListener
            val names = arrayOf("Name (A to Z)", "Date added (new first)", "Duration (short first)", "Artist (A to Z)")
            val modes = arrayOf(UserData.SORT_NAME, UserData.SORT_DATE, UserData.SORT_DURATION, UserData.SORT_ARTIST)
            val current = modes.indexOf(UserData.sortMode(ctx)).coerceAtLeast(0)
            GlassDialog.Builder(ctx)
                .setTitle("Sort songs by")
                .setSingleChoiceItems(names, current) { dialog, which ->
                    UserData.setSortMode(ctx, modes[which])
                    dialog.dismiss()
                    refresh()
                }
                .show()
        }
        root.findViewById<View>(R.id.btn_rescan).setOnClickListener {
            val ctx = context ?: return@setOnClickListener
            if (!hasAudioPermission(ctx)) {
                ctx.toast("Audio permission is needed first")
            } else {
                LibraryRepository.refresh(ctx)
                ctx.toast("Scanning library…")
            }
        }
        root.findViewById<View>(R.id.btn_add_music).setOnClickListener { pickManyAudio() }
        root.findViewById<View>(R.id.btn_music_plus).setOnClickListener { chooseMusicPlusRoot() }
        activity?.let { ThemeManager.apply(it, root) }
        ClayMotion.install(root)
        return root
    }

    override fun onResume() {
        super.onResume()
        rootView?.let { activity?.let { a -> ThemeManager.apply(a, it) } }
        LibraryRepository.addListener(listener)
        refresh()
    }

    override fun onPause() {
        LibraryRepository.removeListener(listener)
        super.onPause()
    }

    override fun onDestroyView() {
        ui.removeCallbacks(applyFilter)
        rootView = null
        list = null
        adapter = null
        super.onDestroyView()
    }

    private fun pickManyAudio() {
        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(pick, REQ_PICK_AUDIO)
    }

    private fun chooseMusicPlusRoot() {
        val host = activity ?: return
        GlassDialog.Builder(host)
            .setTitle("Create Music+ folder")
            .setMessage("Choose your phone's Internal Storage (root) in the next screen. MUSIC PLAYER will create a Music+ folder there. You can then paste music files into it using your file manager.")
            .setPositiveButton("Continue") { _, _ ->
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(pick, REQ_PICK_MUSIC_ROOT)
            }
            .setNegativeButton("Cancel", null).show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val ctx = context ?: return
        if (resultCode != android.app.Activity.RESULT_OK || data == null) return
        if (requestCode == REQ_PICK_MUSIC_ROOT) {
            val tree = data.data ?: return
            try {
                ctx.contentResolver.takePersistableUriPermission(tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                val rootDoc = DocumentsContract.buildDocumentUriUsingTree(
                    tree, DocumentsContract.getTreeDocumentId(tree))
                val existing = DocumentsContract.createDocument(
                    ctx.contentResolver, rootDoc, "vnd.android.document/directory", "Music+")
                val prefs = ctx.getSharedPreferences("music_plus_storage", android.content.Context.MODE_PRIVATE)
                prefs.edit().putString("tree_uri", tree.toString()).apply()
                ctx.toast(if (existing != null) "Music+ folder ready. Paste songs there, then tap Rescan." else "Music+ access saved. If the folder already exists, use it in your file manager.")
            } catch (e: Exception) {
                ctx.toast("Could not create folder. Choose Internal Storage root and try again.")
            }
            return
        }
        if (requestCode == REQ_PICK_AUDIO) {
            val uris = LinkedHashSet<Uri>()
            data.data?.let { uris.add(it) }
            data.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris.add(it) } }
            if (uris.isEmpty()) return
            AppExecutors.bg {
                var added = 0
                var failed = 0
                uris.forEach { uri ->
                    try { if (copyIntoMusicPlus(ctx, uri)) added++ else failed++ }
                    catch (_: Exception) { failed++ } // harmless: one bad pick is skipped and reported
                }
                activity?.runOnUiThread {
                    if (activity?.isFinishing == true || activity?.isDestroyed == true) return@runOnUiThread
                    ctx.toast("Added $added music file(s) to Music+" + if (failed > 0) " • $failed skipped" else "")
                    LibraryRepository.refresh(ctx)
                }
            }
        }
    }

    private fun copyIntoMusicPlus(ctx: android.content.Context, source: Uri): Boolean {
        val resolver = ctx.contentResolver
        var name = "audio_${System.currentTimeMillis()}.mp3"
        var mime = resolver.getType(source) ?: "audio/mpeg"
        resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) name = c.getString(0)?.takeIf { it.isNotBlank() } ?: name
        }
        if (Build.VERSION.SDK_INT >= 29) {
            // Avoid importing the same display name into Music+ more than once.
            resolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?",
                arrayOf(name, "Music+/"), null
            )?.use { if (it.moveToFirst()) return false }
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "Music+/")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val dest = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            try {
                resolver.openInputStream(source).use { input ->
                    if (input == null) throw IllegalStateException("Cannot read selected file")
                    resolver.openOutputStream(dest, "w").use { output ->
                        if (output == null) throw IllegalStateException("Cannot write music file")
                        input.copyTo(output)
                    }
                }
                val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                resolver.update(dest, done, null, null)
                return true
            } catch (e: Exception) {
                resolver.delete(dest, null, null)
                throw e
            }
        } else {
            // Android 7-9: public storage needs the legacy write permission. When it is not
            // granted, fall back to the app's own external folder instead of failing silently.
            val canWritePublic = ctx.checkSelfPermission(
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            val legacyBase = if (canWritePublic) Environment.getExternalStorageDirectory()
            else ctx.getExternalFilesDir(null)
            if (legacyBase == null) return false
            val dir = File(legacyBase, "Music+")
            if (!dir.exists() && !dir.mkdirs()) return false
            val file = File(dir, name)
            if (file.exists()) return false
            resolver.openInputStream(source).use { input ->
                if (input == null) return false
                FileOutputStream(file).use { output -> input.copyTo(output) }
            }
            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(file.absolutePath), arrayOf(mime), null)
            return true
        }
    }

    private fun selectTab(index: Int) {
        tabIndex = index
        selected.clear()
        refresh()
    }

    private fun toggleSelect(songId: Long) {
        if (!selected.add(songId)) selected.remove(songId)
        adapter?.selected = selected.toSet()
        adapter?.notifyDataSetChanged()
        renderSelectionBar()
    }

    private fun clearSelection() {
        selected.clear()
        adapter?.selected = emptySet()
        adapter?.notifyDataSetChanged()
        renderSelectionBar()
    }

    private fun renderSelectionBar() {
        val root = rootView ?: return
        val show = tabIndex == 0 && selected.isNotEmpty()
        root.findViewById<View>(R.id.selection_bar).visibility = if (show) View.VISIBLE else View.GONE
        root.findViewById<TextView>(R.id.selection_count).text = "${selected.size} selected"
    }

    private fun refresh() {
        val root = rootView ?: return
        val all = LibraryRepository.songs
        val q = query.trim().lowercase()

        root.findViewById<View>(R.id.song_actions).visibility =
            if (tabIndex == 0) View.VISIBLE else View.GONE

        rows.clear()
        if (tabIndex == 0) {
            val filtered = all.filter {
                q.isEmpty() || it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) || it.album.lowercase().contains(q)
            }
            visible = LibraryRepository.applySort(filtered, UserData.sortMode(root.context))
            val ids = visible.map { it.id }
            rows.addAll(visible.map { songRow(it, ids) })
            val sortLabel = when (UserData.sortMode(root.context)) {
                UserData.SORT_DATE -> "Sort: Date"
                UserData.SORT_DURATION -> "Sort: Length"
                UserData.SORT_ARTIST -> "Sort: Artist"
                else -> "Sort: Name"
            }
            (root.findViewById<View>(R.id.btn_sort) as? android.widget.Button)?.text = sortLabel
        } else {
            val base = when (tabIndex) {
                1 -> LibraryRepository.albumGroups()
                2 -> LibraryRepository.artistGroups()
                else -> LibraryRepository.folderGroups()
            }
            base.filter { q.isEmpty() || it.title.lowercase().contains(q) }.forEach { g ->
                rows.add(
                    Row(
                        key = g.key,
                        title = g.title,
                        subtitle = g.subtitle,
                        trailing = "${g.songIds.size}",
                        art = g.artwork,
                        songIds = g.songIds
                    )
                )
            }
        }
        adapter?.selected = selected.toSet()
        adapter?.notifyDataSetChanged()

        val palette = ThemeManager.palette(root.context)
        val tabViews = listOf(R.id.tab_songs, R.id.tab_albums, R.id.tab_artists, R.id.tab_folders)
        tabViews.forEachIndexed { i, id ->
            val tv = root.findViewById<TextView>(id)
            tv.isSelected = i == tabIndex
            tv.setTextColor(if (i == tabIndex) palette.accent else palette.textSecondary)
            tv.alpha = if (i == tabIndex) 1f else 0.8f
        }

        val empty = root.findViewById<TextView>(R.id.empty_text)
        empty.text = if (all.isEmpty()) {
            "No songs found. Grant audio permission or add music to your phone."
        } else {
            "No results"
        }
        empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        root.findViewById<View>(R.id.empty_art)?.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        renderSelectionBar()
    }
}

/** Playlists: smart lists plus the user's own playlists. M3U import and export included. */
