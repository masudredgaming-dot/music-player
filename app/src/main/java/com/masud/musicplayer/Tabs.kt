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
class HomeTab : Fragment() {

    private var header: View? = null
    private var adapter: RowAdapter? = null
    private var heroPlaying: Boolean? = null
    private var whatsNewDismissed = false
    private val rows = mutableListOf<Row>()
    private val listener: () -> Unit = { refresh() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val root = inflater.inflate(R.layout.fragment_home, container, false)
        val list = root.findViewById<ListView>(R.id.list_home)
        val head = inflater.inflate(R.layout.home_header, list, false)
        list.addHeaderView(head, null, false)
        val ad = RowAdapter(inflater.context, rows)
        ad.onRowClick = { row -> playRow(row) }
        // Quick win: long-press a song on Home for options (favorite, queue, playlist, tags).
        ad.onRowLongClick = { row, _ ->
            val ctx = inflater.context
            row.songId?.let { id ->
                LibraryRepository.songById(id)?.let { showSongMenu(ctx, it) }
            }
            true
        }
        list.adapter = ad

        head.findViewById<View>(R.id.hero_play).setOnClickListener { togglePlayFromHero() }
        head.findViewById<View>(R.id.hero_card).setOnClickListener {
            if (Player.current != null) {
                context?.let { startActivity(Intent(it, NowPlayingActivity::class.java)) }
            } else {
                togglePlayFromHero()
            }
        }
        head.findViewById<View>(R.id.tile_all).setOnClickListener { select(R.id.nav_library) }
        head.findViewById<View>(R.id.tile_playlists).setOnClickListener { select(R.id.nav_playlist) }
        head.findViewById<View>(R.id.tile_favorites).setOnClickListener {
            val ctx = context ?: return@setOnClickListener
            SongListActivity.start(ctx, "Favorites", UserData.favorites(ctx), null)
        }
        head.findViewById<View>(R.id.tile_recent).setOnClickListener {
            val ctx = context ?: return@setOnClickListener
            SongListActivity.start(ctx, "Recently Played", UserData.recent(ctx), null)
        }
        head.findViewById<View>(R.id.tile_import).setOnClickListener {
            context?.let { DownloadActivity.open(it) }
        }
        // v3.0.0: Listening Stats card and the one-time What's new card.
        head.findViewById<View>(R.id.tile_stats).setOnClickListener {
            context?.let { startActivity(Intent(it, ListeningStatsActivity::class.java)) }
        }
        head.findViewById<View>(R.id.whats_new_close).setOnClickListener {
            val ctx = context ?: return@setOnClickListener
            UserData.markWhatsNewSeen(ctx, WhatsNew40.VERSION)
            whatsNewDismissed = true
            ClayMotion.hide(head.findViewById(R.id.whats_new_card))
        }
        // v4.0.0: Home search pill opens Global Search.
        head.findViewById<View>(R.id.home_search).setOnClickListener {
            context?.let { SearchActivity.open(it) }
        }
        head.findViewById<View>(R.id.continue_card).setOnClickListener {
            context?.let { startActivity(Intent(it, NowPlayingActivity::class.java)) }
        }

        // Hero artwork is a disc: clip it to a circle so the glow ring sits around it.
        val heroArt = head.findViewById<ImageView>(R.id.hero_artwork)
        heroArt.background = SphereDrawable.accent(ThemeManager.palette(inflater.context).accent)
        heroArt.clipToOutline = true
        heroArt.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }

