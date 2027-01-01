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
        const val EXTRA_SHORTCUT = "shortcut_cmd"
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
    /** v5.0.0: live repaint for the shared colour cycle clock (backdrop, aurora, nav pill). */
    private val cycleListener: () -> Unit = {
        ThemeManager.applyLiveAccent(this)
        aurora.refresh()
        findViewById<View>(R.id.nav_pill)?.background = ThemeManager.navPillDrawable(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        ThemeManager.apply(this)
        aurora = findViewById(R.id.main_aurora)
        aurora.refresh()
        // v3.0.0: launcher long-press shortcuts (Play All, Shuffle All, Favorites, Downloads, Search).
        V3Shortcuts.register(this)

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
        handleShortcut(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShare(intent)
        handleShortcut(intent)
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

    /** v3.0.0 launcher shortcuts: Play All, Shuffle All and Favorites start from Home. */
    private fun handleShortcut(source: Intent?) {
        val cmd = source?.getStringExtra(EXTRA_SHORTCUT)?.takeIf { it.isNotBlank() } ?: return
        source.removeExtra(EXTRA_SHORTCUT)
        when (cmd) {
            "search" -> {
                startActivity(Intent(this, SearchActivity::class.java))
                return
            }
            "downloads" -> {
                DownloadActivity.open(this)
                return
            }
        }
        val shuffle = cmd == V3Shortcuts.CMD_SHUFFLE_ALL
        val favoritesOnly = cmd == V3Shortcuts.CMD_FAVORITES
        val run = Runnable {
            if (isFinishing || isDestroyed) return@Runnable
            val list = if (favoritesOnly) LibraryRepository.songsFor(UserData.favorites(this)) else LibraryRepository.songs
            if (list.isEmpty()) {
                ClaySnack.show(this, if (favoritesOnly) "No favorites yet. Tap the heart on a song first." else "No songs yet. Add music to your phone first.")
                return@Runnable
            }
            selectTab(R.id.nav_home)
            Player.playList(this, list, 0, shuffle)
        }
        if (LibraryRepository.songs.isEmpty() && hasAudioPermission(this)) {
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            val waiter = object : () -> Unit {
                override fun invoke() {
                    LibraryRepository.removeListener(this)
                    main.postDelayed(run, 120L)
                }
            }
            LibraryRepository.addListener(waiter)
            LibraryRepository.refresh(this)
            main.postDelayed({
                LibraryRepository.removeListener(waiter)
                run.run()
            }, 3000L)
        } else {
            run.run()
        }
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
        ColourCycle.addListener(cycleListener)
        ColourCycle.onActivityStarted(this)
        // v7.4.0: on app open, start the downloader tool in Termux by itself when allowed.
        try {
            AutoSetupManager.autoStartIfPossible(this, null)
        } catch (_: Throwable) {
            // harmless: the Download screen checks again
        }
    }

    override fun onStop() {
        Player.removeListener(stateListener)
        AudioFx.removeListener(stateListener)
        miniTicker.removeCallbacks(miniTick)
        ColourCycle.removeListener(cycleListener)
        ColourCycle.onActivityStopped(this)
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
            val intent = Intent(this, NowPlayingActivity::class.java)
            // v5.0.0: shared element morph from the mini artwork to the Now Playing disc.
            MotionEngine.putMorphSource(intent, findViewById<View>(R.id.mini_artwork))
            startActivity(intent)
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
        // v2.6: returning from "Install unknown apps" continues the waiting install at once.
        UpdateChecker.resumePendingInstall(this)?.let { outcome ->
            if (!isFinishing) ClaySnack.show(this, UpdateChecker.outcomeMessage(outcome))
        }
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
                val dx = Math.abs(target - pill.translationX)
                pill.animate().cancel()
                if (!MotionEngine.motionOn(this@MainActivity)) {
                    pill.translationX = target
                } else {
                    // v5.0.0: the pill glides on the snappy spring and stretches at speed.
                    pill.animate().translationX(target).setDuration(360L)
                        .setInterpolator(MotionEngine.snappy).start()
                    if (dx > w * 0.05f) {
                        pill.scaleX = 1f
                        pill.animate().scaleX(1f + MotionSpec.PILL_STRETCH).setDuration(90L)
                            .setInterpolator(MotionEngine.smooth)
                            .withEndAction {
                                pill.animate().scaleX(1f).setDuration(240L)
                                    .setInterpolator(MotionEngine.snappy).start()
                            }.start()
                    }
                }
            }
        }
        TABS.forEach { id -> if (id == activeId && navPillReady) ClayMotion.pulse(findViewById(id)) }
    }

    // ---- in-app update banner ----

    private fun openUpdateCenter() {
        startActivity(Intent(this, UpdateCenterActivity::class.java))
    }

    private fun setupUpdateBanner() {
        val btn = findViewById<TextView>(R.id.update_banner_btn)
        val later = findViewById<TextView>(R.id.update_banner_later)
        val skip = findViewById<TextView>(R.id.update_banner_skip)
        val browser = findViewById<TextView>(R.id.update_banner_browser)
        val title = findViewById<TextView>(R.id.update_banner_title)
        val sub = findViewById<TextView>(R.id.update_banner_sub)
        val notes = findViewById<TextView>(R.id.update_banner_notes)
        val banner = findViewById<View>(R.id.update_banner)
        val p = ThemeManager.palette(this)
        btn.background = ThemeManager.clayButtonDrawable(this, primary = true)
        btn.setTextColor(android.graphics.Color.WHITE)
        later.background = ThemeManager.clayButtonDrawable(this, primary = false)
        later.setTextColor(p.textPrimary)
        skip.background = ThemeManager.clayButtonDrawable(this, primary = false)
        skip.setTextColor(p.textPrimary)
        browser.background = ThemeManager.clayButtonDrawable(this, primary = false)
        browser.setTextColor(p.accent)
        btn.setOnClickListener {
            if (updateInfo == null) {
                setupUpdateBanner()
            } else {
                startUpdateDownload()
            }
        }
        val hideForNow = View.OnClickListener {
            updateDismissed = true
            ClayMotion.hide(banner)
        }
        later.setOnClickListener(hideForNow)
        findViewById<View>(R.id.update_banner_close).setOnClickListener(hideForNow)
        // v2.6: tapping the banner title opens the full "সব আপডেট" screen.
        findViewById<View>(R.id.update_banner_head).setOnClickListener { openUpdateCenter() }
        browser.setOnClickListener {
            val info = updateInfo
            if (info == null) {
                openUpdateCenter()
            } else if (!UpdateChecker.openInBrowser(this, info.apkUrl)) {
                ClaySnack.show(this, "ব্রাউজার পাওয়া যায়নি")
            }
        }
        skip.setOnClickListener {
            val info = updateInfo ?: return@setOnClickListener
            UserData.skipUpdate(this, info.versionName)
            updateDismissed = true
            ClayMotion.hide(banner)
            ClaySnack.show(this, "v${info.versionName} স্কিপ করা হলো। পরের নতুন ভার্সন আবার দেখাবে।")
        }
        UpdateChecker.check(this) { res ->
            if (updateDismissed || isFinishing || isDestroyed) return@check
            if (!res.ok) {
                // Never silent on a real error: show the reason and a Retry button.
                if (res.busy) return@check
                updateInfo = null
                title.text = "আপডেট চেক করা যায়নি"
                sub.maxLines = 3
                sub.text = res.errorBn ?: "ইন্টারনেট চেক করে আবার চেষ্টা করো।"
                notes.visibility = View.GONE
                btn.text = "আবার চেষ্টা করো"
                btn.isEnabled = true
                later.text = "পরে"
                skip.visibility = View.GONE
                browser.visibility = View.GONE
                if (banner.visibility != View.VISIBLE) {
                    ClayMotion.show(banner)
                    updateShown = true
                }
                return@check
            }
            val info = res.info
            if (info == null) {
                // Already on the latest version: hide an older banner quietly.
                if (updateShown && banner.visibility == View.VISIBLE) ClayMotion.hide(banner)
                return@check
            }
            if (UserData.skippedUpdate(this) == info.versionName) return@check
            updateInfo = info
            val size = info.sizeText()
            title.text = "নতুন আপডেট: v${info.versionName}"
            sub.maxLines = 1
            sub.text = (if (size.isNotBlank()) "$size  •  " else "") + "সব আপডেট দেখতে ট্যাপ করো"
            notes.visibility = View.VISIBLE
            notes.text = info.notesText()
            btn.text = "এখনই আপডেট"
            btn.isEnabled = true
            later.text = "পরে"
            skip.visibility = View.VISIBLE
            skip.text = "স্কিপ"
            skip.isEnabled = true
            browser.visibility = View.VISIBLE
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
        val skip = findViewById<TextView>(R.id.update_banner_skip)
        updateBusy = true
        btn.isEnabled = false
        skip.isEnabled = false
        btn.text = "সংযোগ…"
        UpdateChecker.downloadAndInstall(this, info, object : UpdateChecker.InstallListener {
            override fun onStage(text: String) {
                if (isFinishing) return
                btn.text = when {
                    text.startsWith("যাচাই") -> "যাচাই…"
                    text.startsWith("সংযোগ") -> "সংযোগ…"
                    text.contains("ডাউনলোড") -> "ডাউনলোড…"
                    else -> "অপেক্ষা…"
                }
            }

            override fun onProgress(percent: Int) {
                if (isFinishing) return
                btn.text = if (percent >= 0) "$percent%" else "…"
            }

            override fun onFinished(outcome: UpdateChecker.InstallOutcome, messageBn: String) {
                updateBusy = false
                btn.isEnabled = true
                skip.isEnabled = true
                if (isFinishing) return
                btn.text = when (outcome) {
                    UpdateChecker.InstallOutcome.OPENED,
                    UpdateChecker.InstallOutcome.NEED_PERMISSION -> "ইনস্টল"
                    else -> "আবার চেষ্টা"
                }
                ClaySnack.show(this@MainActivity, messageBn)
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
        GlassDialog.Builder(this)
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
