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
        // v7.1.0: the Settings title collapses as the page scrolls.
        (root as? android.widget.ScrollView)?.let { sv ->
            AuroraUi.attachCollapsingTitle(sv, root.findViewById(R.id.settings_title))
        }

        // v7.3.0: Home screen widgets row: steps in English and Bangla, plus an add button.
        val widgetState = root.findViewById<TextView>(R.id.row_widgets_state)
        widgetState.text = Localizer.text(ctx, WidgetTexts.SETTINGS_STATE)
        root.findViewById<View>(R.id.row_widgets).setOnClickListener {
            ClayMotion.pulse(root.findViewById(R.id.row_widgets))
            showWidgetSheet(ctx)
        }

        // v6.0.0: Language switch (English / বাংলা). Applies at once and is saved.
        val langState = root.findViewById<TextView>(R.id.row_language_state)
        langState.text = Lang.t(ctx, "language_state")
        root.findViewById<View>(R.id.row_language).setOnClickListener {
            ClayMotion.pulse(root.findViewById(R.id.row_language))
            activity?.let { a -> Lang.toggle(a) }
        }

        // v5.0.0: Colour cycle (Off / Album / Cycle 360) and its period.
        val cycleState = root.findViewById<TextView>(R.id.row_cycle_state)
        val periodState = root.findViewById<TextView>(R.id.row_cycle_period_state)
        fun cycleLabel(mode: String): String = when (mode) {
            CycleMath.MODE_OFF -> "Off • রং স্থির / fixed colour"
            CycleMath.MODE_ALBUM -> "Album • কভার থেকে রং / accent from cover"
            else -> "Cycle 360° • রং নিজে ঘোরে / smooth hue loop"
        }
        fun renderCycle() {
            cycleState.text = cycleLabel(UserData.colorCycleMode(ctx))
            periodState.text = "${UserData.cyclePeriodSec(ctx)} seconds • ট্যাপ করে 30 / 60 / 120 বদলান"
        }
        renderCycle()
        root.findViewById<View>(R.id.row_cycle).setOnClickListener {
            val next = CycleMath.nextMode(UserData.colorCycleMode(ctx))
            UserData.setColorCycleMode(ctx, next)
            ColourCycle.refresh(ctx)
            activity?.let { a ->
                ThemeManager.apply(a, a.window.decorView)
                ThemeManager.apply(a, root)
            }
            renderCycle()
            ClayMotion.pulse(root.findViewById(R.id.row_cycle))
            ctx.toast("Colour cycle: " + cycleLabel(next))
        }
        root.findViewById<View>(R.id.row_cycle_period).setOnClickListener {
            val next = CycleMath.nextPeriod(UserData.cyclePeriodSec(ctx))
            UserData.setCyclePeriodSec(ctx, next)
            ColourCycle.refresh(ctx)
            renderCycle()
            ClayMotion.pulse(root.findViewById(R.id.row_cycle_period))
            ctx.toast("Colour cycle period: $next seconds / $next সেকেন্ড")
        }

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
                GlassDialog.Builder(ctx)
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
                GlassDialog.Builder(ctx)
                    .setTitle("Duplicate songs (${groups.size})")
                    .setItems(labels) { _, which ->
                        val g = groups[which]
                        val details = g.songs.map { s ->
                            "${s.title}\n${s.folderName} • ${formatTime(s.durationMs)}"
                        }.toTypedArray()
                        GlassDialog.Builder(ctx)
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
            GlassDialog.Builder(ctx)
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
                    try { dialog.dismiss() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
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
            // harmless: optional call, failure is safe to ignore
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
            GlassDialog.Builder(ctx)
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
            GlassDialog.Builder(ctx)
                .setTitle("MUSIC PLAYER")
                .setMessage("Version $version\nDeveloped by MASUD STUDIO BUILDER\n\nPremium clay music player with live audio visualizer, 12 theme presets, cover-colour glow, 360 degree colour cycle, Motion Engine springs, iOS-style push transitions, built-in audio downloader, Design Studio, real sound bar, Unfav list, widgets and Android Auto browsing.\n\nNew in v7.4.0: one-tap Auto setup on the Download screen that runs the whole Termux setup (Python, downloader tool, allow external apps, status server), auto-start of the tool when the app or Download opens, automatic link handoff to the tool with M4A or MP4 144p to 1440p quality, a Downloader ready status chip, and a How download works guide in English and বাংলা with a Copy setup command fallback. All v7.3 features stay (four live home screen widgets, theme aware, bangla labels).")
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
        val uri = data.data ?: return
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
        GlassDialog.Builder(ctx).setTitle("Sleep timer")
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
                        GlassDialog.Builder(ctx).setTitle("Custom sleep timer").setView(input)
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

    /** v7.3.0: widget add steps in the current language, plus a launcher pin request when supported. */
    private fun showWidgetSheet(ctx: Context) {
        val canPin = Build.VERSION.SDK_INT >= 26 && try {
            android.appwidget.AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported
        } catch (_: Throwable) {
            false
        }
        val builder = GlassDialog.Builder(ctx)
            .setTitle(WidgetTexts.STEPS_TITLE)
            .setMessage(WidgetTexts.STEPS_MESSAGE)
        if (canPin) {
            builder.setPositiveButton(WidgetTexts.ADD_NOW_PLAYING) { _, _ -> requestNowPlayingWidget(ctx) }
            builder.setNegativeButton(WidgetTexts.DONE, null)
        } else {
            builder.setPositiveButton(WidgetTexts.DONE, null)
        }
        builder.show()
    }

    private fun requestNowPlayingWidget(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val mgr = android.appwidget.AppWidgetManager.getInstance(ctx)
            if (mgr != null && mgr.isRequestPinAppWidgetSupported) {
                mgr.requestPinAppWidget(
                    android.content.ComponentName(ctx, NowPlayingWidgetProvider::class.java),
                    null, null
                )
            }
        } catch (_: Throwable) {
            // launcher refused the pin request: the steps dialog still covers it
        }
    }
}
