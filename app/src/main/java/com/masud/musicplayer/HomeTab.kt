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
            context?.let { c ->
                val act = activity
                if (act != null) MotionEngine.startPush(act, Intent(c, ListeningStatsActivity::class.java))
                else startActivity(Intent(c, ListeningStatsActivity::class.java))
            }
        }
        head.findViewById<View>(R.id.whats_new_close).setOnClickListener {
            val ctx = context ?: return@setOnClickListener
            UserData.markWhatsNewSeen(ctx, WhatsNew72.VERSION)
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
        // v5.0.0: collapsing Home title (34 sp to 17 sp) while the list scrolls.
        MotionEngine.attachCollapsingTitle(list, head.findViewById(R.id.home_title))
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
        val showNew = !whatsNewDismissed && UserData.whatsNewSeen(ctx) != WhatsNew72.VERSION
        head.findViewById<TextView>(R.id.whats_new_text).text =
            if (Lang.isBangla(ctx)) WhatsNew72.numberedTextBn() else WhatsNew72.numberedText()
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
