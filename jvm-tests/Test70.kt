import com.masud.musicplayer.*
import org.json.JSONObject
import java.io.File

/** v7.0.0 tests: Termux bridge, job ids, status JSON, formatting, fallback messages, video mapping, sites.json, languages, collage, lyrics, streak, tokens. */

private var pass = 0
private var fail = 0

private fun check(name: String, ok: Boolean) {
    if (ok) pass++ else { fail++; println("FAIL: $name") }
}

fun main() {
    // ---- version + what's new
    check("v7 name", AppVersion7.VERSION_NAME == "7.0.0")
    check("v7 code", AppVersion7.VERSION_CODE == 27)
    check("v7 ua", AppVersion7.USER_AGENT.contains("7.0.0"))
    check("v7 downloader version", AppVersion7.DOWNLOADER_VERSION == "7.0.0")
    check("v7 tool url", AppVersion7.TOOL_URL == AppVersion6.TOOL_URL)
    check("whats new count", WhatsNew70.points.size == 12)
    check("whats new version", WhatsNew70.VERSION == "7.0.0")
    check("whats new numbered", WhatsNew70.numberedText().startsWith("1. ") && WhatsNew70.numberedText().contains("\n12. "))
    check("whats new no em dash", WhatsNew70.points.none { it.contains('\u2014') })
    check("whats new mentions termux", WhatsNew70.points.first().contains("Termux"))
    check("v6 still 6.0.0", AppVersion6.VERSION_NAME == "6.0.0" && AppVersion6.VERSION_CODE == 26)

    // ---- shared sites.json copy
    val toolFile = File("downloader/sites.json")
    val appFile = File("app/src/main/res/raw/sites.json")
    check("sites tool exists", toolFile.exists())
    check("sites app exists", appFile.exists())
    val toolText = if (toolFile.exists()) toolFile.readText() else ""
    val appText = if (appFile.exists()) appFile.readText() else "x"
    check("sites.json copy matches app raw", toolText == appText && toolText.isNotEmpty())
    check("sites no em dash", !toolText.contains('\u2014'))
    val spec = JSONObject(toolText)
    check("sites toolVersion follows tool 7.1.0", spec.optString("toolVersion") == "7.1.0" && spec.optString("toolVersion") == AppVersion8.DOWNLOADER_VERSION)
    val termux = spec.optJSONObject("termux")
    check("termux block exists", termux != null)
    if (termux != null) {
        check("termux port matches", termux.optInt("port") == TermuxSpec.PORT && TermuxSpec.PORT == 8765)
        check("termux jobPattern matches", termux.optString("jobPattern") == TermuxSpec.JOB_PATTERN)
        check("termux script", termux.optString("script").endsWith("downloader/download.py"))
        check("termux statusDir", termux.optString("statusDir").endsWith(".music-player-status"))
        check("termux outDir", termux.optString("outDir").endsWith("storage/shared/Music/Music+"))
        check("termux appOutDir", termux.optString("appOutDir").contains("com.masud.musicplayer"))
        check("termux setup command matches", termux.optString("setupCommand") == TermuxSpec.SETUP_COMMAND)
        check("termux setup has allow-external-apps", TermuxSpec.SETUP_COMMAND.contains("allow-external-apps = true"))
        check("termux setup has reload", TermuxSpec.SETUP_COMMAND.contains("termux-reload-settings"))
        val msgs = termux.optJSONObject("messages")
        check("termux messages exist", msgs != null)
        if (msgs != null) {
            check("termux message count", msgs.length() == V7Spec.messages.size)
            var allMatch = true
            for ((key, pair) in V7Spec.messages) {
                val o = msgs.optJSONObject(key)
                if (o == null || o.optString("en") != pair.first || o.optString("bn") != pair.second) {
                    allMatch = false
                    println("termux message mismatch: $key")
                }
            }
            check("termux messages match app", allMatch)
            check("termux msg keys in LangStrings", V7Spec.messages.keys.all { LangStrings.keys.containsKey(it) })
        }
    }
    val siteKeys = spec.getJSONArray("sites").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("key") } }
    check("sites cover every video host too", siteKeys.containsAll(listOf("YOUTUBE", "VIMEO", "DAILYMOTION")))
    val vq = spec.getJSONArray("videoQualities").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("key") } }
    check("video keys still 144..1440", vq == listOf("144", "240", "360", "480", "720", "1080", "1440"))

    // ---- language keys: every key in both languages
    var enOk = true
    var bnOk = true
    var differ = true
    for ((k, pair) in LangStrings.keys) {
        if (pair.first.isBlank()) { enOk = false; println("blank en: $k") }
        if (pair.second.isBlank()) { bnOk = false; println("blank bn: $k") }
        if (pair.first == pair.second) { differ = false; println("same text: $k") }
    }
    check("every language key has English", enOk)
    check("every language key has Bangla", bnOk)
    check("Bangla differs from English", differ)
    check("v7 key count", V7Extra.keys.size >= 30)
    check("all v7 keys merged", V7Extra.keys.keys.all { LangStrings.keys.containsKey(it) })
    check("v7 EN lookup", LangStrings.t("termux_title", LangStrings.EN) == "Termux download (background)")
    check("v7 BN lookup", LangStrings.t("termux_title", LangStrings.BN) == "টার্মাক্স ডাউনলোড (ব্যাকগ্রাউন্ড)")
    check("v7 new_v7 EN", LangStrings.t("new_v7", LangStrings.EN) == "New in v7.0.0")
    check("v7 new_v7 BN", LangStrings.t("new_v7", LangStrings.BN) == "নতুন (v7.0.0)")
    check("v7 keys no em dash", V7Extra.keys.values.none { it.first.contains('\u2014') || it.second.contains('\u2014') })

    // ---- fallback messages
    val notInstalled = V7Spec.messages.getValue("termux_not_installed")
    check("fallback EN mentions Termux", notInstalled.first.contains("Termux is not installed"))
    check("fallback EN offers in-app", notInstalled.first.contains("in-app downloader"))
    check("fallback BN differs", notInstalled.second != notInstalled.first && notInstalled.second.contains("Termux"))
    check("fallback denied EN", V7Spec.messages.getValue("termux_permission_denied").first.contains("allow-external-apps"))
    check("fallback send failed EN", V7Spec.messages.getValue("termux_send_failed").first.contains("in-app download"))
    check("fallback LangStrings matches V7Spec", LangStrings.t("termux_not_installed", LangStrings.EN) == notInstalled.first &&
        LangStrings.t("termux_not_installed", LangStrings.BN) == notInstalled.second)
    check("termux running EN", LangStrings.t("termux_running", LangStrings.EN) == "Running in Termux")
    check("termux running BN", LangStrings.t("termux_running", LangStrings.BN) == "টার্মাক্সে চলছে")

    // ---- Termux intent + escaping
    val intent = TermuxSpec.downloadIntent("https://youtu.be/dQw4w9WgXcQ", "audio", "AAC", "job-abc-0", "en")
    check("intent action", intent.action == "com.termux.RUN_COMMAND" && TermuxSpec.ACTION_RUN_SERVICE == "com.termux.RUN_COMMAND")
    check("intent component", intent.component == "com.termux/.app.RunCommandService")
    check("intent service extra", intent.extras[TermuxSpec.EXTRA_SERVICE] == TermuxSpec.SERVICE_COMPONENT)
    check("intent path extra", intent.extras[TermuxSpec.EXTRA_PATH] == "/data/data/com.termux/files/usr/bin/bash")
    check("intent workdir extra", intent.extras[TermuxSpec.EXTRA_WORKDIR] == "/data/data/com.termux/files/home")
    check("intent background true", intent.extras[TermuxSpec.EXTRA_BACKGROUND] == true)
    check("intent session keep running", intent.extras[TermuxSpec.EXTRA_SESSION_ACTION] == "1")
    check("intent permission", TermuxSpec.PERMISSION == "com.termux.permission.RUN_COMMAND")
    @Suppress("UNCHECKED_CAST")
    val args = intent.extras[TermuxSpec.EXTRA_ARGUMENTS] as List<String>
    check("intent args shape", args.size == 2 && args[0] == "-lc")
    check("intent command starts python3", args[1].startsWith("python3 "))
    check("intent command has job", args[1].contains("--job job-abc-0"))
    check("intent command has serve port", args[1].contains("--serve-port 8765"))
    check("intent command has status dir", args[1].contains("--status-dir /data/data/com.termux/files/home/.music-player-status"))
    check("intent command has audio flag", args[1].contains("--audio AAC"))
    check("intent command has url", args[1].endsWith("https://youtu.be/dQw4w9WgXcQ"))
    check("intent command has out dir", args[1].contains("--out /data/data/com.termux/files/home/storage/shared/Music/Music+"))
    check("intent command has script", args[1].contains("/data/data/com.termux/files/home/music-player-downloader/downloader/download.py"))
    check("intent lang en", args[1].contains("--lang en"))
    check("intent lang bn", TermuxSpec.downloadCommand("https://x.com/a/b", "audio", "BEST", "job-abc-0", "bn").contains("--lang bn"))
    check("quote bare token", TermuxSpec.shellQuote("job-abc-0") == "job-abc-0")
    check("quote path token", TermuxSpec.shellQuote("/data/data/x/y.py") == "/data/data/x/y.py")
    check("quote space", TermuxSpec.shellQuote("a b") == "'a b'")
    check("quote single quote", TermuxSpec.shellQuote("it's") == "'it'\\''s'")
    check("quote semicolon inject", TermuxSpec.shellQuote("a; rm -rf /") == "'a; rm -rf /'")
    check("quote backtick inject", TermuxSpec.shellQuote("`id`") == "'`id`'")
    check("quote dollar no expand", TermuxSpec.shellQuote("\$HOME") == "'\$HOME'")
    check("quote empty", TermuxSpec.shellQuote("") == "''")
    check("quote newline", TermuxSpec.shellQuote("a\nb") == "'a\nb'")
    val evil = TermuxSpec.downloadCommand("https://x.com/a?b=1&c=2", "audio", "BEST", "job-abc-0", "en")
    check("url with query quoted", evil.endsWith("'https://x.com/a?b=1&c=2'"))
    check("url && quoted", TermuxSpec.shellQuote("https://x.com/a&&reboot") == "'https://x.com/a&&reboot'")
    val stop = TermuxSpec.stopIntent("job-abc-0")
    @Suppress("UNCHECKED_CAST")
    val stopArgs = stop.extras[TermuxSpec.EXTRA_ARGUMENTS] as List<String>
    check("stop command has urllib", stopArgs[1].contains("urllib.request"))
    check("stop command url", stopArgs[1].contains("http://127.0.0.1:8765/stop?job=job-abc-0"))
    check("stop is background", stop.extras[TermuxSpec.EXTRA_BACKGROUND] == true)

    // ---- job ids
    val id1 = JobIds.newId(1_700_000_000_000L, 0)
    val id2 = JobIds.newId(1_700_000_000_000L, 1)
    check("job id valid", JobIds.isValid(id1) && JobIds.isValid(id2))
    check("job id length", id1.length in 4..40)
    check("job id distinct", id1 != id2)
    check("job id prefix", id1.startsWith("job-"))
    check("job id null invalid", !JobIds.isValid(null))
    check("job id short invalid", !JobIds.isValid("abc"))
    check("job id space invalid", !JobIds.isValid("job abc"))
    check("job id long invalid", !JobIds.isValid("x".repeat(41)))
    check("job id slash invalid", !JobIds.isValid("job/../x"))
    check("job id clean valid", JobIds.clean("  job-abc-0  ") == "job-abc-0")
    check("job id clean strips bad chars", JobIds.clean("job abc!0") == "jobabc0")
    check("job id clean empty null", JobIds.clean("   ") == null)
    check("job id clean only bad null", JobIds.clean("!!!") == null)
    check("status isJobId", TermuxStatusMath.isJobId("job-abc-0") && !TermuxStatusMath.isJobId("bad job"))

    // ---- status JSON parse
    val full = TermuxStatusMath.parse(
        "{\"job\":\"job-abc-0\",\"state\":\"downloading\",\"percent\":45.6,\"speed\":1258291.2,\"eta\":65," +
            "\"title\":\"Real Song\",\"filename\":\"Real Song.m4a\",\"filepath\":\"/Music/Music+/Real Song.m4a\",\"error\":\"\"}"
    )
    check("parse downloading not null", full != null)
    check("parse job", full?.job == "job-abc-0")
    check("parse state downloading", full?.state == TermuxStatusMath.DOWNLOADING && full?.isActive == true && full?.isFinished == false)
    check("parse percent rounded", full?.percent == 46)
    check("parse speed", full != null && kotlin.math.abs(full.speedBps - 1258291.2) < 0.01)
    check("parse eta", full?.etaSec == 65)
    check("parse title", full?.title == "Real Song")
    check("parse filename", full?.filename == "Real Song.m4a")
    check("parse filepath", full?.filepath == "/Music/Music+/Real Song.m4a")
    check("parse error blank", full?.error == "")
    val done = TermuxStatusMath.parse("{\"state\":\"done\",\"percent\":100,\"filename\":\"Song.m4a\",\"filepath\":\"/x/Song.m4a\",\"title\":\"Song\"}")
    check("parse done", done != null && done.isDone && done.isFinished && !done.isActive && done.percent == 100)
    check("parse done filepath", done?.filepath == "/x/Song.m4a")
    val err = TermuxStatusMath.parse("{\"state\":\"error\",\"error\":\"Network error\"}")
    check("parse error", err != null && err.isError && err.isFinished && err.error == "Network error")
    check("parse error defaults", err?.percent == 0 && err?.speedBps == 0.0 && err?.etaSec == 0 && err?.title == "")
    val paused = TermuxStatusMath.parse("{\"state\":\"paused\",\"percent\":30,\"error\":\"Paused in Termux\"}")
    check("parse paused", paused != null && paused.isPaused && paused.isFinished && paused.percent == 30)
    val minimal = TermuxStatusMath.parse("{\"state\":\"downloading\"}")
    check("parse missing fields defaults", minimal != null && minimal.percent == 0 && minimal.speedBps == 0.0 &&
        minimal.etaSec == 0 && minimal.title.isEmpty() && minimal.filename.isEmpty() && minimal.filepath.isEmpty() &&
        minimal.error.isEmpty() && minimal.job.isEmpty())
    val nulls = TermuxStatusMath.parse("{\"state\":\"downloading\",\"title\":null,\"error\":null,\"percent\":null,\"speed\":null,\"eta\":null}")
    check("parse null fields safe", nulls != null && nulls.title.isEmpty() && nulls.error.isEmpty() && nulls.percent == 0 && nulls.etaSec == 0)
    val stringNums = TermuxStatusMath.parse("{\"state\":\"downloading\",\"percent\":\"55\",\"speed\":\"1024\",\"eta\":\"10\"}")
    check("parse string numbers", stringNums != null && stringNums.percent == 55 && stringNums.etaSec == 10 && stringNums.speedBps == 1024.0)
    check("parse uppercase state", TermuxStatusMath.parse("{\"state\":\"DONE\"}")?.state == "done")
    check("parse clamp percent high", TermuxStatusMath.parse("{\"state\":\"downloading\",\"percent\":250}")?.percent == 100)
    check("parse clamp percent low", TermuxStatusMath.parse("{\"state\":\"downloading\",\"percent\":-20}")?.percent == 0)
    check("parse clamp eta", TermuxStatusMath.parse("{\"state\":\"downloading\",\"eta\":999999}")?.etaSec == 86_400)
    check("parse empty null", TermuxStatusMath.parse("") == null)
    check("parse blank null", TermuxStatusMath.parse("   ") == null)
    check("parse null body null", TermuxStatusMath.parse(null) == null)
    check("parse not json null", TermuxStatusMath.parse("hello") == null)
    check("parse no state null", TermuxStatusMath.parse("{\"percent\":10}") == null)
    check("parse json array null", TermuxStatusMath.parse("[1,2]") == null)

    // ---- percent / speed / ETA formatting
    check("percent 0", TermuxStatusMath.formatPercent(0) == "0%")
    check("percent 46", TermuxStatusMath.formatPercent(46) == "46%")
    check("percent clamp high", TermuxStatusMath.formatPercent(150) == "100%")
    check("percent clamp low", TermuxStatusMath.formatPercent(-3) == "0%")
    check("speed zero empty", TermuxStatusMath.formatSpeed(0.0) == "")
    check("speed negative empty", TermuxStatusMath.formatSpeed(-5.0) == "")
    check("speed bytes", TermuxStatusMath.formatSpeed(500.0) == "500 B/s")
    check("speed kb", TermuxStatusMath.formatSpeed(2048.0) == "2 KB/s")
    check("speed mb", TermuxStatusMath.formatSpeed(1258291.2) == "1.2 MB/s")
    check("eta zero empty", TermuxStatusMath.formatEta(0) == "")
    check("eta negative empty", TermuxStatusMath.formatEta(-5) == "")
    check("eta seconds", TermuxStatusMath.formatEta(45) == "45s")
    check("eta minute", TermuxStatusMath.formatEta(65) == "1m 05s")
    check("eta hour", TermuxStatusMath.formatEta(3660) == "1h 01m")
    check("progress text full", full != null && TermuxStatusMath.progressText(full, "left") == "46% • 1.2 MB/s • 1m 05s left")
    check("progress text no speed", TermuxStatusMath.progressText(TermuxStatus("j", "downloading", 10, 0.0, 0, "", "", "", ""), "left") == "10%")
    check("progress text no label", full != null && TermuxStatusMath.progressText(full, "") == "46% • 1.2 MB/s • 1m 05s")

    // ---- video quality mapping to the tool
    for (key in listOf("144", "240", "360", "480", "720", "1080", "1440")) {
        val cmd = TermuxSpec.downloadCommand("https://youtu.be/x", "video", key, "job-vid-0", "en")
        check("video $key mapped", cmd.contains("--video $key") && !cmd.contains("--audio"))
    }
    check("video default quality unknown", TermuxSpec.downloadArgs("https://youtu.be/x", "video", "9999", "job-vid-0", "en").let { a ->
        val i = a.indexOf("--video"); i >= 0 && a[i + 1] == "1440"
    })
    check("audio unknown defaults BEST", TermuxSpec.downloadArgs("https://youtu.be/x", "audio", "NOPE", "job-aud-0", "en").let { a ->
        val i = a.indexOf("--audio"); i >= 0 && a[i + 1] == "BEST"
    })
    check("audio lowercase uppercased", TermuxSpec.downloadArgs("https://youtu.be/x", "audio", "aac", "job-aud-0", "en").let { a ->
        val i = a.indexOf("--audio"); i >= 0 && a[i + 1] == "AAC"
    })
    check("kind defaults to audio", TermuxSpec.downloadArgs("https://youtu.be/x", "weird", "BEST", "job-aud-0", "en").contains("--audio"))
    check("lang defaults to en", TermuxSpec.downloadArgs("https://youtu.be/x", "audio", "BEST", "job-aud-0", "xx").contains("en"))

    // ---- collage tile picking
    check("collage pick four", CollageMath.pick(listOf(1, 2, 3, 4, 5)) == listOf(1L, 2L, 3L, 4L))
    check("collage pick distinct", CollageMath.pick(listOf(7, 7, 8, 7, 9)) == listOf(7L, 8L, 9L))
    check("collage skips zero", CollageMath.pick(listOf(0, 3, 0, 4)) == listOf(3L, 4L))
    check("collage fewer", CollageMath.pick(listOf(5)) == listOf(5L))
    check("collage empty", CollageMath.pick(emptyList()).isEmpty())
    check("collage max clamp", CollageMath.pick(listOf(1, 2, 3, 4), 99).size == 4)
    check("collage min clamp", CollageMath.pick(listOf(1, 2, 3, 4), 0).size == 1)
    check("collage order kept", CollageMath.pick(listOf(9, 2, 5, 1)) == listOf(9L, 2L, 5L, 1L))
    check("collage cache key", CollageMath.cacheKey(listOf(3, 1, 2, 4, 5)) == "3-1-2-4")
    check("collage cache key empty", CollageMath.cacheKey(emptyList()) == "none")
    check("collage cache key stable", CollageMath.cacheKey(listOf(1, 2)) == CollageMath.cacheKey(listOf(1, 2)))
    check("collage has collage", CollageMath.hasCollage(listOf(1, 2)) && !CollageMath.hasCollage(listOf(1)) && !CollageMath.hasCollage(emptyList()))

    // ---- lyric timing parse + karaoke
    val lrc = "[00:10.00]Line one\n[00:15.50]Line two\n[01:02]Line three\n"
    val lines = Lyrics.parseLrc(lrc)
    check("lrc count", lines.size == 3)
    check("lrc time 1", lines[0].timeMs == 10_000L && lines[0].text == "Line one")
    check("lrc time 2", lines[1].timeMs == 15_500L && lines[1].text == "Line two")
    check("lrc time 3", lines[2].timeMs == 62_000L && lines[2].text == "Line three")
    check("lrc sorted", Lyrics.parseLrc("[00:20.00]B\n[00:10.00]A").map { it.timeMs } == listOf(10_000L, 20_000L))
    check("lrc 3 digit ms", Lyrics.parseLrc("[00:01.500]X")[0].timeMs == 1_500L)
    check("lrc plain lines unsynced", Lyrics.parseLrc("Hello\nWorld").all { it.timeMs == -1L })
    check("lrc empty", Lyrics.parseLrc("").isEmpty())
    val unsync = Lyrics.parseLrc("Just text")
    check("karaoke no timestamps -1", KaraokeMath.activeIndex(unsync, 5000) == -1)
    check("karaoke empty -1", KaraokeMath.activeIndex(emptyList(), 5000) == -1)
    check("karaoke before first -1", KaraokeMath.activeIndex(lines, 9_999) == -1)
    check("karaoke at first", KaraokeMath.activeIndex(lines, 10_000) == 0)
    check("karaoke mid first", KaraokeMath.activeIndex(lines, 12_000) == 0)
    check("karaoke at second", KaraokeMath.activeIndex(lines, 15_500) == 1)
    check("karaoke at last", KaraokeMath.activeIndex(lines, 62_000) == 2)
    check("karaoke after last", KaraokeMath.activeIndex(lines, 90_000) == 2)
    check("karaoke line duration", KaraokeMath.lineDuration(lines, 0) == 5_500L)
    check("karaoke last duration default", KaraokeMath.lineDuration(lines, 2) == KaraokeMath.DEFAULT_LINE_MS)
    check("karaoke bad index duration", KaraokeMath.lineDuration(lines, 9) == 0L)
    check("karaoke fraction start", KaraokeMath.highlightFraction(lines, 0, 10_000) == 0f)
    check("karaoke fraction mid", kotlin.math.abs(KaraokeMath.highlightFraction(lines, 0, 12_750) - 0.5f) < 0.001f)
    check("karaoke fraction end clamps", KaraokeMath.highlightFraction(lines, 0, 20_000) == 1f)
    check("karaoke fraction before start clamps", KaraokeMath.highlightFraction(lines, 0, 5_000) == 0f)
    check("karaoke fraction last line", kotlin.math.abs(KaraokeMath.highlightFraction(lines, 2, 64_000) - 0.5f) < 0.001f)
    check("karaoke fraction bad index", KaraokeMath.highlightFraction(lines, -1, 10_000) == 0f)

    // ---- listening streak
    val t = 20_000L
    check("streak none", StreakMath.current(emptySet(), t) == 0)
    check("streak today only", StreakMath.current(setOf(t), t) == 1)
    check("streak 3 days", StreakMath.current(setOf(t, t - 1, t - 2), t) == 3)
    check("streak keeps yesterday", StreakMath.current(setOf(t - 1, t - 2), t) == 2)
    check("streak broken gap", StreakMath.current(setOf(t, t - 2), t) == 1)
    check("streak old only", StreakMath.current(setOf(t - 5, t - 6), t) == 0)
    check("streak ignores future", StreakMath.current(setOf(t + 1), t) == 0)
    check("best empty", StreakMath.best(emptySet()) == 0)
    check("best single", StreakMath.best(setOf(5, 9)) == 1)
    check("best run", StreakMath.best(setOf(1, 2, 3, 4, 8, 9)) == 4)
    check("best unordered input", StreakMath.best(setOf(10, 3, 4, 5, 7)) == 3)

    // ---- Aurora Glass tokens
    check("aurora name", AuroraGlass.NAME == "Aurora Glass")
    check("aurora version", AuroraGlass.VERSION == "7.0.0")
    check("aurora scales ordered", AuroraGlass.isOrdered())
    check("aurora spacing first 4", AuroraGlass.spacingStep(0) == 4)
    check("aurora spacing clamp", AuroraGlass.spacingStep(99) == AuroraGlass.spacing.last())
    check("aurora radius clamp low", AuroraGlass.radiusStep(-5) == AuroraGlass.radii.first())
    check("aurora type clamp", AuroraGlass.typeStep(99) == AuroraGlass.typeScale.last().toFloat())
    check("aurora accent stops", AuroraGlass.accentStops.size == 3)
    check("aurora default pink first", AuroraGlass.accentStops[0] == 0xFFFF5FB8.toInt())
    check("aurora glass alpha", AuroraGlass.GLASS_ALPHA_DARK < AuroraGlass.GLASS_ALPHA_LIGHT && AuroraGlass.GLASS_ALPHA_DARK > 0f)

    println("Test70: PASS $pass FAIL $fail")
    if (fail > 0) System.exit(1)
}
