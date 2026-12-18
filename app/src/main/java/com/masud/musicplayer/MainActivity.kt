package com.masud.musicplayer

import android.app.Activity
import android.app.AlertDialog
import android.app.Fragment
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView

class MainActivity : Activity() {

    companion object {
        private const val REQ_AUDIO = 101
        private const val REQ_NOTIF = 102
        const val EXTRA_TAB = "open_tab"
        const val TAB_HOME = 0
        const val TAB_LIBRARY = 1
        const val TAB_PLAYLIST = 2
        const val TAB_SETTINGS = 3
        private val TABS = listOf(R.id.nav_home, R.id.nav_library, R.id.nav_playlist, R.id.nav_settings)
    }

    private var currentTab = -1
    private lateinit var aurora: AuroraView
    private val stateListener: () -> Unit = { renderMini() }
    private var updateInfo: UpdateInfo? = null
    private var updateBusy = false
    private var updateDismissed = false
    private var updateShown = false
    private var navPillReady = false
    private var miniAccent = 0
    private var miniRenderedPlaying: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        ThemeManager.apply(this)
        aurora = findViewById(R.id.main_aurora)
        aurora.refresh()

        TABS.forEach { id -> findViewById<View>(id).setOnClickListener { selectTab(id) } }
        // Mini player artwork is a small disc so the glow ring fits around it.
        val miniArt = findViewById<ImageView>(R.id.mini_artwork)
        miniArt.clipToOutline = true
        miniArt.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }
        // Small glossy sphere face behind the mini artwork disc.
        miniArt.background = SphereDrawable.accent(ThemeManager.palette(this).accent)
        findViewById<View>(R.id.mini).setOnClickListener { openNowPlaying() }
        setupUpdateBanner()
        findViewById<ImageButton>(R.id.mini_play_pause).setOnClickListener { Player.toggle() }
        // Live sound bar above the mini player: opens the bottom sound sheet.
        findViewById<View>(R.id.audio_bar).setOnClickListener {
            startActivity(Intent(this, SoundSheetActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.sheet_in, R.anim.sheet_stay)
        }
        findViewById<View>(R.id.audio_bar_toggle).setOnClickListener {
            AudioFx.init(this)
            AudioFx.setEqOn(!AudioFx.eqOn)
            renderAudioBar()
        }
        ClayMotion.install(window.decorView)

        Player.init(this)
        AudioFx.init(this)
        if (savedInstanceState == null) {
            val requested = intent?.getIntExtra(EXTRA_TAB, -1) ?: -1
            selectTab(tabId(requested))
            intent?.removeExtra(EXTRA_TAB)
        }

        if (hasAudioPermission(this)) {
            LibraryRepository.startWatching(this)
            LibraryRepository.refresh(this)
            requestNotificationPermission()
        } else {
            requestPermissions(arrayOf(audioPermission()), REQ_AUDIO)
        }
        handleIncomingShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShare(intent)
        // v2.5: the Bengali guide can jump straight to a real tab (Library, Playlist, Home, Settings).
        val requested = intent.getIntExtra(EXTRA_TAB, -1)
        if (requested >= 0) {
            intent.removeExtra(EXTRA_TAB)
            selectTab(tabId(requested))
        }
    }

    private fun tabId(tab: Int): Int = when (tab) {
        TAB_LIBRARY -> R.id.nav_library
        TAB_PLAYLIST -> R.id.nav_playlist
        TAB_SETTINGS -> R.id.nav_settings
        else -> R.id.nav_home
    }

    private fun handleIncomingShare(source: Intent?) {
        if (source?.action != Intent.ACTION_SEND) return
        val sharedText = source.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?: source.getStringExtra(Intent.EXTRA_SUBJECT)
        val sharedUri = try { source.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) } catch (_: Exception) { null }
        val open = Intent(this, DownloadActivity::class.java)
        if (!sharedText.isNullOrBlank()) open.putExtra(DownloadActivity.EXTRA_SHARED_TEXT, sharedText)
            else if (sharedUri != null) open.putExtra(DownloadActivity.EXTRA_SHARED_TEXT, sharedUri.toString())
        open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivity(open)
        source.action = null
    }

    override fun onStart() {
        super.onStart()
        aurora.setActive(true)
        aurora.refresh()
        Player.addListener(stateListener)
        AudioFx.addListener(stateListener)
        renderMini()
        miniTicker.removeCallbacks(miniTick)
        miniTicker.post(miniTick)
    }

    override fun onStop() {
        Player.removeListener(stateListener)
        AudioFx.removeListener(stateListener)
        miniTicker.removeCallbacks(miniTick)
        aurora.setActive(false)
        super.onStop()
    }

    // Light ticker for the smooth mini player progress bar (only while the screen is open).
    private val miniTicker = android.os.Handler(android.os.Looper.getMainLooper())
    private val miniTick = object : Runnable {
        override fun run() {
            updateMiniProgress()
            miniTicker.postDelayed(this, 450L)
        }
    }

    /** v2.4: the mini card lifts and expands into Now Playing with a smooth hand-off. */
    private fun openNowPlaying() {
        val mini = findViewById<View>(R.id.mini)
        val start = Runnable {
            startActivity(Intent(this, NowPlayingActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.clay_enter, R.anim.clay_exit)
        }
        if (mini == null || UserData.lowPower(this)) {
            start.run()
            return
        }
        mini.animate().cancel()
        mini.animate().scaleX(1.035f).scaleY(1.035f).translationY(-resources.displayMetrics.density * 8f)
            .alpha(0.86f).setDuration(110L).setInterpolator(android.view.animation.DecelerateInterpolator())
            .withEndAction {
                start.run()
                mini.animate().scaleX(1f).scaleY(1f).translationY(0f).alpha(1f).setDuration(180L).start()
            }.start()
    }

    private fun updateMiniProgress() {
        val bar = findViewById<View>(R.id.mini_progress)
        if (bar == null) return
        val dur = Player.duration
        if (Player.current == null || dur <= 0) {
            bar.visibility = View.INVISIBLE
            return
        }
        bar.visibility = View.VISIBLE
        val target = (Player.position.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        val w = (bar.parent as? View)?.width ?: 0
        if (w > 0) {
            val lp = bar.layoutParams
            if (lp.width != (w * target).toInt().coerceAtLeast(1)) {
                lp.width = (w * target).toInt().coerceAtLeast(1)
                bar.layoutParams = lp
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Re-apply the saved design so a Design Studio change shows here immediately.
        ThemeManager.apply(this)
        aurora.refresh()
        if (hasAudioPermission(this)) {
            // Cheap policy: only a stale library is re-scanned, so a normal resume does not
            // run a full MediaStore query every single time.
            LibraryRepository.refreshIfStale(this)
        }
        renderMini()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_AUDIO) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                LibraryRepository.startWatching(this)
                LibraryRepository.refresh(this)
            } else {
                showPermissionDialog()
            }
            requestNotificationPermission()
        }
    }

    /** Called by tabs to switch sections. */
    fun selectTab(itemId: Int) {
        highlight(itemId)
        if (itemId == currentTab) {
            // Already on this tab: make sure the matching fragment is still shown (guide jumps).
            if (fragmentManager.findFragmentById(R.id.fragment_container) == null) {
                val f: Fragment = when (itemId) {
                    R.id.nav_library -> LibraryTab()
                    R.id.nav_playlist -> PlaylistTab()
                    R.id.nav_settings -> SettingsTab()
                    else -> HomeTab()
                }
                fragmentManager.beginTransaction().replace(R.id.fragment_container, f).commit()
            }
            return
        }
        currentTab = itemId
        val fragment: Fragment = when (itemId) {
            R.id.nav_library -> LibraryTab()
            R.id.nav_playlist -> PlaylistTab()
            R.id.nav_settings -> SettingsTab()
            else -> HomeTab()
        }
        // v2.5: allow a guide jump while the target tab is already showing (e.g. Settings
        // fragment was replaced when returning from another screen).
        // Avoid platform FragmentManager AnimatorInflater incompatibility on Android 16.
        fragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
        // Light page transition: no layout animation, so the frame cost stays tiny.
        ClayMotion.pageTransition(findViewById(R.id.fragment_container))
    }

    private fun highlight(activeId: Int) {
        val palette = ThemeManager.palette(this)
        TABS.forEachIndexed { index, id ->
            val item = findViewById<View>(id)
            val active = id == activeId
            item.alpha = if (active) 1f else 0.72f
            item.isSelected = active
            item.background = null
            item.elevation = 0f
            val m = item.layoutParams as? ViewGroup.MarginLayoutParams
            if (m != null && (m.topMargin != 0 || m.bottomMargin != 0)) {
                m.topMargin = 0
                m.bottomMargin = 0
                item.requestLayout()
            }
            val icon = (item as? ViewGroup)?.getChildAt(0) as? ImageView
            val label = (item as? ViewGroup)?.getChildAt(1) as? TextView
            val target = if (active) android.graphics.Color.WHITE else palette.textSecondary
            if (icon != null) icon.imageTintList = ColorStateList.valueOf(target)
            if (label != null) {
                label.setTextColor(target)
                label.setTypeface(null, if (active) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            }
        }
        // One pink pill slides smoothly behind the active tab instead of jumping.
        val shell = findViewById<View>(R.id.nav_shell)
        val pill = findViewById<View>(R.id.nav_pill)
        val tabs = findViewById<View>(R.id.nav_tabs)
        val index = TABS.indexOf(activeId).coerceAtLeast(0)
        pill.background = ThemeManager.navPillDrawable(this)
        shell.post {
            val w = tabs.width / TABS.size
            if (w <= 0) return@post
            val lp = pill.layoutParams
            if (lp.width != w || lp.height != tabs.height) {
                lp.width = w
                lp.height = tabs.height
                pill.layoutParams = lp
            }
            val target = (index * w).toFloat()
            if (!navPillReady) {
                pill.translationX = target
                navPillReady = true
            } else if (Math.abs(pill.translationX - target) > 0.5f) {
                pill.animate().cancel()
                pill.animate().translationX(target).setDuration(240L)
                    .setInterpolator(android.view.animation.DecelerateInterpolator(1.8f)).start()
            }
        }
        TABS.forEach { id -> if (id == activeId && navPillReady) ClayMotion.pulse(findViewById(id)) }
    }

    // ---- in-app update banner ----

    private fun setupUpdateBanner() {
        val btn = findViewById<TextView>(R.id.update_banner_btn)
        val later = findViewById<TextView>(R.id.update_banner_later)
        val skip = findViewById<TextView>(R.id.update_banner_skip)
        val p = ThemeManager.palette(this)
        btn.background = ThemeManager.clayButtonDrawable(this, primary = true)
        btn.setTextColor(android.graphics.Color.WHITE)
        later.background = ThemeManager.clayButtonDrawable(this, primary = false)
        later.setTextColor(p.textPrimary)
        skip.background = ThemeManager.clayButtonDrawable(this, primary = false)
        skip.setTextColor(p.textPrimary)
        btn.setOnClickListener { startUpdateDownload() }
        val hideForNow = View.OnClickListener {
            updateDismissed = true
            ClayMotion.hide(findViewById(R.id.update_banner))
        }
        later.setOnClickListener(hideForNow)
        findViewById<View>(R.id.update_banner_close).setOnClickListener(hideForNow)
        skip.setOnClickListener {
            val info = updateInfo ?: return@setOnClickListener
            UserData.skipUpdate(this, info.versionName)
            updateDismissed = true
            ClayMotion.hide(findViewById(R.id.update_banner))
            ClaySnack.show(this, "v${info.versionName} skipped. The next newer version will show here.")
        }
        UpdateChecker.check(this) { info, reachable ->
            if (!reachable || info == null || updateDismissed || isFinishing) return@check
            if (UserData.skippedUpdate(this) == info.versionName) return@check
            updateInfo = info
            val size = info.sizeText()
            findViewById<TextView>(R.id.update_banner_title).text = "New version available"
            findViewById<TextView>(R.id.update_banner_sub).text =
                "v${info.versionName}" + (if (size.isNotBlank()) "  •  $size" else "")
            val notes = findViewById<TextView>(R.id.update_banner_notes)
            notes.text = UpdateChecker.numberedNotesText(info.notes)
            btn.text = "Update now"
            btn.isEnabled = true
            val banner = findViewById<View>(R.id.update_banner)
            if (banner.visibility != View.VISIBLE) {
                ClayMotion.show(banner)
                updateShown = true
            }
        }
    }

    private fun startUpdateDownload() {
        val info = updateInfo ?: return
        if (updateBusy) return
        val btn = findViewById<TextView>(R.id.update_banner_btn)
        val cached = UpdateChecker.cachedApk(this, info)
        if (cached != null) {
            val opened = UpdateChecker.install(this, cached)
            if (!opened) ClaySnack.show(this, "Allow installs from Music Player, then tap Update now again.")
            return
        }
        updateBusy = true
        btn.isEnabled = false
        btn.text = "0%"
        UpdateChecker.download(this, info, object : UpdateChecker.DownloadCallback {
            override fun onProgress(percent: Int, done: Long, total: Long) {
                if (isFinishing) return
                btn.text = if (percent >= 0) "$percent%" else "…"
            }

            override fun onDone(file: java.io.File) {
                updateBusy = false
                btn.isEnabled = true
                btn.text = "Install"
                if (isFinishing) return
                val opened = UpdateChecker.install(this@MainActivity, file)
                if (!opened) {
                    ClaySnack.show(this@MainActivity, "Allow installs from Music Player, then tap Update now again.")
                }
            }

            override fun onError(message: String) {
                updateBusy = false
                btn.isEnabled = true
                btn.text = "Update now"
                if (!isFinishing) {
                    ClaySnack.show(this@MainActivity, "Update not downloaded: ${message.ifBlank { "check your internet and try again" }}")
                }
            }
        })
    }

    private fun renderMini() {
        ThemeManager.applyIfChanged(this)
        val song = Player.current
        val mini = findViewById<View>(R.id.mini)
        if (song == null) {
            findViewById<GlowRingView>(R.id.mini_glow).setPlaying(false)
            ClayMotion.hide(mini)
            renderAudioBar()
            return
        }
        if (mini.visibility != View.VISIBLE) ClayMotion.show(mini)
        findViewById<TextView>(R.id.mini_title).text = song.uiTitle
        val miniArtist = findViewById<TextView>(R.id.mini_artist)
        miniArtist.text = song.uiArtist
        miniArtist.visibility = if (song.uiArtist.isBlank()) View.GONE else View.VISIBLE
        findViewById<GlowRingView>(R.id.mini_glow).setPlaying(Player.wantsPlay)
        findViewById<EqBarsView>(R.id.mini_eq)?.setPlaying(Player.wantsPlay)
        updateMiniProgress()
        // Refresh the Home hero ring too when playback state changes.
        val palette = ThemeManager.palette(this)
        if (miniAccent != palette.accent) {
            miniAccent = palette.accent
            findViewById<ImageView>(R.id.mini_artwork).background = SphereDrawable.accent(palette.accent)
        }
        Artwork.load(this, song.artworkUri, findViewById<ImageView>(R.id.mini_artwork))
        val playBtn = findViewById<ImageButton>(R.id.mini_play_pause)
        val playing = Player.wantsPlay
        if (miniRenderedPlaying == null) {
            playBtn.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        } else if (miniRenderedPlaying != playing) {
            ClayMotion.morphPlayIcon(playBtn, playing, palette.accent)
        }
        miniRenderedPlaying = playing
        renderAudioBar()
    }

    private fun renderAudioBar() {
        val bar = findViewById<View>(R.id.audio_bar)
        val song = Player.current
        if (song == null) {
            if (bar.visibility == View.VISIBLE) ClayMotion.hide(bar)
            return
        }
        if (bar.visibility != View.VISIBLE) ClayMotion.show(bar)
        val palette = ThemeManager.palette(this)
        findViewById<TextView>(R.id.audio_bar_state).text =
            "${AudioFx.summary()} • ${formatSpeed(Player.speedValue)}"
        val toggle = findViewById<TextView>(R.id.audio_bar_toggle)
        toggle.text = if (AudioFx.eqOn) "EQ ON" else "EQ OFF"
        toggle.isSelected = AudioFx.eqOn
        toggle.setTextColor(if (AudioFx.eqOn) palette.accent else palette.textSecondary)
    }

    private fun formatSpeed(speed: Float): String {
        val rounded = Math.round(speed * 100f) / 100f
        return "${rounded}x"
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
    }

    private fun showPermissionDialog() {
        AlertDialog.Builder(this)
            .setTitle("Audio access needed")
            .setMessage("MUSIC PLAYER needs permission to read the music files on your phone so it can show your songs.")
            .setPositiveButton("Open settings") { _, _ ->
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                )
            }
            .setNegativeButton("Not now", null)
            .show()
    }
}
