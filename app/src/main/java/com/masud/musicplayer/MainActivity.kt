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
        private val TABS = listOf(R.id.nav_home, R.id.nav_library, R.id.nav_playlist, R.id.nav_settings)
    }

    private var currentTab = -1
    private lateinit var aurora: AuroraView
    private val stateListener: () -> Unit = { renderMini() }
    private var updateInfo: UpdateInfo? = null
    private var updateBusy = false
    private var updateDismissed = false
    private var updateShown = false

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
        findViewById<View>(R.id.mini).setOnClickListener {
            startActivity(Intent(this, NowPlayingActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.clay_enter, R.anim.clay_exit)
        }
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
        if (savedInstanceState == null) selectTab(R.id.nav_home)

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
    }

    override fun onStop() {
        Player.removeListener(stateListener)
        AudioFx.removeListener(stateListener)
        aurora.setActive(false)
        super.onStop()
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
        if (itemId == currentTab) return
        currentTab = itemId
        val fragment: Fragment = when (itemId) {
            R.id.nav_library -> LibraryTab()
            R.id.nav_playlist -> PlaylistTab()
            R.id.nav_settings -> SettingsTab()
            else -> HomeTab()
        }
        // Avoid platform FragmentManager AnimatorInflater incompatibility on Android 16.
        fragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
        // Light page transition: no layout animation, so the frame cost stays tiny.
        ClayMotion.pageTransition(findViewById(R.id.fragment_container))
    }

    private fun highlight(activeId: Int) {
        val palette = ThemeManager.palette(this)
        val density = resources.displayMetrics.density
        TABS.forEach { id ->
            val item = findViewById<View>(id)
            val active = id == activeId
            item.alpha = if (active) 1f else 0.70f
            item.isSelected = active
            // Active tab gets a glowing neon pink rounded pill behind icon and label.
            if (active) {
                item.background = ThemeManager.navPillDrawable(this)
                item.elevation = 6f * density
            } else {
                item.background = null
                item.elevation = 0f
            }
            // Every tab keeps the same inset, so the icon + label line up across the bar.
            val inset = (7f * density).toInt()
            val m = item.layoutParams as? ViewGroup.MarginLayoutParams
            if (m != null && (m.topMargin != inset || m.bottomMargin != inset)) {
                m.topMargin = inset
                m.bottomMargin = inset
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
            if (active) ClayMotion.pulse(item)
        }
    }

    // ---- in-app update banner ----

    private fun setupUpdateBanner() {
        val btn = findViewById<TextView>(R.id.update_banner_btn)
        btn.background = ThemeManager.clayButtonDrawable(this, primary = true)
        btn.setOnClickListener { startUpdateDownload() }
        findViewById<View>(R.id.update_banner_close).setOnClickListener {
            updateDismissed = true
            ClayMotion.hide(findViewById(R.id.update_banner))
        }
        UpdateChecker.check(this) { info, reachable ->
            if (!reachable || info == null || updateDismissed || isFinishing) return@check
            updateInfo = info
            val size = info.sizeText()
            findViewById<TextView>(R.id.update_banner_title).text = "New version available"
            findViewById<TextView>(R.id.update_banner_sub).text =
                "v${info.versionName}" + (if (size.isNotBlank()) "  •  $size" else "")
            btn.text = "Download"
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
        val cached = java.io.File(java.io.File(cacheDir, "updates"), "update.apk")
        if (cached.exists() && cached.length() > 0L) {
            val opened = UpdateChecker.install(this, cached)
            if (!opened) ClaySnack.show(this, "Allow installs from Music Player, then tap Install again.")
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
                    ClaySnack.show(this@MainActivity, "Allow installs from Music Player, then tap Install.")
                }
            }

            override fun onError(message: String) {
                updateBusy = false
                btn.isEnabled = true
                btn.text = "Download"
                if (!isFinishing) {
                    ClaySnack.show(this@MainActivity, "Update not downloaded. Check your internet and try again.")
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
        findViewById<TextView>(R.id.mini_title).text = song.title
        val miniArtist = findViewById<TextView>(R.id.mini_artist)
        miniArtist.text = song.artist
        miniArtist.visibility = if (song.artist.isBlank()) View.GONE else View.VISIBLE
        findViewById<GlowRingView>(R.id.mini_glow).setPlaying(Player.wantsPlay)
        Artwork.load(this, song.artworkUri, findViewById<ImageView>(R.id.mini_artwork))
        findViewById<ImageButton>(R.id.mini_play_pause).setImageResource(
            if (Player.wantsPlay) R.drawable.ic_pause else R.drawable.ic_play
        )
        findViewById<ImageButton>(R.id.mini_play_pause).imageTintList =
            ColorStateList.valueOf(ThemeManager.palette(this).accent)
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
