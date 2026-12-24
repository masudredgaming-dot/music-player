import com.masud.musicplayer.*
import org.json.JSONObject
import java.io.File

/** v6.0.0 tests: storage resolver, shared site spec, both languages, sanitizer, quality mapping, link parser, resume maths, preview fallback. */

private var pass = 0
private var fail = 0

private fun check(name: String, ok: Boolean) {
    if (ok) pass++ else { fail++; println("FAIL: $name") }
}

fun main() {
    // ---- version + what's new
    check("v6 name", AppVersion6.VERSION_NAME == "6.0.0")
    check("v6 code", AppVersion6.VERSION_CODE == 26)
    check("v6 ua", AppVersion6.USER_AGENT.contains("6.0.0"))
    check("whats new count", WhatsNew60.points.size == 12)
    check("whats new version", WhatsNew60.VERSION == "6.0.0")
    check("whats new numbered", WhatsNew60.numberedText().startsWith("1. ") && WhatsNew60.numberedText().contains("\n12. "))
    check("whats new no em dash", WhatsNew60.points.none { it.contains('\u2014') })
    check("tool url", AppVersion6.TOOL_URL == "https://github.com/masudredgaming-dot/music-player/tree/main/downloader")

    // ---- shared spec copy match (fails if app copy and downloader/sites.json differ)
    val toolFile = File("downloader/sites.json")
    val appFile = File("app/src/main/res/raw/sites.json")
    check("sites.json tool exists", toolFile.exists())
    check("sites.json app raw exists", appFile.exists())
    val toolText = if (toolFile.exists()) toolFile.readText() else ""
    val appText = if (appFile.exists()) appFile.readText() else "x"
    check("sites.json copy matches app raw", toolText == appText && toolText.isNotEmpty())
    check("sites.json no em dash", !toolText.contains('\u2014'))

    val spec = JSONObject(toolText)
    check("spec version", spec.optInt("specVersion") == 1)
    check("spec github", spec.optString("github") == AppVersion6.TOOL_URL)
    val sites = spec.getJSONArray("sites")
    check("spec site count", sites.length() == Site6.values().size)
    var hostsMatch = true
    for (i in 0 until sites.length()) {
        val o = sites.getJSONObject(i)
        val s = Site6.byKey(o.getString("key"))
        if (s == null) { hostsMatch = false; continue }
        if (o.getString("label") != s.label) hostsMatch = false
        val hosts = o.getJSONArray("hosts")
        val list = ArrayList<String>()
        for (j in 0 until hosts.length()) list.add(hosts.getString(j))
        if (list != s.hosts) hostsMatch = false
    }
    check("spec sites match app enum", hostsMatch)
    val aq = spec.getJSONArray("audioQualities")
    val aqKeys = (0 until aq.length()).map { aq.getJSONObject(it).getString("key") }
    check("audio quality keys", aqKeys == V6Spec.audioQualities)
    val vq = spec.getJSONArray("videoQualities")
    val vqKeys = (0 until vq.length()).map { vq.getJSONObject(it).getString("key") }
    check("video quality keys", vqKeys == V6Spec.videoQualities)
    check("video heights increase", (0 until vq.length()).map { vq.getJSONObject(it).getInt("height") }.let { it == it.sorted() })
    check("audio formats m4a", (0 until aq.length()).all { aq.getJSONObject(it).getString("format") == "m4a" })
    check("ytdlp selectors present", (0 until aq.length()).all { aq.getJSONObject(it).getString("ytdlp").isNotBlank() })
    val errors = spec.getJSONObject("errors")
    check("errors count", errors.length() == V6Spec.errors.size)
    var errMatch = true
    for (key in V6Spec.errors.keys) {
        if (!errors.has(key)) { errMatch = false; continue }
        val o = errors.getJSONObject(key)
        val pair = V6Spec.errors.getValue(key)
        if (o.optString("en") != pair.first || o.optString("bn") != pair.second) errMatch = false
    }
    check("errors match app copy", errMatch)
    val fn = spec.getJSONObject("filename")
    check("filename maxBase", fn.getInt("maxBase") == V6Spec.FILENAME_MAX_BASE)
    check("filename maxPart", fn.getInt("maxPart") == V6Spec.FILENAME_MAX_PART)
    check("filename default title", fn.getString("defaultTitle") == V6Spec.DEFAULT_TITLE)
    check("filename audio ext", fn.getString("audioExt") == V6Spec.AUDIO_EXT)
    check("filename video ext", fn.getString("videoExt") == V6Spec.VIDEO_EXT)

    // ---- languages
    check("language key count", LangStrings.keys.size >= 60)
    var enOk = true
    var bnOk = true
    var differs = true
    for ((k, pair) in LangStrings.keys) {
        if (pair.first.isBlank()) { enOk = false; println("blank en: $k") }
        if (pair.second.isBlank()) { bnOk = false; println("blank bn: $k") }
        if (pair.first == pair.second) { differs = false; println("same text: $k") }
    }
    check("every key has English", enOk)
    check("every key has Bangla", bnOk)
    check("Bangla text differs from English", differs)
    check("EN lookup", LangStrings.t("download_title", LangStrings.EN) == "Download music")
    check("BN lookup", LangStrings.t("download_title", LangStrings.BN) == "গান ডাউনলোড")
    check("unknown key returns key", LangStrings.t("nope", LangStrings.EN) == "nope")
    check("retry placeholder EN", LangStrings.t("retry_resumes", LangStrings.EN).contains("%1\$s") && LangStrings.t("retry_resumes", LangStrings.EN).contains("%2\$s"))
    check("retry placeholder BN", LangStrings.t("retry_resumes", LangStrings.BN).contains("%1\$s") && LangStrings.t("retry_resumes", LangStrings.BN).contains("%2\$s"))
    check("storage error EN", LangStrings.t("storage_fallback", LangStrings.EN) == V6Spec.errors.getValue("storage_fallback").first)
    check("storage error BN", LangStrings.t("storage_fallback", LangStrings.BN) == V6Spec.errors.getValue("storage_fallback").second)
    check("consent error EN", LangStrings.t("consent", LangStrings.EN) == V6Spec.errors.getValue("consent").first)
    check("consent error BN", LangStrings.t("consent", LangStrings.BN) == V6Spec.errors.getValue("consent").second)

    // ---- storage resolver rules
    check("relative legacy Music+", StorageRules.mediaStoreRelative("Music+", 34) == "Music/Music+")
    check("relative blank", StorageRules.mediaStoreRelative("", 34) == "Music/Music+")
    check("relative Music folder", StorageRules.mediaStoreRelative("Music", 34) == "Music")
    check("relative Music/MySongs", StorageRules.mediaStoreRelative("Music/MySongs", 34) == "Music/MySongs")
    check("relative user folder", StorageRules.mediaStoreRelative("MySongs", 34) == "Music/MySongs")
    check("relative already public", StorageRules.mediaStoreRelative("Music/Music+", 34) == "Music/Music+")
    check("relative api 28", StorageRules.mediaStoreRelative("Music+", 28) == "Music+")
    check("relative traversal removed", StorageRules.mediaStoreRelative("../evil", 34) == "Music/evil")
    check("relative illegal chars", StorageRules.mediaStoreRelative("My:Songs?", 34) == "Music/My_Songs_")
    check("plan api 34 no tree", StorageRules.plan(34, false) == listOf(StorageRules.MODE_MEDIASTORE, StorageRules.MODE_APP))
    check("plan api 34 tree", StorageRules.plan(34, true) == listOf(StorageRules.MODE_SAF, StorageRules.MODE_MEDIASTORE, StorageRules.MODE_APP))
    check("plan api 29 tree", StorageRules.plan(29, true) == listOf(StorageRules.MODE_SAF, StorageRules.MODE_MEDIASTORE, StorageRules.MODE_APP))
    check("plan api 28 no tree", StorageRules.plan(28, false) == listOf(StorageRules.MODE_APP))
    check("plan api 28 tree", StorageRules.plan(28, true) == listOf(StorageRules.MODE_SAF, StorageRules.MODE_APP))
    check("plan always has app fallback", (24..34).all { StorageRules.plan(it, true).last() == StorageRules.MODE_APP && StorageRules.plan(it, false).last() == StorageRules.MODE_APP })
    check("app fallback dir", StorageRules.appFallbackDir("/storage/emulated/0/Android/data/x/files/Music") == "/storage/emulated/0/Android/data/x/files/Music/Music+")
    check("app fallback blank base", StorageRules.appFallbackDir(null) == "Music+")
    check("refused primary directory", StorageRules.isFolderRefused("Primary directory Music+ not allowed"))
    check("refused IllegalArgumentException", StorageRules.isFolderRefused("java.lang.IllegalArgumentException: Primary directory"))
    check("refused permission denied", StorageRules.isFolderRefused("EACCES (Permission denied)"))
    check("refused illegalargument", StorageRules.isFolderRefused("IllegalArgumentException"))
    check("not refused network", !StorageRules.isFolderRefused("Network error"))
    check("not refused null", !StorageRules.isFolderRefused(null))

    // ---- resume maths
    check("offset zero", V6ResumeMath.offset(0, 100) == 0L)
    check("offset middle", V6ResumeMath.offset(56, 100) == 56L)
    check("offset clamped", V6ResumeMath.offset(120, 100) == 100L)
    check("offset unknown total", V6ResumeMath.offset(56, -1) == 56L)
    check("offset negative", V6ResumeMath.offset(-5, 100) == 0L)
    check("percent half", V6ResumeMath.percent(50, 100) == 50)
    check("percent unknown", V6ResumeMath.percent(50, 0) == 0)
    check("percent done", V6ResumeMath.percent(100, 100) == 100)
    check("percent over", V6ResumeMath.percent(150, 100) == 100)
    check("remaining", V6ResumeMath.remaining(56, 100) == 44L)
    check("remaining done", V6ResumeMath.remaining(100, 100) == 0L)
    check("remaining unknown", V6ResumeMath.remaining(56, 0) == -1L)
    check("canResume yes", V6ResumeMath.canResume(56, 100))
    check("canResume zero", !V6ResumeMath.canResume(0, 100))
    check("canResume complete", !V6ResumeMath.canResume(100, 100))
    check("canResume unknown total", V6ResumeMath.canResume(56, -1))
    check("eta 0", V6ResumeMath.etaSeconds(50, 100, 0) == 0)
    check("eta 10s", V6ResumeMath.etaSeconds(0, 100, 10) == 10)
    check("eta done", V6ResumeMath.etaSeconds(100, 100, 10) == 0)
    check("eta clamps", V6ResumeMath.etaSeconds(0, Long.MAX_VALUE / 2, 1) == 86_400)

    // ---- link parser for all sites
    check("host youtu.be", LinkDetector.hostOf("https://youtu.be/dQw4w9WgXcQ?t=1") == "youtu.be")
    check("host with port", LinkDetector.hostOf("https://www.youtube.com:443/watch?v=x") == "www.youtube.com")
    check("extract url trims punctuation", LinkDetector.extractUrl("see https://youtu.be/dQw4w9WgXcQ.") == "https://youtu.be/dQw4w9WgXcQ")
    fun site(u: String) = LinkDetector.detect(u)?.site
    check("youtube watch", site("https://www.youtube.com/watch?v=dQw4w9WgXcQ") == Site.YOUTUBE)
    check("youtube shorts", site("https://www.youtube.com/shorts/dQw4w9WgXcQ") == Site.YOUTUBE)
    check("youtube youtu.be", site("https://youtu.be/dQw4w9WgXcQ") == Site.YOUTUBE)
    check("youtube music", site("https://music.youtube.com/watch?v=dQw4w9WgXcQ") == Site.YOUTUBE)
    check("youtube mobile", site("https://m.youtube.com/watch?v=dQw4w9WgXcQ") == Site.YOUTUBE)
    check("youtube id watch", LinkDetector.detect("https://www.youtube.com/watch?v=dQw4w9WgXcQ")?.videoId == "dQw4w9WgXcQ")
    check("youtube id shorts", LinkDetector.detect("https://www.youtube.com/shorts/dQw4w9WgXcQ")?.videoId == "dQw4w9WgXcQ")
    check("youtube no id", LinkDetector.detect("https://www.youtube.com/")?.videoId == null)
    check("facebook watch", site("https://www.facebook.com/watch/?v=1234567890") == Site.FACEBOOK)
    check("facebook reel", site("https://www.facebook.com/reel/1234567890") == Site.FACEBOOK)
    check("facebook fb.watch", site("https://fb.watch/abc/") == Site.FACEBOOK)
    check("facebook m", site("https://m.facebook.com/story.php?story_fbid=1234567890") == Site.FACEBOOK)
    check("facebook ids", LinkDetector.facebookIds("https://www.facebook.com/watch/?v=1234567890") == listOf("1234567890"))
    check("instagram reel", site("https://www.instagram.com/reel/XYZ123/") == Site.INSTAGRAM)
    check("instagram post", site("https://www.instagram.com/p/XYZ123/") == Site.INSTAGRAM)
    check("instagram shortcode", LinkDetector.instagramShortcode("https://www.instagram.com/reel/XYZ123/") == "XYZ123")
    check("tiktok video", site("https://www.tiktok.com/@u/video/123456789012") == Site.TIKTOK)
    check("tiktok short", site("https://vm.tiktok.com/ZMabc/") == Site.TIKTOK)
    check("tiktok vt", site("https://vt.tiktok.com/ZSabc/") == Site.TIKTOK)
    check("tiktok id", LinkDetector.tiktokId("https://www.tiktok.com/@u/video/123456789012") == "123456789012")
    check("x status", site("https://x.com/user/status/12345") == Site.X)
    check("twitter status", site("https://twitter.com/user/status/12345") == Site.X)
    check("t.co", site("https://t.co/abc") == Site.X)
    check("tweet id", LinkDetector.tweetId("https://x.com/user/status/12345") == "12345")
    check("soundcloud", site("https://soundcloud.com/artist/track") == Site.SOUNDCLOUD)
    check("soundcloud mobile", site("https://m.soundcloud.com/artist/track") == Site.SOUNDCLOUD)
    check("soundcloud short", site("https://snd.sc/abc") == Site.SOUNDCLOUD)
    check("vimeo", site("https://vimeo.com/123456789") == Site.VIMEO)
    check("vimeo player", site("https://player.vimeo.com/video/123456789") == Site.VIMEO)
    check("dailymotion", site("https://www.dailymotion.com/video/x8abcde") == Site.DAILYMOTION)
    check("dailymotion short", site("https://dai.ly/x8abcde") == Site.DAILYMOTION)
    check("direct mp3", site("https://example.com/song.mp3") == Site.DIRECT)
    check("direct mp4 query", LinkDetector.detect("https://example.com/video.mp4?token=1")?.directExt == "mp4")
    check("direct m4a", site("https://example.com/a.m4a") == Site.DIRECT)
    check("unknown page", site("https://example.com/page") == Site.UNKNOWN)
    check("not a link", LinkDetector.detect("hello world") == null)
    check("lookalike host rejected", site("https://notyoutube.com/watch?v=dQw4w9WgXcQ") == Site.UNKNOWN)

    // ---- filename sanitizer + quality mapping
    check("file title - artist", FormatPicker.fileName("Song", "Artist", "m4a") == "Song - Artist.m4a")
    check("file no artist", FormatPicker.fileName("Song", "", "m4a") == "Song.m4a")
    check("file unknown artist", FormatPicker.fileName("Song", "<unknown>", "mp3") == "Song.mp3")
    check("file illegal chars", !FormatPicker.fileName("a/b:c*d?e\"f<g>h|i", "", "m4a").dropLast(4).any { it in "\\/:*?\"<>|" })
    check("file blank title", FormatPicker.fileName("", "", "m4a") == "Audio.m4a")
    check("file length limit", FormatPicker.fileName("x".repeat(200), "y".repeat(200), "m4a").length <= 90)
    check("mime m4a", FormatPicker.mimeForExt("m4a") == "audio/mp4")
    check("mime mp3", FormatPicker.mimeForExt("mp3") == "audio/mpeg")
    check("ext from audio/mp4", FormatPicker.extForMime("audio/mp4") == "m4a")
    check("ext from audio/mpeg", FormatPicker.extForMime("audio/mpeg") == "mp3")
    check("content range", FormatPicker.totalFromContentRange("bytes 0-0/6300000") == 6_300_000L)
    check("content range bad", FormatPicker.totalFromContentRange("bytes 0-0/*") == -1L)
    val formats = listOf(
        MediaFormat(140, "audio/mp4", 128_000, "https://x/140", 1_000_000),
        MediaFormat(139, "audio/mp4", 48_000, "https://x/139", 400_000),
        MediaFormat(251, "audio/webm", 160_000, "https://x/251", 1_200_000)
    )
    check("pick BEST m4a", FormatPicker.pick(formats, AudioQuality.BEST)?.itag == 140)
    check("pick AAC near 128", FormatPicker.pick(formats, AudioQuality.AAC)?.itag == 140)
    check("pick SMALL low", FormatPicker.pick(formats, AudioQuality.SMALL)?.itag == 139)
    check("pick empty", FormatPicker.pick(emptyList(), AudioQuality.BEST) == null)
    check("pick ignores blank url", FormatPicker.pick(listOf(MediaFormat(1, "audio/mp4", 128_000, "", 1)), AudioQuality.BEST) == null)
    check("pick prefers plain over n-protected", FormatPicker.pick(listOf(
        MediaFormat(1, "audio/mp4", 128_000, "u1", 1, true),
        MediaFormat(2, "audio/mp4", 96_000, "u2", 1, false)
    ), AudioQuality.BEST)?.itag == 2)

    // ---- link preview fallback
    val pj = LinkPreviewMath.fromJson("{\"title\":\"Real Song\",\"thumbnail_url\":\"https://i.ytimg.com/x.jpg\",\"duration\":215}", "Fallback", "YouTube")
    check("preview json title", pj?.title == "Real Song")
    check("preview json thumb", pj?.thumbnailUrl == "https://i.ytimg.com/x.jpg")
    check("preview json duration", pj?.durationSec == 215)
    check("preview json network", pj?.fromNetwork == true)
    check("preview json bad", LinkPreviewMath.fromJson("not json", "Fallback", "YouTube") == null)
    check("preview json empty", LinkPreviewMath.fromJson("{}", "Fallback", "YouTube") == null)
    val pf = LinkPreviewMath.fallback("https://example.com/a.mp3", "  ", "Direct media link")
    check("preview fallback title", pf.title == "Audio")
    check("preview fallback honest", !pf.fromNetwork && pf.thumbnailUrl.isEmpty() && pf.durationSec == 0)
    val pf2 = LinkPreviewMath.fallback("https://example.com/a.mp3", "My Song", "Direct media link")
    check("preview fallback keeps title", pf2.title == "My Song")
    check("duration format 0", LinkPreviewMath.formatDuration(0) == "")
    check("duration format 215", LinkPreviewMath.formatDuration(215) == "3:35")
    check("duration format 60", LinkPreviewMath.formatDuration(60) == "1:00")

    println("Test60: PASS $pass FAIL $fail")
    if (fail > 0) System.exit(1)
}