        header = head
        adapter = ad
        activity?.let { ThemeManager.apply(it, root) }
        ClayMotion.install(root)
        // One short stagger for the hero block; rows animate themselves when first bound.
        ClayMotion.stagger(
            head.findViewById(R.id.home_search),
            head.findViewById(R.id.hero_card),
            head.findViewById(R.id.tile_all),
            head.findViewById(R.id.tile_recent)
        )
        return root
    }

    override fun onResume() {
        super.onResume()
        view?.let { activity?.let { a -> ThemeManager.apply(a, it) } }
        LibraryRepository.addListener(listener)
        Player.addListener(listener)
        refresh()
        // Gentle live float on the hero disc (light translation only).
        header?.findViewById<View>(R.id.hero_disc)?.let { ClayMotion.float(it, true) }
    }

    override fun onPause() {
        LibraryRepository.removeListener(listener)
        Player.removeListener(listener)
        header?.findViewById<View>(R.id.hero_disc)?.let { ClayMotion.float(it, false) }
        super.onPause()
    }

    override fun onDestroyView() {
        header = null
        adapter = null
        super.onDestroyView()
    }

    private fun select(id: Int) {
        (activity as? MainActivity)?.selectTab(id)
    }

    private fun playRow(row: Row?) {
        val ctx = context ?: return
        if (row == null) return
        val songId = row.songId ?: return
        val songs = LibraryRepository.songsFor(row.songIds)
        val song = songs.firstOrNull { it.id == songId } ?: return
        // Manual tap: a blocked song plays once, then allowed songs follow.
        Player.playManual(ctx, song, songs)
    }

    private fun togglePlayFromHero() {
        val ctx = context ?: return
        if (Player.current != null) {
            Player.toggle()
            return
        }
        val recent = LibraryRepository.songsFor(UserData.recent(ctx))
        val list = if (recent.isNotEmpty()) recent else LibraryRepository.songs
        Player.playList(ctx, list, 0, false)
    }

    private fun refresh() {
        val head = header ?: return
        val ctx = context ?: return
        val all = LibraryRepository.songs

        val recent = LibraryRepository.songsFor(UserData.recent(ctx)).take(8)
        val recentIds = recent.map { it.id }
        val added = all.sortedByDescending { it.dateAdded }.take(8)
        val addedIds = added.map { it.id }

        rows.clear()
        if (recent.isNotEmpty()) {
            rows.add(Row(key = "h:recent", title = "Recently Played"))
            rows.addAll(recent.map { songRow(it, recentIds) })
        }
        if (added.isNotEmpty()) {
            rows.add(Row(key = "h:added", title = "Recently Added"))
            rows.addAll(added.map { songRow(it, addedIds) })
        }
        adapter?.notifyDataSetChanged()

        head.findViewById<TextView>(R.id.count_all).text = "${all.size} songs"
        head.findViewById<TextView>(R.id.count_favorites).text = "${UserData.favorites(ctx).size} songs"
        head.findViewById<TextView>(R.id.count_recent).text = "${UserData.recent(ctx).size} songs"
        head.findViewById<TextView>(R.id.count_playlists).text = "${UserData.playlists(ctx).size} playlists"
        // v3.0.0 stats summary + one-time What's new card.
        val snap = StatsStore.snapshot(ctx)
        head.findViewById<TextView>(R.id.stats_summary).text =
            "${StatsMath.formatListening(snap.totalMs)} • ${snap.plays} plays • tap to open"
        // v4.0.0: greeting for the time of day (morning, afternoon, evening, night).
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val greet = when {
            hour < 5 -> "Good night"
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            hour < 21 -> "Good evening"
            else -> "Good night"
        }
        head.findViewById<TextView>(R.id.home_subtitle).text = "$greet • Feel the music"
        val newCard = head.findViewById<View>(R.id.whats_new_card)
        val showNew = !whatsNewDismissed && UserData.whatsNewSeen(ctx) != WhatsNew40.VERSION
        head.findViewById<TextView>(R.id.whats_new_text).text = WhatsNew40.numberedText()
        newCard.visibility = if (showNew) View.VISIBLE else View.GONE
        ClayMotion.setVisible(head.findViewById(R.id.empty_text), all.isEmpty())
        head.findViewById<View>(R.id.empty_art)?.visibility = if (all.isEmpty()) View.VISIBLE else View.GONE

        renderHero(head, ctx)
        renderContinue(head, ctx)
    }

    private fun renderContinue(head: View, ctx: android.content.Context) {
        val card = head.findViewById<View>(R.id.continue_card)
        val song = Player.current
        if (song == null) {
            if (card.visibility == View.VISIBLE) ClayMotion.hide(card)
            return
        }
        if (card.visibility != View.VISIBLE) ClayMotion.show(card)
        head.findViewById<TextView>(R.id.continue_title).text = song.uiTitle
        val artist = song.uiArtist
        head.findViewById<TextView>(R.id.continue_sub).text =
            "${formatTime(Player.position.toLong())} / ${formatTime(Player.duration.toLong())}" +
                (if (artist.isNotBlank()) " • $artist" else "")
        Artwork.load(ctx, song.artworkUri, head.findViewById(R.id.continue_art))
    }

    private fun renderHero(head: View, ctx: android.content.Context) {
        val title = head.findViewById<TextView>(R.id.hero_title)
        val artist = head.findViewById<TextView>(R.id.hero_artist)
        val art = head.findViewById<ImageView>(R.id.hero_artwork)
        val play = head.findViewById<ImageButton>(R.id.hero_play)
        val glow = head.findViewById<GlowRingView>(R.id.hero_glow)

        val song = Player.current
            ?: LibraryRepository.songsFor(UserData.recent(ctx)).firstOrNull()
            ?: LibraryRepository.songs.firstOrNull()

        if (song == null) {
            title.text = "No songs yet"
            artist.text = "Add music to your phone to start"
            artist.visibility = View.VISIBLE
            Artwork.load(ctx, null, art)
            play.isEnabled = false
            heroPlaying = null
            glow.setPlaying(false)
            return
        }
        play.isEnabled = true
        title.text = song.uiTitle
        artist.text = song.uiArtist
        artist.visibility = if (song.uiArtist.isBlank()) View.GONE else View.VISIBLE
        Artwork.load(ctx, song.artworkUri, art)
        val playing = Player.wantsPlay
        if (heroPlaying == null) {
            play.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        } else if (heroPlaying != playing) {
            ClayMotion.morphPlayIcon(play, playing, android.graphics.Color.WHITE)
        }
        heroPlaying = playing
        glow.setPlaying(Player.current != null && playing)
    }
}

