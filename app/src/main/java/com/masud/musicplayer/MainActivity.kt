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

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        ThemeManager.apply(this)
        aurora = findViewById(R.id.main_aurora)
        aurora.refresh()

        TABS.forEach { id -> findViewById<View>(id).setOnClickListener { selectTab(id) } }
        findViewById<View>(R.id.mini).setOnClickListener {
            startActivity(Intent(this, NowPlayingActivity::class.java))
        }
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
        TABS.forEach { id ->
            val item = findViewById<View>(id)
            val active = id == activeId
            item.alpha = if (active) 1f else 0.74f
            item.isSelected = active
            val icon = (item as? ViewGroup)?.getChildAt(0) as? ImageView
            val label = (item as? ViewGroup)?.getChildAt(1) as? TextView
            val target = if (active) palette.accent else palette.textSecondary
            if (icon != null) icon.imageTintList = ColorStateList.valueOf(target)
            if (label != null) {
                // Smooth tab colour morph from the current colour to the new one.
                val from = label.currentTextColor
                if (from != target) {
                    ClayMotion.animateColor(from, target, 220L) { c -> label.setTextColor(c) }
                } else {
                    label.setTextColor(target)
                }
            }
            if (active) ClayMotion.pulse(item)
        }
    }

    private fun renderMini() {
        ThemeManager.applyIfChanged(this)
        val song = Player.current
        val mini = findViewById<View>(R.id.mini)
        if (song == null) {
            ClayMotion.hide(mini)
            renderAudioBar()
            return
        }
        if (mini.visibility != View.VISIBLE) ClayMotion.show(mini)
        findViewById<TextView>(R.id.mini_title).text = song.title
        findViewById<TextView>(R.id.mini_artist).text = song.artist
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
