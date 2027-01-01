import com.masud.musicplayer.*
import java.io.File

/**
 * v7.3.0 tests: version, widget rules in WidgetsCore (size to layout, resize, progress and
 * time text, up next line, cache keys, update interval, control to action mapping), widget
 * manifest providers, provider XML and layout ids, boot update path, widget labels and
 * descriptions in English and Bangla, the Settings row in both languages, and docs markers.
 */

private var pass = 0
private var fail = 0

private fun check(name: String, ok: Boolean) {
    if (ok) pass++ else { fail++; println("FAIL: $name") }
}

private fun near(a: Float, b: Float, eps: Float = 0.002f): Boolean = Math.abs(a - b) <= eps

fun main() {
    // ---- version
    check("v73 name", AppVersion10.VERSION_NAME == "7.3.0")
    check("v73 code", AppVersion10.VERSION_CODE == 30)
    check("v73 ua", AppVersion10.USER_AGENT.contains("7.3.0"))
    check("v73 tool url", AppVersion10.TOOL_URL == AppVersion6.TOOL_URL)
    check("v73 downloader stays 7.1.0", AppVersion10.DOWNLOADER_VERSION == "7.1.0")
    check("v72 stays 7.2.0/29", AppVersion9.VERSION_NAME == "7.2.0" && AppVersion9.VERSION_CODE == 29)
    check("whats new 73 count", WhatsNew73.points.size == 12)
    check("whats new 73 bn count", WhatsNew73.pointsBn.size == 12)
    check("whats new 73 version", WhatsNew73.VERSION == "7.3.0")
    check("whats new 73 non blank", (WhatsNew73.points + WhatsNew73.pointsBn).all { it.isNotBlank() })
    check("whats new 73 bn differs", WhatsNew73.points.indices.all { WhatsNew73.points[it] != WhatsNew73.pointsBn[it] })
    check("whats new 73 bn has bangla", WhatsNew73.pointsBn.all { s -> s.any { it.code in 0x0980..0x09FF } })
    check("whats new 73 no em dash", (WhatsNew73.points + WhatsNew73.pointsBn).none { it.contains('\u2014') })
    check("whats new 73 numbered en", WhatsNew73.numberedText().startsWith("1. ") && WhatsNew73.numberedText().contains("\n12. "))
    check("whats new 73 numbered bn", WhatsNew73.numberedTextBn().startsWith("1. ") && WhatsNew73.numberedTextBn().contains("\n12. "))

    // ---- widget size to layout mapping
    check("cell 1", WidgetMath.cellDp(1) == 40)
    check("cell 2", WidgetMath.cellDp(2) == 110)
    check("cell 4", WidgetMath.cellDp(4) == 250)
    check("cell min one", WidgetMath.cellDp(0) == 40)
    check("layout now playing 4x2", WidgetMath.layoutFor(WidgetMath.NOW_PLAYING, 250, 110) == "widget_now_playing")
    check("layout premium 4x4", WidgetMath.layoutFor(WidgetMath.PREMIUM, 250, 250) == "widget_premium")
    check("layout premium tall wide", WidgetMath.layoutFor(WidgetMath.NOW_PLAYING, 320, 260) == "widget_premium")
    check("layout mini 2x1", WidgetMath.layoutFor(WidgetMath.MINI, 110, 40) == "widget_mini")
    check("layout mini stays mini wide", WidgetMath.layoutFor(WidgetMath.MINI, 300, 150) == "widget_mini")
    check("layout quick stays quick", WidgetMath.layoutFor(WidgetMath.QUICK, 250, 260) == "widget_quick_play")
    check("layout narrow uses mini", WidgetMath.layoutFor(WidgetMath.NOW_PLAYING, 150, 110) == "widget_mini")
    check("resize changes layout", WidgetMath.resizeChangesLayout(WidgetMath.NOW_PLAYING, 250, 110, 300, 260))
    check("resize same layout", !WidgetMath.resizeChangesLayout(WidgetMath.NOW_PLAYING, 250, 110, 260, 120))
    check("resize quick no change", !WidgetMath.resizeChangesLayout(WidgetMath.QUICK, 250, 110, 320, 260))

    // ---- progress percent and time text
    check("percent zero duration", WidgetMath.percent(5000, 0) == 0)
    check("percent zero pos", WidgetMath.percent(0, 100000) == 0)
    check("percent half", WidgetMath.percent(50000, 100000) == 50)
    check("percent full", WidgetMath.percent(100000, 100000) == 100)
    check("percent clamped high", WidgetMath.percent(200000, 100000) == 100)
    check("percent negative", WidgetMath.percent(-500, 100000) == 0)
    check("time zero", WidgetMath.timeText(0) == "0:00")
    check("time 59s", WidgetMath.timeText(59000) == "0:59")
    check("time 61s", WidgetMath.timeText(61000) == "1:01")
    check("time 3m45", WidgetMath.timeText(225000) == "3:45")
    check("time negative", WidgetMath.timeText(-5000) == "0:00")
    check("time hour", WidgetMath.timeText(3600000) == "1:00:00")
    check("time hour plus", WidgetMath.timeText(3725000) == "1:02:05")
    check("elapsed total", WidgetMath.elapsedTotal(83000, 225000) == "1:23 / 3:45")
    check("elapsed total zero", WidgetMath.elapsedTotal(0, 0) == "0:00 / 0:00")

    // ---- up next line
    check("up next title artist", WidgetMath.upNextLine("Song", "Artist", false) == "Up next: Song • Artist")
    check("up next title only", WidgetMath.upNextLine("Song", "", false) == "Up next: Song")
    check("up next none", WidgetMath.upNextLine(null, null, false) == "Up next: nothing queued")
    check("up next blank", WidgetMath.upNextLine("   ", "Artist", false) == "Up next: nothing queued")
    check("up next bn title", WidgetMath.upNextLine("Song", "Artist", true) == "পরের গান: Song • Artist")
    check("up next bn none", WidgetMath.upNextLine(null, "Artist", true) == "পরের গান নেই")
    check("up next bn has bangla", WidgetMath.upNextLine("Song", null, true).any { it.code in 0x0980..0x09FF })

    // ---- cache keys
    val ak1 = WidgetMath.artCacheKey(1L, "content://media/1", 128)
    val ak2 = WidgetMath.artCacheKey(2L, "content://media/1", 128)
    val ak3 = WidgetMath.artCacheKey(1L, "content://media/2", 128)
    val ak4 = WidgetMath.artCacheKey(1L, "content://media/1", 64)
    check("art key prefix", ak1.startsWith("wart:"))
    check("art key stable", ak1 == WidgetMath.artCacheKey(1L, "content://media/1", 128))
    check("art key differs per song", ak1 != ak2)
    check("art key differs per uri", ak1 != ak3)
    check("art key differs per size", ak1 != ak4)
    check("art key null uri ok", WidgetMath.artCacheKey(1L, null, 128).startsWith("wart:1:128:"))
    check("art key clamps high", WidgetMath.artCacheKey(1L, "u", 9999) == WidgetMath.artCacheKey(1L, "u", WidgetMath.MAX_ART_PX))
    val bk1 = WidgetMath.bloomCacheKey("content://media/1", 0xFFFF2D8A.toInt(), 128)
    val bk2 = WidgetMath.bloomCacheKey("content://media/2", 0xFFFF2D8A.toInt(), 128)
    val bk3 = WidgetMath.bloomCacheKey("content://media/1", 0xFF22CCEE.toInt(), 128)
    check("bloom key prefix", bk1.startsWith("wbloom:"))
    check("bloom key differs per track", bk1 != bk2)
    check("bloom key differs per colour", bk1 != bk3)
    check("bloom key null track uses accent", WidgetMath.bloomCacheKey(null, 0xFF112233.toInt(), 128) == WidgetMath.bloomCacheKey("accent", 0xFF112233.toInt(), 128))
    check("art size clamps max", WidgetMath.artSizePx(400, 1f) == WidgetMath.MAX_ART_PX)
    check("art size clamps min", WidgetMath.artSizePx(10, 1f) == 32)
    check("art size scales density", WidgetMath.artSizePx(64, 2f) == 128)
    check("small art size", WidgetMath.smallArtSizePx(2f) == 104)
    check("small art size clamps", WidgetMath.smallArtSizePx(10f) == 128)
    check("max art under binder", WidgetMath.MAX_ART_PX <= 256)

    // ---- update interval
    check("interval playing", WidgetMath.updateIntervalMs(true, false) == 1000L)
    check("interval paused", WidgetMath.updateIntervalMs(false, false) == 0L)
    check("interval low power", WidgetMath.updateIntervalMs(true, true) == 5000L)
    check("interval paused low power", WidgetMath.updateIntervalMs(false, true) == 0L)
    check("progress tick now playing", WidgetMath.needsProgressTick(WidgetMath.NOW_PLAYING))
    check("progress tick premium", WidgetMath.needsProgressTick(WidgetMath.PREMIUM))
    check("no progress tick mini", !WidgetMath.needsProgressTick(WidgetMath.MINI))
    check("no progress tick quick", !WidgetMath.needsProgressTick(WidgetMath.QUICK))
    check("backup period 30 min", WidgetMath.UPDATE_PERIOD_MS == 30 * 60 * 1000)
    check("seek forward", WidgetMath.seekTarget(10000, 100000, true) == 25000)
    check("seek back clamps zero", WidgetMath.seekTarget(5000, 100000, false) == 0)
    check("seek forward clamps end", WidgetMath.seekTarget(95000, 100000, true) == 100000)
    check("seek zero duration", WidgetMath.seekTarget(5000, 0, true) == 0)

    // ---- control to action mapping
    check("action play pause", WidgetMath.actionFor("play_pause") == "com.masud.musicplayer.WIDGET_PLAY_PAUSE")
    check("action next", WidgetMath.actionFor("next") == "com.masud.musicplayer.WIDGET_NEXT")
    check("action prev", WidgetMath.actionFor("prev") == "com.masud.musicplayer.WIDGET_PREV")
    check("action shuffle", WidgetMath.actionFor("shuffle") == "com.masud.musicplayer.WIDGET_SHUFFLE")
    check("action like", WidgetMath.actionFor("like") == "com.masud.musicplayer.WIDGET_LIKE")
    check("action favorite shortcut", WidgetMath.actionFor("fav") == "com.masud.musicplayer.WIDGET_QUICK_FAVORITE")
    check("action recent shortcut", WidgetMath.actionFor("recent") == "com.masud.musicplayer.WIDGET_QUICK_RECENT")
    check("action playlist shortcut", WidgetMath.actionFor("playlist") == "com.masud.musicplayer.WIDGET_QUICK_PLAYLIST")
    check("action seek", WidgetMath.actionFor("seek") == "com.masud.musicplayer.WIDGET_SEEK_FORWARD")
    check("action open", WidgetMath.actionFor("open") == "com.masud.musicplayer.WIDGET_OPEN")
    check("action unknown null", WidgetMath.actionFor("bogus") == null)
    check("all actions prefix", listOf("play_pause", "next", "prev", "shuffle", "like", "fav", "recent", "playlist", "open").all {
        WidgetMath.actionFor(it)!!.startsWith(WidgetMath.Actions.PREFIX)
    })
    for (kind in WidgetMath.ALL) {
        val controls = WidgetMath.controlsFor(kind)
        check("controls nonempty $kind", controls.isNotEmpty())
        check("controls map to actions $kind", controls.all { WidgetMath.actionFor(it) != null })
        val codes = controls.map { WidgetMath.requestCode(kind, it) }
        check("request codes distinct $kind", codes.toSet().size == codes.size)
        check("request code in range $kind", codes.all { it >= kind * 100 && it < kind * 100 + 10 })
        check("provider class $kind", WidgetMath.providerFor(kind).endsWith("WidgetProvider"))
        check("info xml $kind", WidgetMath.infoXml(kind).startsWith("widget_info_"))
    }
    check("now playing controls", WidgetMath.controlsFor(WidgetMath.NOW_PLAYING) == listOf("open", "prev", "play_pause", "next"))
    check("premium controls", WidgetMath.controlsFor(WidgetMath.PREMIUM) == listOf("open", "shuffle", "prev", "play_pause", "next", "like", "seek"))
    check("mini controls", WidgetMath.controlsFor(WidgetMath.MINI) == listOf("open", "play_pause"))
    check("quick controls", WidgetMath.controlsFor(WidgetMath.QUICK) == listOf("fav", "recent", "playlist", "open", "play_pause"))
    check("distinct providers", WidgetMath.ALL.map { WidgetMath.providerFor(it) }.toSet().size == 4)
    check("distinct info xml", WidgetMath.ALL.map { WidgetMath.infoXml(it) }.toSet().size == 4)
    check("action prefix", WidgetMath.Actions.PREFIX == "com.masud.musicplayer.WIDGET_")

    // ---- labels and text in both languages
    val labels = listOf(WidgetTexts.NOW_PLAYING_LABEL, WidgetTexts.PREMIUM_LABEL, WidgetTexts.MINI_LABEL, WidgetTexts.QUICK_LABEL)
    check("four labels", labels.toSet().size == 4)
    check("four descriptions", listOf(WidgetTexts.NOW_PLAYING_DESC, WidgetTexts.PREMIUM_DESC, WidgetTexts.MINI_DESC, WidgetTexts.QUICK_DESC).toSet().size == 4)
    for (kind in WidgetMath.ALL) {
        val en = WidgetTexts.label(kind, false)
        val bn = WidgetTexts.label(kind, true)
        check("label en non blank $kind", en.isNotBlank())
        check("label bn non blank $kind", bn.isNotBlank())
        check("label bn differs $kind", en != bn)
        check("label bn has bangla $kind", bn.any { it.code in 0x0980..0x09FF })
        val de = WidgetTexts.description(kind, false)
        val db = WidgetTexts.description(kind, true)
        check("desc en non blank $kind", de.isNotBlank())
        check("desc bn differs $kind", de != db)
        check("desc bn has bangla $kind", db.any { it.code in 0x0980..0x09FF })
    }
    check("bn table size", WidgetTexts.bn.size >= 25)
    check("bn table non blank", WidgetTexts.bn.all { it.key.isNotBlank() && it.value.isNotBlank() })
    check("bn table differs", WidgetTexts.bn.all { it.key != it.value })
    check("bn table has bangla", WidgetTexts.bn.values.all { v -> v.any { it.code in 0x0980..0x09FF } })
    check("bn table no em dash", WidgetTexts.bn.none { it.key.contains('\u2014') || it.value.contains('\u2014') })
    check("legacy tr widget title bn", LegacyBn.tr(WidgetTexts.SETTINGS_TITLE, true) == WidgetTexts.bn[WidgetTexts.SETTINGS_TITLE])
    check("legacy tr widget title en restores", LegacyBn.tr(WidgetTexts.SETTINGS_TITLE, false) == "Home screen widgets")
    check("legacy tr widget title has bangla", LegacyBn.tr("Home screen widgets", true).any { it.code in 0x0980..0x09FF })
    check("legacy all keys include widgets", LegacyBn.allKeys.contains(WidgetTexts.SETTINGS_STATE))
    check("widget state both languages", WidgetTexts.t(WidgetTexts.SETTINGS_STATE, false) != WidgetTexts.t(WidgetTexts.SETTINGS_STATE, true))
    check("widget state bn has bangla", WidgetTexts.t(WidgetTexts.SETTINGS_STATE, true).any { it.code in 0x0980..0x09FF })
    check("widget steps bn has bangla", WidgetTexts.t(WidgetTexts.STEPS_MESSAGE, true).any { it.code in 0x0980..0x09FF })
    check("widget steps en mentions widgets", WidgetTexts.STEPS_MESSAGE.contains("Widgets"))
    check("nothing playing both languages", WidgetTexts.NOTHING_PLAYING != WidgetTexts.bn[WidgetTexts.NOTHING_PLAYING])

    // ---- files: core, provider, manifest, xml, layouts
    val core = File("app/src/main/java/com/masud/musicplayer/WidgetsCore.kt")
    check("widgets core exists", core.exists())
    val coreText = if (core.exists()) core.readText() else ""
    check("core has no android import", !coreText.contains("import android."))
    val provider = File("app/src/main/java/com/masud/musicplayer/WidgetProvider.kt").readText()
    check("provider uses framework only", provider.contains("import android.appwidget.AppWidgetProvider") &&
        provider.contains("import android.widget.RemoteViews") && provider.contains("import android.app.PendingIntent"))
    check("provider has no androidx", !provider.contains("androidx.") && !provider.contains("android.support."))
    check("provider classes", listOf("NowPlayingWidgetProvider", "PremiumPlayerWidgetProvider", "MiniPlayerWidgetProvider", "QuickPlayWidgetProvider").all { provider.contains("class $it") })
    check("provider boot receiver", provider.contains("class WidgetBootReceiver") && provider.contains("Intent.ACTION_BOOT_COMPLETED"))
    check("provider package replaced", provider.contains("Intent.ACTION_MY_PACKAGE_REPLACED"))
    check("provider resize handling", provider.contains("onAppWidgetOptionsChanged") && provider.contains("WidgetUpdateManager.updateWidget"))
    check("provider action handling", provider.contains("WidgetUpdateManager.handleAction") && provider.contains("WidgetMath.Actions.PREFIX"))
    check("provider uses player actions", provider.contains("Player.toggle()") && provider.contains("Player.next()") &&
        provider.contains("Player.previous()") && provider.contains("Player.toggleShuffle()") && provider.contains("Player.seekTo"))
    check("provider live ticker", provider.contains("WidgetMath.updateIntervalMs") && provider.contains("Intent.ACTION_SCREEN_OFF"))
    check("provider schedules tick", provider.contains("main.postDelayed(tick, interval)"))
    check("provider stops tick", provider.contains("main.removeCallbacks(tick)"))
    check("provider uses theme", provider.contains("ThemeManager.palette(ctx)") && provider.contains("widget_bg_light"))
    check("provider opens now playing", provider.contains("NowPlayingActivity::class.java") && provider.contains("PendingIntent.getActivity"))
    check("provider controls use broadcast", provider.contains("PendingIntent.getBroadcast"))
    check("provider watches player", provider.contains("Player.addListener(playerListener)"))
    check("provider bitmap cache", provider.contains("WidgetMath.artCacheKey") && provider.contains("WidgetMath.bloomCacheKey") && provider.contains("LruCache"))

    val manifest = File("app/src/main/AndroidManifest.xml").readText()
    check("manifest boot permission", manifest.contains("android.permission.RECEIVE_BOOT_COMPLETED"))
    for (p in listOf("NowPlayingWidgetProvider", "PremiumPlayerWidgetProvider", "MiniPlayerWidgetProvider", "QuickPlayWidgetProvider")) {
        val block = Regex("<receiver[^>]*android:name=\"\\.$p\"[^>]*>.*?</receiver>", RegexOption.DOT_MATCHES_ALL).find(manifest)?.value ?: ""
        check("manifest receiver $p", block.isNotEmpty())
        check("manifest exported $p", block.contains("android:exported=\"true\""))
        check("manifest update action $p", block.contains("android.appwidget.action.APPWIDGET_UPDATE"))
        check("manifest metadata $p", block.contains("android.appwidget.provider"))
        check("manifest label $p", block.contains("@string/widget_"))
    }
    check("manifest info now playing", manifest.contains("@xml/widget_info_now_playing"))
    check("manifest info premium", manifest.contains("@xml/widget_info_premium"))
    check("manifest info mini", manifest.contains("@xml/widget_info_mini"))
    check("manifest info quick", manifest.contains("@xml/widget_info_quick_play"))
    check("manifest boot receiver", manifest.contains("WidgetBootReceiver") && manifest.contains("BOOT_COMPLETED") && manifest.contains("MY_PACKAGE_REPLACED"))
    val sensitive = listOf("READ_CONTACTS", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "CAMERA", "RECORD_AUDIO", "READ_SMS", "CALL_PHONE", "READ_CALL_LOG")
    check("no new sensitive permission", sensitive.none { manifest.contains(it) })

    for ((xml, layout) in listOf(
        "widget_info_now_playing" to "widget_now_playing",
        "widget_info_premium" to "widget_premium",
        "widget_info_mini" to "widget_mini",
        "widget_info_quick_play" to "widget_quick_play"
    )) {
        val f = File("app/src/main/res/xml/$xml.xml")
        check("provider xml exists $xml", f.exists())
        val t = if (f.exists()) f.readText() else ""
        check("provider initial layout $xml", t.contains("android:initialLayout=\"@layout/$layout\""))
        check("provider preview layout $xml", t.contains("android:previewLayout=\"@layout/$layout\""))
        check("provider resize $xml", t.contains("android:resizeMode="))
        check("provider category $xml", t.contains("android:widgetCategory=\"home_screen\""))
        check("provider backup period $xml", t.contains("android:updatePeriodMillis=\"1800000\""))
        check("provider description $xml", t.contains("android:description=\"@string/widget_"))
        check("provider min size $xml", t.contains("android:minWidth=") && t.contains("android:minHeight="))
        check("provider target cell $xml", t.contains("android:targetCellWidth=") && t.contains("android:targetCellHeight="))
        val l = File("app/src/main/res/layout/$layout.xml")
        check("layout exists $layout", l.exists())
        val lt = if (l.exists()) l.readText() else ""
        check("layout has root $layout", lt.contains("android:id=\"@+id/widget_root\""))
    }

    fun idsOf(layout: String): String {
        val f = File("app/src/main/res/layout/$layout.xml")
        return if (f.exists()) f.readText() else ""
    }
    val np = idsOf("widget_now_playing")
    for (id in listOf("widget_art", "widget_title", "widget_artist", "widget_progress", "widget_elapsed", "widget_total", "widget_prev", "widget_play", "widget_play_bg", "widget_next", "widget_open")) {
        check("now playing id $id", np.contains("@+id/$id\""))
    }
    val pr = idsOf("widget_premium")
    for (id in listOf("widget_bloom", "widget_art", "widget_title", "widget_artist", "widget_seek", "widget_elapsed", "widget_total", "widget_shuffle", "widget_prev", "widget_play", "widget_play_bg", "widget_next", "widget_like", "widget_up_next", "widget_open")) {
        check("premium id $id", pr.contains("@+id/$id\""))
    }
    val mi = idsOf("widget_mini")
    for (id in listOf("widget_art", "widget_title", "widget_play", "widget_play_bg", "widget_open")) {
        check("mini id $id", mi.contains("@+id/$id\""))
    }
    val qu = idsOf("widget_quick_play")
    for (id in listOf("widget_quick_fav", "widget_quick_recent", "widget_quick_playlist", "widget_quick_fav_label", "widget_quick_recent_label", "widget_quick_playlist_label", "widget_strip_art", "widget_strip_title", "widget_strip_artist", "widget_strip_play", "widget_strip_play_bg", "widget_strip_open")) {
        check("quick play id $id", qu.contains("@+id/$id\""))
    }
    check("renderer binds all kinds", provider.contains("R.layout.widget_now_playing") && provider.contains("R.layout.widget_premium") &&
        provider.contains("R.layout.widget_mini") && provider.contains("R.layout.widget_quick_play"))
    check("renderer sets progress", provider.contains("views.setProgressBar(R.id.widget_progress") && provider.contains("views.setProgressBar(R.id.widget_seek"))
    check("renderer sets up next", provider.contains("WidgetMath.upNextLine("))
    check("renderer quick shortcuts", provider.contains("QUICK_FAVORITE") && provider.contains("QUICK_RECENT") && provider.contains("QUICK_PLAYLIST"))
    check("renderer rounded art", provider.contains("addRoundRect") && provider.contains("Bitmap.Config"))
    check("light and dark background", File("app/src/main/res/drawable/widget_bg.xml").exists() && File("app/src/main/res/drawable/widget_bg_light.xml").exists())

    // ---- localized widget labels and descriptions in resources
    val stringsEn = File("app/src/main/res/values/strings.xml").readText()
    val stringsBn = File("app/src/main/res/values-bn/strings.xml").readText()
    for (name in listOf("widget_now_playing_label", "widget_now_playing_desc", "widget_premium_label", "widget_premium_desc", "widget_mini_label", "widget_mini_desc", "widget_quick_play_label", "widget_quick_desc")) {
        check("en string $name", stringsEn.contains("name=\"$name\""))
        check("bn string $name", stringsBn.contains("name=\"$name\""))
    }
    check("bn widget strings have bangla", Regex("<string name=\"widget_[^\"]+\">([^<]+)</string>").findAll(stringsBn).map { it.groupValues[1] }.all { v -> v.any { it.code in 0x0980..0x09FF } })
    check("bn widget string count", Regex("<string name=\"widget_[^\"]+\">").findAll(stringsBn).count() == 8)
    check("en widget string count", Regex("<string name=\"widget_[^\"]+\">").findAll(stringsEn).count() == 8)

    // ---- Settings row in both languages
    val settingsXml = File("app/src/main/res/layout/fragment_settings.xml").readText()
    check("settings has widgets row", settingsXml.contains("android:id=\"@+id/row_widgets\""))
    check("settings has widgets state", settingsXml.contains("android:id=\"@+id/row_widgets_state\""))
    check("settings row label english", settingsXml.contains("android:text=\"Home screen widgets\""))
    val settingsKt = File("app/src/main/java/com/masud/musicplayer/SettingsTab.kt").readText()
    check("settings uses widget state text", settingsKt.contains("WidgetTexts.SETTINGS_STATE") && settingsKt.contains("Localizer.text(ctx, WidgetTexts.SETTINGS_STATE)"))
    check("settings shows widget sheet", settingsKt.contains("showWidgetSheet(ctx)") && settingsKt.contains("WidgetTexts.STEPS_MESSAGE") && settingsKt.contains("WidgetTexts.STEPS_TITLE"))
    check("settings pin request", settingsKt.contains("requestPinAppWidget") && settingsKt.contains("isRequestPinAppWidgetSupported"))
    check("settings pin uses now playing provider", settingsKt.contains("NowPlayingWidgetProvider::class.java"))
    check("settings widget state bn", LegacyBn.tr(WidgetTexts.SETTINGS_STATE, true).any { it.code in 0x0980..0x09FF })
    check("settings steps title bn", LegacyBn.tr(WidgetTexts.STEPS_TITLE, true).any { it.code in 0x0980..0x09FF })

    // ---- docs and version markers
    val gradle = File("app/build.gradle.kts").readText()
    check("gradle versionCode 30", gradle.contains("versionCode = 30"))
    check("gradle versionName 7.3.0", gradle.contains("versionName = \"7.3.0\""))
    check("gradle dependencies empty", Regex("dependencies\\s*\\{\\s*\\}").containsMatchIn(gradle))
    val guide = File("app/src/main/java/com/masud/musicplayer/GuideData.kt").readText()
    check("guide version 7.3.0", guide.contains("const val APP_VERSION = \"7.3.0\""))
    check("guide group v7.3", guide.contains("\"নতুন (v7.3.0)\""))
    check("guide widget features", guide.contains("\"widgets_v73\"") && guide.contains("\"live_v73\"") && guide.contains("\"widgettheme_v73\""))
    val home = File("app/src/main/java/com/masud/musicplayer/HomeTab.kt").readText()
    check("home whats new 7.3", home.contains("WhatsNew73.numberedText()") && home.contains("WhatsNew73.numberedTextBn()") && home.contains("WhatsNew73.VERSION"))
    val about = File("app/src/main/java/com/masud/musicplayer/SettingsTab.kt").readText()
    check("about mentions 7.3.0", about.contains("New in v7.3.0"))
    val checker = File("app/src/main/java/com/masud/musicplayer/UpdateChecker.kt").readText()
    check("checker uses v73 user agent", checker.contains("AppVersion10.USER_AGENT"))
    val readme = File("README.md").readText()
    check("readme has 7.3 section", readme.contains("What is new in 7.3.0"))
    check("readme has widget how to add", readme.contains("Long press") && readme.contains("Widgets"))
    val report = File("BUILD-REPORT.txt").readText()
    check("report has 7.3 section", report.contains("VERSION 7.3.0 (versionCode 30)"))
    val security = File("SECURITY.md").readText()
    check("security mentions 7.3.0", security.contains("7.3.0"))
    check("no em dash in readme 7.3 intro", !readme.substringAfter("What is new in 7.3.0").substringBefore("## What is new in 7.2.0").contains('\u2014'))

    println("Test100: PASS $pass FAIL $fail")
    if (fail > 0) System.exit(1)
}
