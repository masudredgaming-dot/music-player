import com.masud.musicplayer.*
import java.io.File

/**
 * v7.4.0 tests: version, automatic download setup state machine, auto-start decisions,
 * Termux mode and link handoff, the one-tap setup and server commands (same as sites.json),
 * the guide strings in English and Bangla, the new language keys and the wiring markers.
 */

private var pass = 0
private var fail = 0

private fun check(name: String, ok: Boolean) {
    if (ok) pass++ else { fail++; println("FAIL: $name") }
}

fun main() {
    // ---- version
    check("v74 name", AppVersion11.VERSION_NAME == "7.4.0")
    check("v74 code", AppVersion11.VERSION_CODE == 31)
    check("v74 ua", AppVersion11.USER_AGENT.contains("7.4.0"))
    check("v74 tool url", AppVersion11.TOOL_URL == AppVersion6.TOOL_URL)
    check("v74 downloader stays 7.1.0", AppVersion11.DOWNLOADER_VERSION == "7.1.0")
    check("v73 stays 7.3.0/30", AppVersion10.VERSION_NAME == "7.3.0" && AppVersion10.VERSION_CODE == 30)
    check("whats new 74 count", WhatsNew74.points.size == 12)
    check("whats new 74 bn count", WhatsNew74.pointsBn.size == 12)
    check("whats new 74 version", WhatsNew74.VERSION == "7.4.0")
    check("whats new 74 non blank", (WhatsNew74.points + WhatsNew74.pointsBn).all { it.isNotBlank() })
    check("whats new 74 bn differs", WhatsNew74.points.indices.all { WhatsNew74.points[it] != WhatsNew74.pointsBn[it] })
    check("whats new 74 bn has bangla", WhatsNew74.pointsBn.all { s -> s.any { it.code in 0x0980..0x09FF } })
    check("whats new 74 no em dash", (WhatsNew74.points + WhatsNew74.pointsBn).none { it.contains('\u2014') })
    check("whats new 74 numbered en", WhatsNew74.numberedText().startsWith("1. ") && WhatsNew74.numberedText().contains("\n12. "))
    check("whats new 74 numbered bn", WhatsNew74.numberedTextBn().startsWith("1. ") && WhatsNew74.numberedTextBn().contains("\n12. "))
    check("whats new 74 mentions auto setup", WhatsNew74.points.first().contains("Auto setup"))

    // ---- setup state machine
    check("state termux missing", AutoSetupMath.state(false, false, false) == AutoSetupMath.TERMUX_MISSING)
    check("state termux missing wins over server", AutoSetupMath.state(false, true, true) == AutoSetupMath.TERMUX_MISSING)
    check("state permission needed", AutoSetupMath.state(true, false, false) == AutoSetupMath.PERMISSION_NEEDED)
    check("state running setup", AutoSetupMath.state(true, true, false) == AutoSetupMath.RUNNING_SETUP)
    check("state ready", AutoSetupMath.state(true, false, true) == AutoSetupMath.READY)
    check("state ready with allowed", AutoSetupMath.state(true, true, true) == AutoSetupMath.READY)
    check("state key missing", AutoSetupMath.stateKey(AutoSetupMath.TERMUX_MISSING) == "auto_setup_chip_missing")
    check("state key permission", AutoSetupMath.stateKey(AutoSetupMath.PERMISSION_NEEDED) == "auto_setup_chip_permission")
    check("state key running", AutoSetupMath.stateKey(AutoSetupMath.RUNNING_SETUP) == "auto_setup_chip_running")
    check("state key ready", AutoSetupMath.stateKey(AutoSetupMath.READY) == "auto_setup_chip_ready")
    check("state key unknown", AutoSetupMath.stateKey("other") == "auto_setup_chip_need")
    check("state keys exist in both languages", listOf(
        AutoSetupMath.TERMUX_MISSING, AutoSetupMath.PERMISSION_NEEDED, AutoSetupMath.RUNNING_SETUP, AutoSetupMath.READY
    ).all { st ->
        val key = AutoSetupMath.stateKey(st)
        LangStrings.keys.containsKey(key) && LangStrings.t(key, "bn") != LangStrings.t(key, "en")
    })

    // ---- auto-start decisions
    check("auto start first time", AutoSetupMath.shouldAutoStart(true, true, false, 1_000_000L, 0L))
    check("auto start after cooldown", AutoSetupMath.shouldAutoStart(true, true, false, 100_000L + AutoSetupMath.COOLDOWN_MS, 100_000L))
    check("auto start blocked inside cooldown", !AutoSetupMath.shouldAutoStart(true, true, false, 100_000L + AutoSetupMath.COOLDOWN_MS - 1, 100_000L))
    check("auto start blocked when server up", !AutoSetupMath.shouldAutoStart(true, true, true, 1_000_000L, 0L))
    check("auto start blocked when not allowed", !AutoSetupMath.shouldAutoStart(true, false, false, 1_000_000L, 0L))
    check("auto start blocked when termux missing", !AutoSetupMath.shouldAutoStart(false, true, false, 1_000_000L, 0L))
    check("auto start clock skew allowed", AutoSetupMath.shouldAutoStart(true, true, false, 50_000L, 100_000L))
    check("cooldown is 20s", AutoSetupMath.COOLDOWN_MS == 20_000L)
    check("probe timeout small", AutoSetupMath.PROBE_TIMEOUT_MS in 200..2000)
    check("server url port 8765", AutoSetupMath.SERVER_URL == "http://127.0.0.1:8765/")
    check("server marker", AutoSetupMath.SERVER_MARKER == "Music Player Downloader")

    // ---- termux mode and link handoff
    check("use termux when allowed", AutoSetupMath.shouldUseTermux(true, true, false, false))
    check("use termux when server up", AutoSetupMath.shouldUseTermux(true, false, true, false))
    check("in-app when forced", !AutoSetupMath.shouldUseTermux(true, true, true, true))
    check("in-app when termux missing", !AutoSetupMath.shouldUseTermux(false, true, true, false))
    check("in-app when no permission yet", !AutoSetupMath.shouldUseTermux(true, false, false, false))
    check("handoff audio best", AutoSetupMath.handoffPlan(false, "720", "BEST") == ("audio" to "BEST"))
    check("handoff audio keeps in-app quality", AutoSetupMath.handoffPlan(false, "1080", "AAC_128") == ("audio" to "AAC_128"))
    check("handoff video 720", AutoSetupMath.handoffPlan(true, "720", "BEST") == ("video" to "720"))
    check("handoff video 1440", AutoSetupMath.handoffPlan(true, "1440", "BEST") == ("video" to "1440"))
    check("handoff video invalid falls back", AutoSetupMath.handoffPlan(true, "999", "BEST") == ("video" to V6Spec.videoQualities.last()))
    check("handoff video list has 144p", V6Spec.videoQualities.first() == "144")
    check("handoff video list has 1440p", V6Spec.videoQualities.last() == "1440")
    val (hk, hq) = AutoSetupMath.handoffPlan(true, "720", "BEST")
    val args = TermuxSpec.downloadArgs("https://youtu.be/abc", hk, hq, "job-abc-0", "en", 8765)
    check("handoff args carry kind and quality", args.contains("--video") && args.contains("720"))

    // ---- commands
    val setup = AutoSetupMath.SETUP_COMMAND
    check("setup has allow external apps", setup.contains("allow-external-apps = true"))
    check("setup writes termux properties", setup.contains("/data/data/com.termux/files/home/.termux/termux.properties"))
    check("setup reloads settings", setup.contains("termux-reload-settings"))
    check("setup checks python", setup.contains("command -v python3"))
    check("setup installs python and git", setup.contains("pkg install -y python git"))
    check("setup asks storage", setup.contains("termux-setup-storage"))
    check("setup clones tool", setup.contains("git clone --depth 1 https://github.com/masudredgaming-dot/music-player"))
    check("setup clones into install dir", setup.contains(TermuxSpec.INSTALL_DIR))
    check("setup runs install.sh", setup.contains(TermuxSpec.INSTALL_DIR + "/downloader/install.sh"))
    check("setup starts status server", setup.contains("--serve-port 8765") && setup.contains("--status-dir " + TermuxSpec.STATUS_DIR))
    check("setup uses python3 tool", setup.contains("python3 " + TermuxSpec.SCRIPT))
    check("setup runs in background quietly", setup.contains(">/dev/null 2>&1 &)"))
    check("setup no dollar expansion needed", !setup.contains('$'))
    check("server command starts only server", AutoSetupMath.SERVER_COMMAND.contains("--serve-port 8765") && !AutoSetupMath.SERVER_COMMAND.contains("git clone"))
    check("server command checks script", AutoSetupMath.SERVER_COMMAND.contains("[ -f " + TermuxSpec.SCRIPT + " ]"))
    check("server command has no install", !AutoSetupMath.SERVER_COMMAND.contains("pkg install") && !AutoSetupMath.SERVER_COMMAND.contains("install.sh"))
    check("setup includes server command", setup.contains(AutoSetupMath.SERVER_COMMAND))
    check("setup differs from server", AutoSetupMath.SETUP_COMMAND != AutoSetupMath.SERVER_COMMAND)
    check("termux spec setup follows v74 command", TermuxSpec.SETUP_COMMAND == AutoSetupMath.SETUP_COMMAND)
    val setupIntent = AutoSetupMath.setupIntent()
    check("setup intent action", setupIntent.action == TermuxSpec.ACTION_RUN_SERVICE)
    check("setup intent path bash", setupIntent.extras[TermuxSpec.EXTRA_PATH] == TermuxSpec.SHELL)
    check("setup intent runs setup command", (setupIntent.extras[TermuxSpec.EXTRA_ARGUMENTS] as List<*>).contains(AutoSetupMath.SETUP_COMMAND))
    check("setup intent background", setupIntent.extras[TermuxSpec.EXTRA_BACKGROUND] == true)
    val serverIntent = AutoSetupMath.serverIntent()
    check("server intent runs server command", (serverIntent.extras[TermuxSpec.EXTRA_ARGUMENTS] as List<*>).contains(AutoSetupMath.SERVER_COMMAND))
    check("server intent background", serverIntent.extras[TermuxSpec.EXTRA_BACKGROUND] == true)
    check("setup intent differs from server intent",
        (setupIntent.extras[TermuxSpec.EXTRA_ARGUMENTS] as List<*>) != (serverIntent.extras[TermuxSpec.EXTRA_ARGUMENTS] as List<*>))

    // ---- sites.json shares the setup command byte for byte in both copies
    val appSites = File("app/src/main/res/raw/sites.json").readText()
    val toolSites = File("downloader/sites.json").readText()
    check("sites copies identical", appSites == toolSites)
    val spec = org.json.JSONObject(appSites)
    val tm = spec.optJSONObject("termux")
    check("sites setup command matches v74", tm != null && tm.optString("setupCommand") == AutoSetupMath.SETUP_COMMAND)
    check("sites port 8765", tm != null && tm.optInt("port") == 8765)
    check("sites setup command has server start", tm != null && tm.optString("setupCommand").contains("--serve-port 8765"))

    // ---- language keys and guide strings
    val extra = V10Extra.keys
    check("v10 extra key count", extra.size >= 18)
    check("v10 extra keys non blank", extra.all { it.key.isNotBlank() && it.value.first.isNotBlank() && it.value.second.isNotBlank() })
    check("v10 extra en differs from bn", extra.all { it.value.first != it.value.second })
    check("v10 extra bn has bangla", extra.values.all { v -> v.second.any { it.code in 0x0980..0x09FF } })
    check("v10 extra no em dash", extra.none { it.value.first.contains('\u2014') || it.value.second.contains('\u2014') })
    check("lang strings include v74 keys", extra.keys.all { LangStrings.keys.containsKey(it) })
    check("lang t auto setup en", LangStrings.t("auto_setup", "en") == "Auto setup")
    check("lang t auto setup bn", LangStrings.t("auto_setup", "bn") == "অটো সেটআপ")
    check("lang t chip ready", LangStrings.t("auto_setup_chip_ready", "en") == "Downloader ready" && LangStrings.t("auto_setup_chip_ready", "bn") == "ডাউনলোডার প্রস্তুত")
    check("lang t guide title en", LangStrings.t("guide_title", "en") == "How download works")
    check("lang t guide title bn has bangla", LangStrings.t("guide_title", "bn").any { it.code in 0x0980..0x09FF })
    val gEn = AutoSetupMath.guideSteps(false)
    val gBn = AutoSetupMath.guideSteps(true)
    check("guide en 3 steps", gEn.contains("1. ") && gEn.contains("2. ") && gEn.contains("3. "))
    check("guide bn 3 steps", gBn.contains("১.") && gBn.contains("২.") && gBn.contains("৩."))
    check("guide en differs from bn", gEn != gBn)
    check("guide bn has bangla", gBn.any { it.code in 0x0980..0x09FF })
    check("guide en mentions paste and download", gEn.contains("Paste a link") && gEn.contains("Tap Download"))
    check("guide en mentions Music+ folder", gEn.contains("Music+"))
    check("guide en mentions Termux once", gEn.contains("Termux"))
    check("guide en mentions auto setup fallback", gEn.contains("Auto setup") && gEn.contains("Copy setup command"))
    check("guide bn mentions Termux and Music+", gBn.contains("Termux") && gBn.contains("Music+"))
    check("guide bn mentions copy fallback", gBn.contains("Copy"))
    check("guide no em dash", !gEn.contains('\u2014') && !gBn.contains('\u2014'))

    // ---- wiring markers
    val auto = File("app/src/main/java/com/masud/musicplayer/AutoSetup.kt").readText()
    check("auto setup file exists", auto.contains("object AutoSetupManager"))
    check("auto setup probes server", auto.contains("fun probeServer()") && auto.contains("AutoSetupMath.SERVER_MARKER"))
    check("auto setup runs setup intent", auto.contains("AutoSetupMath.setupIntent()"))
    check("auto setup runs server intent", auto.contains("AutoSetupMath.serverIntent()"))
    check("auto setup marks connected", auto.contains("TermuxBridge.markConnected(app)"))
    check("auto setup uses cooldown rule", auto.contains("AutoSetupMath.shouldAutoStart(") && auto.contains("lastServerAttempt"))
    check("auto setup copies command on first try", auto.contains("AutoSetupMath.SETUP_COMMAND") && auto.contains("onCopied()"))
    check("auto setup polls until ready", auto.contains("180_000L") && auto.contains("probeServer()"))
    check("auto setup uses background thread", auto.contains("AppExecutors.bg"))
    val dl = File("app/src/main/java/com/masud/musicplayer/DownloadActivity.kt").readText()
    check("download has auto chip", dl.contains("autoChip") && dl.contains("auto_setup_chip_need"))
    check("download has auto setup button", dl.contains("startAutoSetup()") && dl.contains("t(\"auto_setup\")"))
    check("download has guide button", dl.contains("showDownloadGuide()") && dl.contains("t(\"how_download_works\")"))
    check("download guide uses steps and copy", dl.contains("AutoSetupMath.guideSteps(Lang.isBangla(this))") && dl.contains("t(\"guide_copy\")"))
    check("download auto starts on open", dl.contains("refreshAutoSetup()") && dl.contains("AutoSetupManager.autoStartIfPossible"))
    check("download one tap setup", dl.contains("AutoSetupManager.runAutoSetup("))
    check("download handoff uses plan", dl.contains("AutoSetupMath.handoffPlan(termuxMode && termuxKind == \"video\", termuxQuality, quality.name)"))
    check("download auto switches termux mode", dl.contains("state == AutoSetupMath.READY && !termuxMode && !userForcedInApp") && dl.contains("auto_setup_auto_on"))
    check("download tracks in-app choice", dl.contains("userForcedInApp = true"))
    check("download missing termux offers get termux", dl.contains("AutoSetupMath.TERMUX_MISSING") && dl.contains("termux_get_termux"))
    check("download keeps live progress", dl.contains("TermuxBridge.poll(") && dl.contains("TermuxBridge.send("))
    val main = File("app/src/main/java/com/masud/musicplayer/MainActivity.kt").readText()
    check("main auto starts on app open", main.contains("AutoSetupManager.autoStartIfPossible(this, null)"))
    val v7 = File("app/src/main/java/com/masud/musicplayer/V7Core.kt").readText()
    check("v7 setup follows auto setup", v7.contains("val SETUP_COMMAND: String = AutoSetupMath.SETUP_COMMAND"))
    val v6 = File("app/src/main/java/com/masud/musicplayer/V6Core.kt").readText()
    check("lang includes v10 keys", v6.contains("+ V10Extra.keys"))

    // ---- docs and version markers
    val gradle = File("app/build.gradle.kts").readText()
    check("gradle versionCode 31", gradle.contains("versionCode = 31"))
    check("gradle versionName 7.4.0", gradle.contains("versionName = \"7.4.0\""))
    check("gradle dependencies empty", Regex("dependencies\\s*\\{\\s*\\}").containsMatchIn(gradle))
    val guide = File("app/src/main/java/com/masud/musicplayer/GuideData.kt").readText()
    check("guide version 7.4.0", guide.contains("const val APP_VERSION = \"7.4.0\""))
    check("guide group v7.4", guide.contains("\"নতুন (v7.4.0)\""))
    check("guide v74 features", guide.contains("\"autosetup_v74\"") && guide.contains("\"autostart_v74\"") && guide.contains("\"guide_v74\""))
    val home = File("app/src/main/java/com/masud/musicplayer/HomeTab.kt").readText()
    check("home whats new 7.4", home.contains("WhatsNew74.numberedText()") && home.contains("WhatsNew74.numberedTextBn()") && home.contains("WhatsNew74.VERSION"))
    val about = File("app/src/main/java/com/masud/musicplayer/SettingsTab.kt").readText()
    check("about mentions 7.4.0", about.contains("New in v7.4.0"))
    val checker = File("app/src/main/java/com/masud/musicplayer/UpdateChecker.kt").readText()
    check("checker uses v74 user agent", checker.contains("AppVersion11.USER_AGENT"))
    val readme = File("README.md").readText()
    check("readme has 7.4 section", readme.contains("What is new in 7.4.0"))
    check("readme has auto setup steps", readme.contains("Auto setup"))
    val report = File("BUILD-REPORT.txt").readText()
    check("report has 7.4 section", report.contains("VERSION 7.4.0 (versionCode 31)"))
    val security = File("SECURITY.md").readText()
    check("security mentions 7.4.0", security.contains("7.4.0"))
    check("no em dash in readme 7.4 intro", !readme.substringAfter("What is new in 7.4.0").substringBefore("## What is new in 7.3.0").contains('\u2014'))

    println("Test110: PASS $pass FAIL $fail")
    if (fail > 0) System.exit(1)
}