/** Library: All Songs (with search and multi-select), Albums, Artists, Folders. */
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
                AlertDialog.Builder(ctx)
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
            AlertDialog.Builder(ctx)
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
                            AlertDialog.Builder(ctx)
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
            AlertDialog.Builder(ctx)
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
        AlertDialog.Builder(host)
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
            Thread {
                var added = 0
                var failed = 0
                uris.forEach { uri ->
                    try { if (copyIntoMusicPlus(ctx, uri)) added++ else failed++ }
                    catch (_: Exception) { failed++ }
                }
                activity?.runOnUiThread {
                    ctx.toast("Added $added music file(s) to Music+" + if (failed > 0) " • $failed skipped" else "")
                    LibraryRepository.refresh(ctx)
                }
            }.start()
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
        val uri = data.data!!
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
            Thread {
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
                    if (added > 0) ctx.toast("Imported $added songs into a new playlist")
                    else ctx.toast("No songs matched the M3U file")
                    refresh()
                }
            }.start()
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
                    iconRes = R.drawable.ic_playlist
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
class SettingsTab : Fragment() {

    private var rootView: View? = null
    private var sleepStateView: TextView? = null
    private val sleepHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val sleepTicker = object : Runnable {
        override fun run() {
            updateSleepLabel()
            sleepHandler.postDelayed(this, 1000L)
        }
    }

