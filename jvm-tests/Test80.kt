import com.masud.musicplayer.*
import java.io.File

/**
 * v7.1.0 tests: version, multi-job Termux ports and poll URLs, collage UI slots and keys,
 * Aurora Glass render helper rules (morph, collapse, scrim, bloom, tab translucency),
 * the bilingual LegacyBn table in both languages and the v7.1 docs markers.
 */

private var pass = 0
private var fail = 0

private fun check(name: String, ok: Boolean) {
    if (ok) pass++ else { fail++; println("FAIL: $name") }
}

private fun near(a: Float, b: Float, eps: Float = 0.001f): Boolean = Math.abs(a - b) <= eps

fun main() {
    // ---- version + what's new
    check("v71 name", AppVersion8.VERSION_NAME == "7.1.0")
    check("v71 code", AppVersion8.VERSION_CODE == 28)
    check("v71 ua", AppVersion8.USER_AGENT.contains("7.1.0"))
    check("v71 downloader version", AppVersion8.DOWNLOADER_VERSION == "7.1.0")
    check("v71 tool url", AppVersion8.TOOL_URL == AppVersion6.TOOL_URL)
    check("whats new 71 count", WhatsNew71.points.size == 12)
    check("whats new 71 bn count", WhatsNew71.pointsBn.size == WhatsNew71.points.size)
    check("whats new 71 version", WhatsNew71.VERSION == AppVersion8.VERSION_NAME)
    check("whats new 71 numbered en", WhatsNew71.numberedText().startsWith("1. ") && WhatsNew71.numberedText().contains("\n12. "))
    check("whats new 71 numbered bn", WhatsNew71.numberedTextBn().startsWith("1. ") && WhatsNew71.numberedTextBn().contains("\n12. "))
    check("whats new 71 no em dash", (WhatsNew71.points + WhatsNew71.pointsBn).none { it.contains('\u2014') })
    check("whats new 71 bn differs", WhatsNew71.points.indices.all { WhatsNew71.points[it] != WhatsNew71.pointsBn[it] })
    check("whats new 71 non blank", (WhatsNew71.points + WhatsNew71.pointsBn).all { it.isNotBlank() })
    check("whats new 71 multi-job point", WhatsNew71.points.any { it.contains("8765") && it.contains("8772") })
    check("v70 stays 7.0.0", AppVersion7.VERSION_NAME == "7.0.0" && AppVersion7.VERSION_CODE == 27)

    // ---- tool files
    val py = File("downloader/download.py")
    val pyText = if (py.exists()) py.readText() else ""
    check("tool version 7.1.0 in download.py", pyText.contains("VERSION = \"7.1.0\""))
    check("tool binds serve port", pyText.contains("--serve-port") && pyText.contains("serve_status"))
    val toolSites = File("downloader/sites.json")
    val appSites = File("app/src/main/res/raw/sites.json")
    check("sites copies exist", toolSites.exists() && appSites.exists())
    if (toolSites.exists() && appSites.exists()) {
        check("sites copies identical", toolSites.readText() == appSites.readText())
        check("sites toolVersion 7.1.0", toolSites.readText().contains("\"toolVersion\": \"7.1.0\""))
    }

    // ---- Termux multi-job ports
    check("ports base", TermuxPorts.BASE == 8765 && TermuxPorts.BASE == TermuxSpec.PORT)
    check("ports slots", TermuxPorts.SLOTS == 8)
    check("ports max", TermuxPorts.MAX == 8772)
    check("port slot 0", TermuxPorts.portFor(0) == 8765)
    check("port slot 1", TermuxPorts.portFor(1) == 8766)
    check("port slot 7", TermuxPorts.portFor(7) == 8772)
    check("port slot clamp low", TermuxPorts.portFor(-5) == 8765)
    check("port slot clamp high", TermuxPorts.portFor(99) == 8772)
    check("port valid low", TermuxPorts.isValid(8765))
    check("port valid high", TermuxPorts.isValid(8772))
    check("port invalid low", !TermuxPorts.isValid(8764))
    check("port invalid high", !TermuxPorts.isValid(8773))
    check("port invalid zero", !TermuxPorts.isValid(0))
    check("slot for port", TermuxPorts.slotFor(8768) == 3)
    check("slot round trip", (0 until TermuxPorts.SLOTS).all { TermuxPorts.slotFor(TermuxPorts.portFor(it)) == it })
    check("choose free base", TermuxPorts.choosePort(emptySet()) == 8765)
    check("choose next free", TermuxPorts.choosePort(setOf(8765)) == 8766)
    check("choose skips used", TermuxPorts.choosePort(setOf(8765, 8766)) == 8767)
    check("choose fills gap", TermuxPorts.choosePort(setOf(8765, 8767)) == 8766)
    check("choose ignores foreign port", TermuxPorts.choosePort(setOf(1234)) == 8765)
    val allPorts = (0 until TermuxPorts.SLOTS).map { TermuxPorts.portFor(it) }.toSet()
    check("choose all busy falls back to base", TermuxPorts.choosePort(allPorts) == 8765)
    check("status url default port", TermuxPorts.statusUrl(8765, "job-abc-0") == "http://127.0.0.1:8765/status?job=job-abc-0")
    check("status url second job port", TermuxPorts.statusUrl(8766, "job-xyz-1") == "http://127.0.0.1:8766/status?job=job-xyz-1")
    check("status url invalid port falls back", TermuxPorts.statusUrl(9999, "job-abc-0") == "http://127.0.0.1:8765/status?job=job-abc-0")
    check("stop url port", TermuxPorts.stopUrl(8768, "job-abc-0") == "http://127.0.0.1:8768/stop?job=job-abc-0")
    check("stop url invalid falls back", TermuxPorts.stopUrl(-1, "job-abc-0") == "http://127.0.0.1:8765/stop?job=job-abc-0")
    check("two jobs get different urls", TermuxPorts.statusUrl(8765, "job-a-0") != TermuxPorts.statusUrl(8766, "job-b-0"))

    // ---- TermuxSpec with port (single-job default stays the same)
    val args0 = TermuxSpec.downloadArgs("https://x.test/v", "audio", "best", "job-abc-0", LangStrings.EN)
    check("default args port 8765", args0.contains("--serve-port") && args0[args0.indexOf("--serve-port") + 1] == "8765")
    val args1 = TermuxSpec.downloadArgs("https://x.test/v", "audio", "best", "job-abc-0", LangStrings.EN, 8766)
    check("port arg 8766", args1[args1.indexOf("--serve-port") + 1] == "8766")
    check("port arg keeps job", args1[args1.indexOf("--job") + 1] == "job-abc-0")
    check("port arg keeps url last", args1.last() == "https://x.test/v")
    val cmd1 = TermuxSpec.downloadCommand("https://x.test/v", "video", "720p", "job-abc-0", LangStrings.BN, 8767)
    check("command has port 8767", cmd1.contains("8767") && cmd1.contains("--serve-port"))
    check("command default port 8765", TermuxSpec.downloadCommand("https://x.test/v", "audio", "best", "job-abc-0", LangStrings.EN).contains("8765"))
    val stop1 = TermuxSpec.stopCommand("job-abc-0", 8768)
    check("stop command uses job port", stop1.contains("127.0.0.1:8768/stop?job=job-abc-0"))
    check("stop command default port", TermuxSpec.stopCommand("job-abc-0").contains("127.0.0.1:8765/stop?job=job-abc-0"))
    val intent1 = TermuxSpec.downloadIntent("https://x.test/v", "audio", "best", "job-abc-0", LangStrings.EN, 8769)
    val intentCmd = (intent1.extras[TermuxSpec.EXTRA_ARGUMENTS] as? List<*>)?.joinToString(" ") ?: ""
    check("intent command has port", intentCmd.contains("8769") && intentCmd.contains("--serve-port"))
    val defCmd = (TermuxSpec.downloadIntent("https://x.test/v", "audio", "best", "job-abc-0", LangStrings.EN).extras[TermuxSpec.EXTRA_ARGUMENTS] as? List<*>)?.joinToString(" ") ?: ""
    check("single job intent default", defCmd.contains("8765"))
    check("intent action run service", intent1.action == TermuxSpec.ACTION_RUN_SERVICE)

    // ---- collage UI data
    check("collage should draw 2", CollageUiMath.shouldDraw(listOf(1L, 2L), false))
    check("collage should draw 4", CollageUiMath.shouldDraw(listOf(1L, 2L, 3L, 4L), false))
    check("collage skip custom cover", !CollageUiMath.shouldDraw(listOf(1L, 2L), true))
    check("collage skip one", !CollageUiMath.shouldDraw(listOf(1L), false))
    check("collage skip empty", !CollageUiMath.shouldDraw(emptyList(), false))
    check("collage skip zeros", !CollageUiMath.shouldDraw(listOf(0L, 0L), false))
    check("collage tile count capped", CollageUiMath.tileCount(listOf(1L, 2L, 3L, 4L, 5L, 6L)) == 4)
    check("collage tile count dedup", CollageUiMath.tileCount(listOf(7L, 7L, 8L)) == 2)
    val s1 = CollageUiMath.slots(1)
    check("slots 1 full", s1.size == 1 && s1[0].contentEquals(floatArrayOf(0f, 0f, 1f, 1f)))
    val s2 = CollageUiMath.slots(2)
    check("slots 2 halves", s2.size == 2 && s2[0].contentEquals(floatArrayOf(0f, 0f, 0.5f, 1f)) && s2[1].contentEquals(floatArrayOf(0.5f, 0f, 1f, 1f)))
    val s3 = CollageUiMath.slots(3)
    check("slots 3 count", s3.size == 3)
    check("slots 3 bottom wide", s3[2].contentEquals(floatArrayOf(0f, 0.5f, 1f, 1f)))
    check("slots 3 all in unit box", s3.all { it[0] >= 0f && it[1] >= 0f && it[2] <= 1f && it[3] <= 1f && it[2] > it[0] && it[3] > it[1] })
    val s4 = CollageUiMath.slots(4)
    check("slots 4 count", s4.size == 4)
    check("slots 4 quadrants", s4[0].contentEquals(floatArrayOf(0f, 0f, 0.5f, 0.5f)) &&
        s4[1].contentEquals(floatArrayOf(0.5f, 0f, 1f, 0.5f)) &&
        s4[2].contentEquals(floatArrayOf(0f, 0.5f, 0.5f, 1f)) &&
        s4[3].contentEquals(floatArrayOf(0.5f, 0.5f, 1f, 1f)))
    var area = 0f
    for (r in s4) area += (r[2] - r[0]) * (r[3] - r[1])
    check("slots 4 cover full area", near(area, 1f))
    check("slots 0 empty", CollageUiMath.slots(0).isEmpty())
    check("slots 9 capped to 4", CollageUiMath.slots(9).size == 4)
    check("slots 2 no overlap", near(s2[0][2], s2[1][0]))
    check("collage key prefix", CollageUiMath.cacheKey(listOf(3L, 1L, 2L)).startsWith("collage:"))
    check("collage key stable order by pick", CollageUiMath.cacheKey(listOf(3L, 1L)) == CollageUiMath.cacheKey(listOf(3L, 1L)))
    check("collage key matches CollageMath", CollageUiMath.cacheKey(listOf(4L, 5L)) == "collage:" + CollageMath.cacheKey(listOf(4L, 5L)))
    check("collage key changes with ids", CollageUiMath.cacheKey(listOf(4L, 5L)) != CollageUiMath.cacheKey(listOf(4L, 6L)))
    check("collage key ignores extra over 4", CollageUiMath.cacheKey(listOf(1L, 2L, 3L, 4L, 9L)) == CollageUiMath.cacheKey(listOf(1L, 2L, 3L, 4L)))

    // ---- render helper rules: morph
    check("morph radius start", near(MorphMath.cornerRadius(12f, 32f, 0f), 12f))
    check("morph radius end", near(MorphMath.cornerRadius(12f, 32f, 1f), 32f))
    check("morph radius mid", near(MorphMath.cornerRadius(12f, 32f, 0.5f), 22f))
    check("morph radius clamp low", near(MorphMath.cornerRadius(12f, 32f, -3f), 12f))
    check("morph radius clamp high", near(MorphMath.cornerRadius(12f, 32f, 4f), 32f))
    val pp = MorphMath.position(0f, 100f, 40f, 220f, 0.5f)
    check("morph pos x", near(pp.first, 20f))
    check("morph pos y", near(pp.second, 160f))
    check("morph pos clamp", MorphMath.position(0f, 0f, 10f, 20f, 2f) == Pair(10f, 20f))
    check("morph scale mid", near(MorphMath.scale(1f, 1.4f, 0.5f), 1.2f))

    // ---- collapse
    check("collapse zero", near(CollapseMath.progress(0, 200), 0f))
    check("collapse half", near(CollapseMath.progress(100, 200), 0.5f))
    check("collapse full", near(CollapseMath.progress(500, 200), 1f))
    check("collapse negative scroll", near(CollapseMath.progress(-40, 200), 0f))
    check("collapse zero distance safe", near(CollapseMath.progress(50, 0), 0f))
    check("collapse title start", near(CollapseMath.titleSize(26f, 18f, 0f), 26f))
    check("collapse title mid", near(CollapseMath.titleSize(26f, 18f, 0.5f), 22f))
    check("collapse title end", near(CollapseMath.titleSize(26f, 18f, 1f), 18f))
    check("collapse title clamp", near(CollapseMath.titleSize(26f, 18f, 5f), 18f))
    check("collapse alpha start", near(CollapseMath.titleAlpha(0f), 1f))
    check("collapse alpha end", near(CollapseMath.titleAlpha(1f), 0.75f))
    check("collapse alpha clamp", near(CollapseMath.titleAlpha(-2f), 1f))

    // ---- scrim
    check("scrim open alpha", near(ScrimMath.alpha(0f), 0.62f))
    check("scrim half alpha", near(ScrimMath.alpha(0.5f), 0.31f))
    check("scrim closed alpha", near(ScrimMath.alpha(1f), 0f))
    check("scrim clamp", near(ScrimMath.alpha(4f), 0f))
    check("scrim height peek", near(ScrimMath.alphaForHeight(0.25f), 0.62f * 0.35f))
    check("scrim height full", near(ScrimMath.alphaForHeight(0.92f), 0.62f))
    check("scrim height mid grows", ScrimMath.alphaForHeight(0.6f) > ScrimMath.alphaForHeight(0.3f))
    check("scrim height clamp", near(ScrimMath.alphaForHeight(2f), 0.62f))

    // ---- bloom
    check("bloom radius", near(BloomMath.radius(200), 164f))
    check("bloom radius min", near(BloomMath.radius(0), 1f))
    check("bloom bitmap size", BloomMath.bitmapSize(256) == 128)
    check("bloom bitmap min", BloomMath.bitmapSize(10) == 32)
    check("bloom bitmap max", BloomMath.bitmapSize(4000) == 256)
    check("bloom alpha normal", BloomMath.alpha(false) == 150)
    check("bloom alpha low power", BloomMath.alpha(true) == 92)
    check("bloom low power lighter", BloomMath.alpha(true) < BloomMath.alpha(false))

    // ---- tab bar translucency
    check("tab alpha dark", near(TabBarMath.barAlpha(true, false), 0.78f))
    check("tab alpha light", near(TabBarMath.barAlpha(false, false), 0.84f))
    check("tab alpha dark low power", near(TabBarMath.barAlpha(true, true), 0.92f))
    check("tab alpha light low power", near(TabBarMath.barAlpha(false, true), 0.94f))
    check("tab alpha valid range", listOf(true, false).all { d -> listOf(true, false).all { l -> val a = TabBarMath.barAlpha(d, l); a in 0.5f..1f } })
    check("tab hairline dark", near(TabBarMath.hairlineAlpha(true), 0.22f))
    check("tab hairline light", near(TabBarMath.hairlineAlpha(false), 0.30f))

    // ---- bilingual table
    check("legacy table covers many strings", LegacyBn.size >= 250)
    check("legacy keys non blank", LegacyBn.map.keys.all { it.isNotBlank() })
    check("legacy values non blank", LegacyBn.map.values.all { it.isNotBlank() })
    check("legacy values differ from keys", LegacyBn.allInBothLanguages)
    check("legacy no em dash", LegacyBn.map.none { it.key.contains('\u2014') || it.value.contains('\u2014') })
    check("legacy values have bangla", LegacyBn.map.values.count { v -> v.any { it.code in 0x0980..0x09FF } } >= LegacyBn.size - 5)
    check("legacy tr english returns original", LegacyBn.tr("Settings", false) == "Settings")
    check("legacy tr english pattern untouched", LegacyBn.tr("12 songs", false) == "12 songs")
    check("legacy tr home", LegacyBn.tr("Home", true) == "হোম")
    check("legacy tr library", LegacyBn.tr("Library", true) == "লাইব্রেরি")
    check("legacy tr settings", LegacyBn.tr("Settings", true) == "সেটিংস")
    check("legacy tr now playing", LegacyBn.tr("Now Playing", true) == "এখন চলছে")
    check("legacy tr queue", LegacyBn.tr("Queue", true) == "সারি")
    check("legacy tr playlist", LegacyBn.tr("Playlists", true) == "প্লেলিস্ট")
    check("legacy tr favorites", LegacyBn.tr("Favorites", true) == "প্রিয় গান")
    check("legacy tr about", LegacyBn.tr("About", true) == "সম্পর্কে")
    check("legacy tr cancel", LegacyBn.tr("Cancel", true) == "বাতিল")
    check("legacy tr unknown unchanged", LegacyBn.tr("Some brand new text", true) == "Some brand new text")
    check("legacy tr empty unchanged", LegacyBn.tr("", true) == "")
    check("legacy pattern songs", LegacyBn.tr("12 songs", true) == "12টি গান")
    check("legacy pattern one song", LegacyBn.tr("1 song", true) == "1টি গান")
    check("legacy pattern playlists", LegacyBn.tr("3 playlists", true) == "3টি প্লেলিস্ট")
    check("legacy pattern folders", LegacyBn.tr("4 folders", true) == "4টি ফোল্ডার")
    check("legacy pattern albums", LegacyBn.tr("5 albums", true) == "5টি অ্যালবাম")
    check("legacy pattern artists", LegacyBn.tr("2 artists", true) == "2জন শিল্পী")
    check("legacy pattern selected", LegacyBn.tr("7 selected", true) == "7টি বাছাই")
    check("legacy pattern plays", LegacyBn.tr("9 plays", true) == "9 বার চালানো")
    check("legacy pattern this week", LegacyBn.tr("This week: 5 songs", true) == "এই সপ্তাহ: 5 songs")
    check("legacy pattern songs left", LegacyBn.tr("3 songs left", true) == "3টি গান বাকি")
    check("legacy pattern unknown numbers", LegacyBn.tr("12 bananas", true) == "12 bananas")
    val xml = File("app/src/main/res/layout/fragment_library.xml")
    check("library title id exists", xml.exists() && xml.readText().contains("library_title"))
    val settingsXml = File("app/src/main/res/layout/fragment_settings.xml")
    check("settings scroll id exists", settingsXml.exists() && settingsXml.readText().contains("settings_scroll"))

    // ---- guide data markers (text check, R not needed on JVM)
    val guide = File("app/src/main/java/com/masud/musicplayer/GuideData.kt")
    val guideText = if (guide.exists()) guide.readText() else ""
    check("guide version follows app 7.3.0", guideText.contains("const val APP_VERSION = \"7.3.0\"") && guideText.contains("const val APP_VERSION = \"" + AppVersion10.VERSION_NAME + "\""))
    check("guide group v7.1", guideText.contains("\"নতুন (v7.1.0)\""))
    check("guide has 5 new v7.1 features", Regex("\"নতুন \\(v7\\.1\\.0\\)\"").findAll(guideText).count() >= 6)
    check("guide mentions collage", guideText.contains("কোলাজ"))
    check("guide mentions multi job", guideText.contains("মাল্টি-জব"))
    check("guide no em dash in v7.1 lines", guideText.lines().filter { it.contains("v7.1") }.none { it.contains('\u2014') })

    // ---- source markers for wiring
    val theme = File("app/src/main/java/com/masud/musicplayer/ThemeManager.kt").readText()
    check("theme calls Localizer", theme.contains("Localizer.apply(root)"))
    check("theme uses glass tab bar", theme.contains("AuroraUi.glassTabBar"))
    check("theme installs bloom", theme.contains("AuroraBloom.forTrack") || theme.contains("AuroraBloom.drawable"))
    val snack = File("app/src/main/java/com/masud/musicplayer/ClaySnack.kt").readText()
    check("snack translates messages", snack.contains("Localizer.text(context, message)"))
    val adapters = File("app/src/main/java/com/masud/musicplayer/Adapters.kt").readText()
    check("row adapter draws collage", adapters.contains("CollageStore.drawable") && adapters.contains("collageIds"))
    val playlistTab = File("app/src/main/java/com/masud/musicplayer/PlaylistTab.kt").readText()
    check("playlist rows carry collage ids", playlistTab.contains("collageIds = p.songIds.toList()"))
    val songList = File("app/src/main/java/com/masud/musicplayer/SongListActivity.kt").readText()
    check("playlist detail header collage", songList.contains("collage:header") && songList.contains("CollageStore.drawable"))
    val bridge = File("app/src/main/java/com/masud/musicplayer/TermuxBridge.kt").readText()
    check("bridge chooses free port", bridge.contains("TermuxPorts.choosePort"))
    check("bridge stores job port", bridge.contains("val port: Int = TermuxSpec.PORT"))
    check("bridge polls job port", bridge.contains("TermuxPorts.statusUrl(safePort, query)"))
    check("bridge stop uses port", bridge.contains("TermuxSpec.stopIntent(jobId, port)"))
    val downloadAct = File("app/src/main/java/com/masud/musicplayer/DownloadActivity.kt").readText()
    check("download polls per job port", downloadAct.contains("TermuxBridge.poll(act, j.id, j.port)"))
    check("download cancels per job port", downloadAct.contains("TermuxBridge.stop(this, job.id, job.port)"))
    val surfaces = File("app/src/main/java/com/masud/musicplayer/Surfaces.kt").readText()
    check("aurora sheen in surfaces", surfaces.contains("Aurora Glass diagonal sheen"))
    check("aurora rim accent", surfaces.contains("p.accent2, 0.34f"))
    val home = File("app/src/main/java/com/masud/musicplayer/HomeTab.kt").readText()
    check("home whats new current", home.contains("WhatsNew73.numberedText()") && home.contains("WhatsNew73.numberedTextBn()"))
    check("home marks current version seen", home.contains("WhatsNew73.VERSION") && home.contains("WhatsNew73.VERSION") )
    val gradle = File("app/build.gradle.kts").readText()
    check("gradle versionCode 30", gradle.contains("versionCode = 30"))
    check("gradle versionName 7.3.0", gradle.contains("versionName = \"7.3.0\""))
    check("gradle dependencies empty", Regex("dependencies\\s*\\{\\s*\\}").containsMatchIn(gradle))

    println("Test80: PASS $pass FAIL $fail")
    if (fail > 0) System.exit(1)
}