    private fun updateSleepLabel() {
        val tv = sleepStateView ?: return
        val ctx = tv.context ?: return
        val left = Player.sleepTimerRemainingMs()
        val mode = Player.sleepMode()
        tv.text = if (mode != SleepTimerMath.MODE_OFF) {
            "Active • ${SleepTimerMath.label(mode, left)} • volume fades out first"
        } else {
            "Off • tap for 10, 15, 30, 45, 60, 90 minutes, end of song or queue"
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val root = inflater.inflate(R.layout.fragment_settings, container, false)
        val ctx = inflater.context
        rootView = root

        root.findViewById<TextView>(R.id.library_summary).text =
            "${LibraryRepository.songs.size} songs in your library"

        // v2.5: the Bengali Feature Guide sits at the very top of Settings.
        root.findViewById<View>(R.id.row_guide).setOnClickListener {
            GuideActivity.start(ctx)
        }

        // v4.0.0: Auto DJ switch and Cache cleaner.
        val autoDjSwitch = root.findViewById<ToggleSwitchView>(R.id.row_auto_dj_switch)
        val autoDjState = root.findViewById<TextView>(R.id.row_auto_dj_state)
        fun renderAutoDj() {
            val on = UserData.autoDj(ctx)
            autoDjSwitch.setChecked(on)
            autoDjState.text = if (on) "On • adds similar songs when the queue ends" else "Off • the queue stops at the end"
        }
        renderAutoDj()
        root.findViewById<View>(R.id.row_auto_dj).setOnClickListener {
            val on = !UserData.autoDj(ctx)
            UserData.setOptBool(ctx, UserData.OPT_AUTO_DJ, on)
            renderAutoDj()
            ClayMotion.pulse(root.findViewById(R.id.row_auto_dj))
            ctx.toast(if (on) "Auto DJ on: similar songs play when the queue ends" else "Auto DJ off")
        }
        val cacheState = root.findViewById<TextView>(R.id.row_cache_state)
        val cacheDirs = { listOfNotNull(ctx.cacheDir, ctx.externalCacheDir, ctx.codeCacheDir) }
        fun cacheBytes(): Long = cacheDirs().fold(0L) { acc, dir -> acc + dirSize(dir) }
        fun renderCache() {
            val n = cacheBytes()
            cacheState.text = if (n <= 0L) "Empty • nothing to clear" else "${StorageMath.formatBytes(n)} • tap to clear"
        }
        renderCache()
        root.findViewById<View>(R.id.row_cache).setOnClickListener {
            val before = cacheBytes()
            cacheDirs().forEach { dir -> clearDirContents(dir) }
            val freed = (before - cacheBytes()).coerceAtLeast(0L)
            renderCache()
            ClayMotion.pulse(root.findViewById(R.id.row_cache))
            ctx.toast(if (freed > 0L) "Cleared ${StorageMath.formatBytes(freed)} of cache" else "Cache is already empty")
        }

        val appearance = root.findViewById<TextView>(R.id.row_theme_state)
        val themeSwitch = root.findViewById<ToggleSwitchView>(R.id.row_theme_switch)
        fun renderAppearance() {
            val dark = ThemeManager.isDark(ctx)
            appearance.text = if (dark) {
                "Dark clay • Active  |  Tap for Light clay"
            } else {
                "Light clay • Active  |  Tap for Dark clay"
            }
            themeSwitch.setChecked(dark)
        }
        renderAppearance()
        root.findViewById<View>(R.id.row_theme).setOnClickListener {
            val dark = !ThemeManager.isDark(ctx)
            ThemeManager.setDark(ctx, dark)
            activity?.let { ThemeManager.apply(it, it.window.decorView) }
            activity?.let { ThemeManager.apply(it, root) } ?: return@setOnClickListener
            renderAppearance()
            ClayMotion.animateIn(root, offsetDp = 0f, duration = 160L)
        }

        val sleepState = root.findViewById<TextView>(R.id.row_sleep_state)
        sleepStateView = sleepState
        fun renderSleep() { updateSleepLabel() }
        renderSleep()
        if (Player.hasSleepTimer()) {
            sleepHandler.removeCallbacks(sleepTicker)
            sleepHandler.post(sleepTicker)
        }
        root.findViewById<View>(R.id.row_sleep_timer).setOnClickListener {
            showSleepTimer(ctx) {
                renderSleep()
                sleepHandler.removeCallbacks(sleepTicker)
                if (Player.hasSleepTimer()) sleepHandler.post(sleepTicker)
            }
        }
        root.findViewById<View>(R.id.row_design).setOnClickListener {
            startActivity(Intent(ctx, DesignStudioActivity::class.java))
        }
        root.findViewById<View>(R.id.row_sound).setOnClickListener {
            startActivity(Intent(ctx, AudioTuneActivity::class.java))
        }

        val unfavState = root.findViewById<TextView>(R.id.row_unfav_state)
        fun renderUnfav() {
            val n = UserData.unfavIds(ctx).size
            unfavState.text = if (n == 0) "Songs that only play when you tap them"
            else "$n songs blocked from autoplay"
        }
        renderUnfav()
        root.findViewById<View>(R.id.row_unfav).setOnClickListener {
            startActivity(Intent(ctx, UnfavActivity::class.java))
        }

        val hiddenState = root.findViewById<TextView>(R.id.row_hidden_state)
        fun renderHidden() {
            val n = UserData.hiddenFolders(ctx).size
            hiddenState.text = if (n == 0) "Hide chosen folders from the library"
            else "$n folder(s) hidden • tap to manage"
        }
        renderHidden()
        root.findViewById<View>(R.id.row_hidden_folders).setOnClickListener {
            val hidden = UserData.hiddenFolders(ctx).toList()
            if (hidden.isEmpty()) {
                ctx.toast("No hidden folders. Long-press a folder in Library → Folders to hide it.")
            } else {
                AlertDialog.Builder(ctx)
                    .setTitle("Hidden folders")
                    .setItems(hidden.map { it.substringAfterLast('/').ifEmpty { it } }.toTypedArray()) { _, which ->
                        UserData.setFolderHidden(ctx, hidden[which], false)
                        LibraryRepository.refresh(ctx)
                        renderHidden()
                        ctx.toast("Folder is visible again")
                    }
                    .setNeutralButton("Close", null)
                    .show()
            }
        }

        root.findViewById<View>(R.id.row_duplicates).setOnClickListener {
            val groups = LibraryRepository.duplicateGroups()
            if (groups.isEmpty()) {
                ctx.toast("No duplicate songs found")
            } else {
                val labels = groups.map { g ->
                    "${g.title} — ${g.artist} (${g.songs.size} copies)"
                }.toTypedArray()
                AlertDialog.Builder(ctx)
                    .setTitle("Duplicate songs (${groups.size})")
                    .setItems(labels) { _, which ->
                        val g = groups[which]
                        val details = g.songs.map { s ->
                            "${s.title}\n${s.folderName} • ${formatTime(s.durationMs)}"
                        }.toTypedArray()
                        AlertDialog.Builder(ctx)
                            .setTitle("Tap a copy to play it once")
                            .setItems(details) { _, idx ->
                                val song = g.songs[idx]
                                Player.playManual(ctx, song, LibraryRepository.songs)
                            }
                            .setPositiveButton("Close", null)
                            .show()
                    }
                    .setNegativeButton("Close", null)
                    .show()
            }
        }

        val dynState = root.findViewById<TextView>(R.id.row_dynamic_state)
        val dynSwitch = root.findViewById<ToggleSwitchView>(R.id.row_dynamic_switch)
        fun renderDynamic() {
            val on = UserData.optBool(ctx, UserData.OPT_DYNAMIC_ACCENT, true)
            dynSwitch.setChecked(on)
            dynState.text = if (on) {
                "On • accent glow follows the album cover"
            } else "Off • uses your theme preset accent"
        }
        renderDynamic()
        root.findViewById<View>(R.id.row_dynamic_accent).setOnClickListener {
            val on = !UserData.optBool(ctx, UserData.OPT_DYNAMIC_ACCENT, true)
            UserData.setOptBool(ctx, UserData.OPT_DYNAMIC_ACCENT, on)
            if (!on) ThemeManager.setAlbumAccent(null)
            DynamicAccent.refresh(ctx)
            renderDynamic()
            activity?.let {
                ThemeManager.apply(it, it.window.decorView)
                ThemeManager.apply(it, root)
            }
            ctx.toast(if (on) "Accent glow now follows the album cover" else "Accent from your theme preset")
        }

        // ---- v2.4: theme presets ----
        val presetState = root.findViewById<TextView>(R.id.row_preset_state)
        val presetBadge = root.findViewById<TextView>(R.id.row_preset_badge)
        fun styleBadge() {
            val p = ThemeManager.palette(ctx)
            presetBadge.background = ThemeManager.clayChipDrawable(ctx, true)
            presetBadge.setTextColor(android.graphics.Color.WHITE)
        }
        fun renderPreset() {
            val d = DesignStore.get(ctx, ThemeManager.isDark(ctx))
            val preset = ThemePresets.find(d.preset)
            presetBadge.text = preset.label
            presetState.text = preset.blurb + " • tap to change"
            styleBadge()
        }
        renderPreset()
        root.findViewById<View>(R.id.row_theme_presets).setOnClickListener {
            val host = activity ?: return@setOnClickListener
            val current = DesignStore.get(ctx, ThemeManager.isDark(ctx)).preset
            val labels = ThemePresets.all.map { "${it.label}\n${it.blurb}" }.toTypedArray()
            val checked = ThemePresets.all.indexOfFirst { it.id == current }
            AlertDialog.Builder(ctx)
                .setTitle("Theme preset")
                .setSingleChoiceItems(labels, checked) { dialog, which ->
                    val chosen = ThemePresets.all[which]
                    DesignStore.applyPreset(ctx, chosen.id)
                    // A fixed preset accent replaces the old cover accent until the next song.
                    ThemeManager.setAlbumAccent(null)
                    ThemeManager.apply(host, host.window.decorView)
                    ThemeManager.apply(host, root)
                    DynamicAccent.refresh(ctx)
                    renderPreset()
                    ClayMotion.pulse(root.findViewById(R.id.row_theme_presets))
                    ctx.toast(chosen.label + " theme applied")
                    try { dialog.dismiss() } catch (_: Throwable) {}
                }
                .setNegativeButton("Close", null)
                .show()
        }

        // ---- v2.4: Low power effects ----
        val lpSwitch = root.findViewById<ToggleSwitchView>(R.id.row_low_power_switch)
        val lpState = root.findViewById<TextView>(R.id.row_low_power_state)
        fun styleSwitch(view: ToggleSwitchView, on: Boolean) {
            // v2.5: one smooth animated switch for every setting.
            view.setChecked(on)
        }
        fun renderLowPower() {
            val on = UserData.lowPower(ctx)
            styleSwitch(lpSwitch, on)
            lpState.text = if (on) {
                "On • static background, no ring spin, no visualizer, lighter motion"
            } else {
                "Off • all effects, colours and motion are on"
            }
        }
        renderLowPower()
        root.findViewById<View>(R.id.row_low_power).setOnClickListener {
            val host = activity
            val on = !UserData.lowPower(ctx)
            UserData.setOptBool(ctx, UserData.OPT_LOW_POWER, on)
            UserData.refreshLowPower(ctx)
            VisualizerBus.refresh(ctx)
            host?.let {
                ThemeManager.apply(it, it.window.decorView)
                ThemeManager.apply(it, root)
                it.findViewById<GlowRingView>(R.id.mini_glow)?.setPlaying(Player.current != null && Player.wantsPlay && !on)
                it.findViewById<EqBarsView>(R.id.mini_eq)?.setPlaying(Player.current != null && Player.wantsPlay && !on)
                it.findViewById<View>(R.id.mini)?.let { mini -> ClayMotion.pulse(mini) }
            }
            renderLowPower()
            ClayMotion.pulse(root.findViewById(R.id.row_low_power))
            ctx.toast(if (on) "Low power effects on" else "Low power effects off")
        }

        // ---- v2.4: Haptic feedback ----
        val hapSwitch = root.findViewById<ToggleSwitchView>(R.id.row_haptics_switch)
        val hapState = root.findViewById<TextView>(R.id.row_haptics_state)
        fun renderHaptics() {
            val on = UserData.haptics(ctx)
            styleSwitch(hapSwitch, on)
            hapState.text = if (on) "On • small tick when you tap buttons and cards" else "Off • no vibration on taps"
        }
        renderHaptics()
        root.findViewById<View>(R.id.row_haptics).setOnClickListener {
            val on = !UserData.haptics(ctx)
            UserData.setOptBool(ctx, UserData.OPT_HAPTICS, on)
            renderHaptics()
            if (on) {
                try {
                    root.findViewById<View>(R.id.row_haptics)
                        .performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                } catch (_: Throwable) {
                }
            }
            ClayMotion.pulse(root.findViewById(R.id.row_haptics))
            ctx.toast(if (on) "Haptic feedback on" else "Haptic feedback off")
        }

        val crossState = root.findViewById<TextView>(R.id.row_crossfade_state)
        val gaplessState = root.findViewById<TextView>(R.id.row_gapless_state)
        val crossSwitch = root.findViewById<ToggleSwitchView>(R.id.row_crossfade_switch)
        val gaplessSwitch = root.findViewById<ToggleSwitchView>(R.id.row_gapless_switch)
        fun renderPlaybackOpts() {
            val cf = UserData.optBool(ctx, UserData.OPT_CROSSFADE, true)
            val gp = UserData.optBool(ctx, UserData.OPT_GAPLESS, false)
            crossSwitch.setChecked(cf)
            gaplessSwitch.setChecked(gp)
            crossState.text = if (cf) "On • short overlap fade between songs" else "Off"
            gaplessState.text = if (gp) "On • album tracks change without a gap" else "Off"
        }
        renderPlaybackOpts()
        root.findViewById<View>(R.id.row_crossfade).setOnClickListener {
            val on = !UserData.optBool(ctx, UserData.OPT_CROSSFADE, true)
            UserData.setOptBool(ctx, UserData.OPT_CROSSFADE, on)
            if (on) UserData.setOptBool(ctx, UserData.OPT_GAPLESS, false)
            renderPlaybackOpts()
            ctx.toast(if (on) "Crossfade on" else "Crossfade off")
        }
        root.findViewById<View>(R.id.row_gapless).setOnClickListener {
            val on = !UserData.optBool(ctx, UserData.OPT_GAPLESS, false)
            UserData.setOptBool(ctx, UserData.OPT_GAPLESS, on)
            if (on) UserData.setOptBool(ctx, UserData.OPT_CROSSFADE, false)
            renderPlaybackOpts()
            ctx.toast(if (on) "Gapless on (crossfade turned off)" else "Gapless off")
        }

        root.findViewById<View>(R.id.row_backup).setOnClickListener {
            try {
                val create = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                    putExtra(Intent.EXTRA_TITLE, "musicplayer-backup.json")
                }
                startActivityForResult(create, REQ_BACKUP)
            } catch (t: Throwable) {
                CrashLog.handled(ctx, t, "backup picker")
                ctx.toast("No file picker is available")
            }
        }
        root.findViewById<View>(R.id.row_restore).setOnClickListener {
            try {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(pick, REQ_RESTORE)
            } catch (t: Throwable) {
                CrashLog.handled(ctx, t, "restore picker")
                ctx.toast("No file picker is available")
            }
        }

        root.findViewById<View>(R.id.row_rescan).setOnClickListener {
            if (!hasAudioPermission(ctx)) {
                ctx.toast("Audio permission is needed first")
            } else {
                LibraryRepository.refresh(ctx)
                ctx.toast("Scanning library...")
            }
        }
        root.findViewById<View>(R.id.row_download).setOnClickListener {
            DownloadActivity.open(ctx)
        }
        val updateState = root.findViewById<TextView>(R.id.row_update_state)
        fun renderUpdateRow() {
            val current = UpdateChecker.installedVersion(ctx)
            updateState.text = "আপনার ফোনে v$current • সব আপডেট, APK ও নোট দেখতে ট্যাপ করো"
        }
        renderUpdateRow()
        root.findViewById<View>(R.id.row_update).setOnClickListener {
            startActivity(Intent(ctx, UpdateCenterActivity::class.java))
        }

        val ringState = root.findViewById<TextView>(R.id.row_ring_state)
        val ringSwitch = root.findViewById<ToggleSwitchView>(R.id.row_ring_switch)
        fun renderRingState() {
            val on = UserData.optBool(ctx, UserData.OPT_RING_MOTION, true)
            ringSwitch.setChecked(on)
            ringState.text = if (on) "On • colour ring spins while music plays" else "Off • ring is hidden"
        }
        renderRingState()
        root.findViewById<View>(R.id.row_ring_motion).setOnClickListener {
            val on = !UserData.optBool(ctx, UserData.OPT_RING_MOTION, true)
            UserData.setOptBool(ctx, UserData.OPT_RING_MOTION, on)
            renderRingState()
            val host = activity
            host?.findViewById<GlowRingView>(R.id.mini_glow)?.setPlaying(Player.current != null && Player.wantsPlay)
            val p = ThemeManager.palette(ctx)
            ctx.toast(if (on) "Glow ring motion on" else "Glow ring motion off")
            ClayMotion.pulse(root.findViewById(R.id.row_ring_motion))
        }
        // ---- v3.0.0: stats, resume memory, animations switch, downloads folder ----
        root.findViewById<View>(R.id.row_stats).setOnClickListener {
            startActivity(Intent(ctx, ListeningStatsActivity::class.java))
        }
        val resumeSwitch = root.findViewById<ToggleSwitchView>(R.id.row_resume_switch)
        val resumeState = root.findViewById<TextView>(R.id.row_resume_state)
        fun renderResume() {
            val on = UserData.resumeLongTracks(ctx)
            styleSwitch(resumeSwitch, on)
            resumeState.text = if (on) {
                "On • songs of 10 minutes or more continue where you stopped"
            } else {
                "Off • every song starts from the beginning"
            }
        }
        renderResume()
        root.findViewById<View>(R.id.row_resume).setOnClickListener {
            val on = !UserData.resumeLongTracks(ctx)
            UserData.setOptBool(ctx, UserData.OPT_RESUME, on)
            renderResume()
            ClayMotion.pulse(root.findViewById(R.id.row_resume))
            ctx.toast(if (on) "Resume memory on for long tracks" else "Resume memory off")
        }

        val animSwitch = root.findViewById<ToggleSwitchView>(R.id.row_animations_switch)
        val animState = root.findViewById<TextView>(R.id.row_animations_state)
        fun renderAnimations() {
            val on = UserData.animations(ctx)
            styleSwitch(animSwitch, on)
            animState.text = if (on) {
                "On • smooth motion, rings and Now Playing effects"
            } else {
                "Off • everything stays still and still looks good"
            }
        }
        renderAnimations()
        root.findViewById<View>(R.id.row_animations).setOnClickListener {
            val host = activity
            val on = !UserData.animations(ctx)
            UserData.setOptBool(ctx, UserData.OPT_ANIMATIONS, on)
            UserData.refreshEffects(ctx)
            host?.let {
                ThemeManager.apply(it, it.window.decorView)
                ThemeManager.apply(it, root)
            }
            renderAnimations()
            ClayMotion.pulse(root.findViewById(R.id.row_animations))
            ctx.toast(if (on) "Animations on" else "Animations off • static look")
        }

        val folderState = root.findViewById<TextView>(R.id.row_downloads_folder_state)
        fun renderFolder() {
            folderState.text = "${UserData.downloadsFolder(ctx)} • tap to choose or rename the folder for new downloads"
        }
        renderFolder()
        root.findViewById<View>(R.id.row_downloads_folder).setOnClickListener {
            val input = EditText(ctx).apply {
                setText(UserData.downloadsFolder(ctx))
                setSingleLine()
                hint = "Folder name, for example Music+"
            }
            val pad = (16 * ctx.resources.displayMetrics.density).toInt()
            input.setPadding(pad, pad, pad, pad)
            AlertDialog.Builder(ctx)
                .setTitle("Downloads folder")
                .setMessage("New downloads are saved in this folder on your phone. You can use a name like Music+ or Music/MySongs. Existing files stay where they are.")
                .setView(input)
                .setPositiveButton("Save") { _, _ ->
                    val folder = UserData.sanitizeFolder(input.text.toString())
                    UserData.setDownloadsFolder(ctx, folder)
                    renderFolder()
                    ctx.toast("New downloads go to $folder")
                }
                .setNeutralButton("Reset to Music+") { _, _ ->
                    UserData.setDownloadsFolder(ctx, UserData.DEFAULT_DOWNLOAD_FOLDER)
                    renderFolder()
                    ctx.toast("New downloads go to Music+")
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        root.findViewById<View>(R.id.row_permissions).setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
            )
        }
        root.findViewById<View>(R.id.row_about).setOnClickListener {
            val version = try {
                ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "3.0.0"
            } catch (e: Exception) {
                "3.0.0"
            }
            AlertDialog.Builder(ctx)
                .setTitle("MUSIC PLAYER")
                .setMessage("Version $version\nDeveloped by MASUD STUDIO BUILDER\n\nColour-rich clay music player with live audio visualizer, 8 theme presets, cover-colour glow, built-in audio downloader (YouTube, Facebook and more), Design Studio, real sound bar, Unfav list, widgets and Android Auto browsing.\n\nNew in v3.0.0: new app icon, Listening Stats, resume memory for long tracks, A-B repeat, launcher shortcuts, global search, batch downloads, sleep timer upgrades, 8 themes, Animations switch, downloads folder setting, the নতুন কী card and a big bug and error sweep.")
                .setPositiveButton("OK", null)
                .show()
        }
        activity?.let { ThemeManager.apply(it, root) }
        ClayMotion.install(root)
        return root
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val ctx = context ?: return
        if (resultCode != android.app.Activity.RESULT_OK || data?.data == null) return
        val uri = data.data!!
        when (requestCode) {
            REQ_BACKUP -> {
                val ok = BackupManager.export(ctx, uri)
                ctx.toast(if (ok) "Backup saved" else "Could not save the backup")
            }
            REQ_RESTORE -> {
                val ok = BackupManager.import(ctx, uri)
                ctx.toast(if (ok) "Backup restored" else "Could not restore that file")
                if (ok) {
                    DynamicAccent.refresh(ctx)
                    activity?.let {
                        ThemeManager.apply(it, it.window.decorView)
                        ThemeManager.apply(it, view ?: it.window.decorView)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Design changes made in the studio show up as soon as this tab is shown again.
        view?.let { activity?.let { a -> ThemeManager.apply(a, it) } }
        updateSleepLabel()
        // Refresh the installed version text (for example after returning from an update).
        view?.findViewById<TextView>(R.id.row_update_state)?.let {
            val current = UpdateChecker.installedVersion(ctxSafe())
            it.text = "আপনার ফোনে v$current • সব আপডেট, APK ও নোট দেখতে ট্যাপ করো"
        }
        // Returning from the "Install unknown apps" page: continue the waiting install.
        activity?.let { a ->
            UpdateChecker.resumePendingInstall(a)?.let { outcome ->
                if (!a.isFinishing) ctxSafe().toast(UpdateChecker.outcomeMessage(outcome))
            }
        }
        sleepHandler.removeCallbacks(sleepTicker)
        if (Player.hasSleepTimer()) sleepHandler.post(sleepTicker)
    }

    private fun ctxSafe(): Context = context ?: activity?.applicationContext
        ?: throw IllegalStateException("Settings tab has no context")

    override fun onPause() {
        sleepHandler.removeCallbacks(sleepTicker)
        super.onPause()
    }

    override fun onDestroyView() {
        sleepHandler.removeCallbacks(sleepTicker)
        sleepStateView = null
        super.onDestroyView()
    }

    private fun showSleepTimer(ctx: android.content.Context, onChanged: () -> Unit) {
        // v3.0.0: 10/15/30/45/60/90 minutes, end of current song, end of queue, custom.
        val presets = SleepTimerMath.presets
        val choices = Array(presets.size + 4) { i ->
            when {
                i < presets.size -> "${presets[i]} minutes"
                i == presets.size -> "End of current song"
                i == presets.size + 1 -> "End of queue"
                i == presets.size + 2 -> "Custom…"
                else -> "Turn off timer"
            }
        }
        AlertDialog.Builder(ctx).setTitle("Sleep timer")
            .setItems(choices) { _, which ->
                when {
                    which < presets.size -> {
                        Player.setSleepTimer(presets[which])
                        ctx.toast("Sleep timer set for ${presets[which]} minutes. Volume fades out first.")
                    }
                    which == presets.size -> {
                        Player.setSleepEndOfSong()
                        ctx.toast("Music stops at the end of this song. Volume fades out first.")
                    }
                    which == presets.size + 1 -> {
                        Player.setSleepEndOfQueue()
                        ctx.toast("Music stops at the end of the queue. Volume fades out first.")
                    }
                    which == presets.size + 2 -> {
                        val input = EditText(ctx).apply {
                            hint = "Minutes (1–1440)"
                            inputType = android.text.InputType.TYPE_CLASS_NUMBER
                        }
                        AlertDialog.Builder(ctx).setTitle("Custom sleep timer").setView(input)
                            .setPositiveButton("Start") { _, _ ->
                                val minutes = input.text.toString().toIntOrNull()
                                if (minutes == null || minutes !in 1..1440) {
                                    ctx.toast("Enter 1 to 1440 minutes")
                                } else {
                                    Player.setSleepTimer(minutes)
                                    ctx.toast("Sleep timer set for $minutes minutes")
                                }
                                onChanged()
                            }.setNegativeButton("Cancel", null).show()
                    }
                    else -> { Player.cancelSleepTimer(); ctx.toast("Sleep timer turned off") }
                }
                onChanged()
            }.show()
    }

    companion object {
        private const val REQ_BACKUP = 8401
        private const val REQ_RESTORE = 8402
    }
}
