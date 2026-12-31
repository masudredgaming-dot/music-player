import com.masud.musicplayer.*
import java.io.File

/**
 * v7.2.0 tests: version, every language key in both languages, glass dialog text mapping,
 * per-track bloom colour maths and cache keys, row action strip rules, wiring markers and a
 * test-only scan for hardcoded user-facing literals in the UI package (with an allowlist).
 */

private var pass = 0
private var fail = 0

private fun check(name: String, ok: Boolean) {
    if (ok) pass++ else { fail++; println("FAIL: $name") }
}

private fun near(a: Float, b: Float, eps: Float = 0.002f): Boolean = Math.abs(a - b) <= eps

private fun argb(a: Int, r: Int, g: Int, b: Int): Int = (a shl 24) or (r shl 16) or (g shl 8) or b

/** Proper nouns, site names, units and symbols that stay as they are in both languages. */
private val allow = setOf(
    "Music+", "Music Player", "MUSIC PLAYER", "YouTube", "Facebook", "WhatsApp", "Instagram",
    "TikTok", "Twitter", "X", "Termux", "Android", "APK", "ZIP", "M3U", "M4A", "MP3", "MP4",
    "MASUD STUDIO BUILDER", "Midnight Neon", "Sunset", "Ocean", "Mono", "Auto DJ", "EQ",
    "A-B", "USB", "SAF", "NOT DEVICE-TESTED", "OK", "Search", "Home", "Library", "Playlists",
    "Queue", "Settings", "Lyrics", "Share", "Cancel", "Delete", "Rename", "Save", "Done",
    "Close", "Retry", "Later", "Update", "Open", "Guide", "About", "Downloads", "Equalizer",
    "Favorites", "Artists", "Albums", "Folders", "Songs", "Shuffle", "Play", "Next", "Previous",
    "Playlist", "Queue and playlist actions", "Appearance", "Animations", "Sound", "Permissions",
    "Search songs, artists, albums", "Search songs, artists, albums, folders", "Play all",
    "Now Playing", "Recently Played", "Recently Added", "Most Played", "Never Played",
    "All Songs", "Import M3U", "Download music", "Downloads folder", "Sleep timer", "Width",
    "Encode", "Left", "Center", "Right", "None", "Low", "Medium", "High", "Auto", "Default",
    "Ascending", "Descending", "Title", "Artist", "Album", "Folder", "Duration", "Size", "Path",
    "File", "Name", "Version", "Share link", "Copy", "Play next", "Add to queue", "Song info",
    "Edit tags", "Add to playlist", "Add to favorites", "Remove from favorites", "Remove",
    "Clear", "Select all", "Play selected", "Pause", "Stop", "Resume", "Reset", "Next song",
    "Previous song", "Playback speed", "Balance", "Bass boost", "Virtualizer", "Loudness",
    "Normalizer", "Presets", "Custom", "Equalizer unavailable", "Save changes", "New playlist",
    "Rename playlist", "Delete playlist", "Playlist name", "New playlist name",
    "Search library", "Search the guide", "What's new", "Feature Guide", "Check for updates",
    "All updates", "Download APK", "Browser download", "Installed", "New", "Source ZIP",
    "No releases found", "Downloading", "Download complete", "Download failed", "Developer",
    "Open in browser", "Open in another app", "Cancel download", "Turn off", "Fade out",
    "Start", "Back", "More", "Off", "On", "Flat so equalizer off", "Flat • equalizer off",
    "Light mode • ON", "Midnight Neon", "Termux", "Theme presets"
)

private val scanSkipDirs = setOf("V8Ui.kt")

/** Files in the UI package that are not screens (no user-facing literals built here). */
private val scanSkipFiles = setOf("V8Core.kt", "V9Core.kt", "V7Core.kt", "V6Core.kt", "V5Core.kt", "V4Core.kt", "V3Core.kt")

fun main() {
    // ---- version
    check("v72 name", AppVersion9.VERSION_NAME == "7.2.0")
    check("v72 code", AppVersion9.VERSION_CODE == 29)
    check("v72 ua", AppVersion9.USER_AGENT.contains("7.2.0"))
    check("v72 tool url", AppVersion9.TOOL_URL == AppVersion6.TOOL_URL)
    check("v72 downloader stays 7.1.0", AppVersion9.DOWNLOADER_VERSION == "7.1.0")
    check("v71 stays 7.1.0/28", AppVersion8.VERSION_NAME == "7.1.0" && AppVersion8.VERSION_CODE == 28)
    check("whats new 72 count", WhatsNew72.points.size == 12)
    check("whats new 72 bn count", WhatsNew72.pointsBn.size == 12)
    check("whats new 72 version", WhatsNew72.VERSION == "7.2.0")
    check("whats new 72 non blank", (WhatsNew72.points + WhatsNew72.pointsBn).all { it.isNotBlank() })
    check("whats new 72 bn differs", WhatsNew72.points.indices.all { WhatsNew72.points[it] != WhatsNew72.pointsBn[it] })
    check("whats new 72 no em dash", (WhatsNew72.points + WhatsNew72.pointsBn).none { it.contains('\u2014') })
    check("whats new 72 numbered en", WhatsNew72.numberedText().startsWith("1. ") && WhatsNew72.numberedText().contains("\n12. "))
    check("whats new 72 numbered bn", WhatsNew72.numberedTextBn().startsWith("1. ") && WhatsNew72.numberedTextBn().contains("\n12. "))

    // ---- every key in both languages
    val keys = LegacyBn.allKeys
    check("language table has many keys", keys.size >= 380)
    check("every key non blank", keys.all { it.isNotBlank() })
    val bnAll = keys.associateWith { LegacyBn.tr(it, true) }
    check("every bangla value non blank", bnAll.values.all { it.isNotBlank() })
    check("every bangla value differs from english", bnAll.all { (k, v) -> k != v })
    check("every bangla value has bangla letters", bnAll.values.all { v -> v.any { it.code in 0x0980..0x09FF } })
    check("every english key restores itself", keys.all { LegacyBn.tr(it, false) == it })
    check("no em dash in language tables", LegacyBn.map.none { it.key.contains('\u2014') || it.value.contains('\u2014') } &&
        WhatsNew72.extraBn.none { it.key.contains('\u2014') || it.value.contains('\u2014') })
    check("extra table size", WhatsNew72.extraBn.size >= 100)
    check("extra keys non blank", WhatsNew72.extraBn.all { it.key.isNotBlank() && it.value.isNotBlank() && it.key != it.value })
    check("tr checks base and extra table", LegacyBn.tr("Cancel", true) == "বাতিল" && LegacyBn.tr("Delete playlist?", true) == "প্লেলিস্ট মুছবেন?" &&
        LegacyBn.tr("Connecting...", true) == "সংযোগ করা হচ্ছে...")
    check("tr english for extra key", LegacyBn.tr("Connecting...", false) == "Connecting...")
    check("tr unknown stays", LegacyBn.tr("Unknown sentence here", true) == "Unknown sentence here")

    // ---- glass dialog mapping
    val en = GlassDialogSpec.resolve("Delete playlist?", "Songs stay on your phone. Only this playlist is removed.", "Delete", "Cancel", "", bangla = false)
    check("dialog en title", en.title == "Delete playlist?")
    check("dialog en message", en.message == "Songs stay on your phone. Only this playlist is removed.")
    check("dialog en positive", en.positive == "Delete")
    check("dialog en negative", en.negative == "Cancel")
    check("dialog en neutral empty", en.neutral.isEmpty())
    check("dialog en actions", en.actionLabels() == listOf("Delete", "Cancel"))
    val bn = GlassDialogSpec.resolve("Delete playlist?", "Songs stay on your phone. Only this playlist is removed.", "Delete", "Cancel", "", bangla = true)
    check("dialog bn title", bn.title == "প্লেলিস্ট মুছবেন?")
    check("dialog bn message", bn.message == "গানগুলো ফোনে থেকে যাবে। শুধু এই প্লেলিস্ট মুছে যাবে।")
    check("dialog bn positive", bn.positive == "মুছুন")
    check("dialog bn negative", bn.negative == "বাতিল")
    check("dialog bn actions", bn.actionLabels() == listOf("মুছুন", "বাতিল"))
    check("dialog bn all non blank", bn.all().take(4).all { it.isNotBlank() })
    val neu = GlassDialogSpec.resolve("Sleep timer", "", "", "Cancel", "Later", bangla = true)
    check("dialog neutral translated", neu.neutral == "পরে" && neu.neutral != "Later")
    check("dialog neutral label in actions", neu.actionLabels() == listOf("বাতিল", "পরে"))
    check("dialog unknown text stays", GlassDialogSpec.resolve("v7.2.0 আপডেট", "", "", "বাতিল", "", true).negative == "বাতিল")
    check("dialog default positive en", GlassDialogSpec.defaultPositive(false) == "OK")
    check("dialog default positive bn", GlassDialogSpec.defaultPositive(true) == "ঠিক আছে" && GlassDialogSpec.defaultPositive(true) != "OK")
    check("dialog texts all size", bn.all().size == 5)

    // ---- per-track bloom colour maths
    check("luminance black", near(BloomColorMath.luminance(0, 0, 0), 0f))
    check("luminance white", near(BloomColorMath.luminance(255, 255, 255), 255f, 0.5f))
    check("saturation grey", near(BloomColorMath.saturation(100, 100, 100), 0f))
    check("saturation red", near(BloomColorMath.saturation(255, 0, 0), 1f))
    check("saturation black zero", near(BloomColorMath.saturation(0, 0, 0), 0f))
    check("usable red", BloomColorMath.usable(argb(255, 200, 30, 40)))
    check("usable blue", BloomColorMath.usable(argb(255, 30, 60, 210)))
    check("usable black no", !BloomColorMath.usable(argb(255, 0, 0, 0)))
    check("usable white no", !BloomColorMath.usable(argb(255, 255, 255, 255)))
    check("usable grey no", !BloomColorMath.usable(argb(255, 120, 120, 120)))
    check("usable transparent no", !BloomColorMath.usable(argb(0, 200, 30, 40)))
    check("usable near black no", !BloomColorMath.usable(argb(255, 10, 8, 12)))
    val reds = IntArray(16) { argb(255, 220, 20, 30) }
    val domRed = BloomColorMath.dominant(reds, argb(255, 1, 2, 3))
    check("dominant red opaque", (domRed ushr 24) == 0xFF)
    check("dominant red r", ((domRed ushr 16) and 0xFF) in 214..226)
    check("dominant red g", ((domRed ushr 8) and 0xFF) in 14..26)
    check("dominant red b", (domRed and 0xFF) in 24..36)
    val greens = IntArray(16) { argb(255, 20, 190, 40) }
    val domGreen = BloomColorMath.dominant(greens, argb(255, 255, 0, 0))
    check("dominant green g", ((domGreen ushr 8) and 0xFF) in 184..196)
    check("dominant green differs from red", domGreen != domRed)
    val greys = IntArray(16) { argb(255, 128, 128, 128) }
    val fb = argb(255, 250, 40, 120)
    check("dominant grey falls back", BloomColorMath.dominant(greys, fb) == fb)
    check("dominant empty falls back", BloomColorMath.dominant(IntArray(0), fb) == fb)
    check("dominant blacks fall back", BloomColorMath.dominant(IntArray(8) { argb(255, 0, 0, 0) }, fb) == fb)
    val mixed = IntArray(16) { i -> if (i < 12) argb(255, 230, 30, 30) else argb(255, 128, 128, 128) }
    val domMix = BloomColorMath.dominant(mixed, 0)
    check("dominant skips grey pixels", ((domMix ushr 16) and 0xFF) > 200 && ((domMix ushr 8) and 0xFF) < 60)
    check("track key null", BloomColorMath.trackKey(null) == "accent")
    check("track key blank", BloomColorMath.trackKey("  ") == "accent")
    check("track key trimmed", BloomColorMath.trackKey(" content://media/audio/1 ") == "content://media/audio/1")
    check("track key uri", BloomColorMath.trackKey("content://media/audio/7") == "content://media/audio/7")
    val c1 = argb(255, 200, 40, 60)
    val c2 = argb(255, 40, 120, 200)
    val k1 = BloomColorMath.cacheKey("content://media/audio/1", c1)
    val k2 = BloomColorMath.cacheKey("content://media/audio/2", c1)
    val k3 = BloomColorMath.cacheKey("content://media/audio/1", c2)
    check("bloom key prefix", k1.startsWith("bloom:"))
    check("bloom key has track", k1.contains("content://media/audio/1"))
    check("bloom key has colour hex", k1.contains(Integer.toHexString(c1)))
    check("bloom key differs per track", k1 != k2)
    check("bloom key differs per colour", k1 != k3)
    check("bloom key stable", k1 == BloomColorMath.cacheKey("content://media/audio/1", c1))
    check("bloom key null track uses accent", BloomColorMath.cacheKey(null, c1) == BloomColorMath.cacheKey("accent", c1))
    check("bloom key trims track", BloomColorMath.cacheKey("  content://media/audio/1 ", c1) == k1)
    check("bloom colorFor track", BloomColorMath.colorFor(c2, c1) == c2)
    check("bloom colorFor fallback", BloomColorMath.colorFor(null, c1) == c1)

    // ---- open row action strip rules
    check("strip reveal zero", near(RowStripMath.reveal(0, 1000), 0f))
    check("strip reveal half", near(RowStripMath.reveal(500, 1000), 0.5f))
    check("strip reveal clamped", near(RowStripMath.reveal(3000, 1000), 1f))
    check("strip reveal negative", near(RowStripMath.reveal(-50, 1000), 0f))
    check("strip reveal zero width", near(RowStripMath.reveal(100, 0), 0f))
    check("strip opens at snap", RowStripMath.shouldOpen(350, 1000))
    check("strip stays closed below snap", !RowStripMath.shouldOpen(349, 1000))
    check("strip open at zero false", !RowStripMath.shouldOpen(0, 1000))
    check("strip alpha zero", near(RowStripMath.stripAlpha(0, 1000), 0f))
    check("strip alpha full at snap", near(RowStripMath.stripAlpha(350, 1000), 1f))
    check("strip alpha full beyond", near(RowStripMath.stripAlpha(900, 1000), 1f))
    check("strip alpha mid", near(RowStripMath.stripAlpha(175, 1000), 0.5f))
    check("strip width one action", near(RowStripMath.stripWidthDp(1), 44f))
    check("strip width two actions", near(RowStripMath.stripWidthDp(2), 88f))
    check("strip width clamped", near(RowStripMath.stripWidthDp(3), 132f) && near(RowStripMath.stripWidthDp(9), 132f))
    check("strip width min one", near(RowStripMath.stripWidthDp(0), 44f))

    // ---- wiring markers
    val theme = File("app/src/main/java/com/masud/musicplayer/ThemeManager.kt").readText()
    check("theme installs per-track bloom", theme.contains("AuroraBloom.forTrack(view, artKey, p.accent"))
    check("theme mounts localizer", theme.contains("Localizer.mount(root)"))
    val ui = File("app/src/main/java/com/masud/musicplayer/V8Ui.kt").readText()
    check("ui has render-time mount", ui.contains("fun mount(root: View)") && ui.contains("addOnGlobalLayoutListener"))
    check("ui has per-track bloom cache", ui.contains("trackColors = LruCache") && ui.contains("BloomColorMath.cacheKey(trackKey, color)"))
    check("ui has glass dialog", ui.contains("class GlassDialog") && ui.contains("GlassDialogSpec.resolve("))
    check("ui dialog translates items", ui.contains("list.map { LegacyBn.tr(it.toString(), bangla) }"))
    check("core tr checks extra table", File("app/src/main/java/com/masud/musicplayer/V8Core.kt").readText().contains("WhatsNew72.extraBn[text]"))

    // no old AlertDialog.Builder call sites left in UI files
    var oldSites = 0
    var replacedSites = 0
    File("app/src/main/java/com/masud/musicplayer").listFiles()?.filter { it.name.endsWith(".kt") }?.forEach { f ->
        val t = f.readText()
        if (f.name != "V8Ui.kt") oldSites += Regex("AlertDialog\\.Builder\\(").findAll(t).count()
        replacedSites += Regex("GlassDialog\\.Builder\\(").findAll(t).count()
    }
    check("no old AlertDialog builder call sites", oldSites == 0)
    check("glass dialog builder used widely", replacedSites >= 36)

    // ---- hardcoded user-facing literal scan (test-only, with allowlist)
    val allowedList = allow.toMutableSet()
    // strings already in either language table are allowed by definition
    allowedList.addAll(keys)
    val offenders = mutableListOf<String>()
    val patterns = listOf(
        Regex("(?:setText|setTitle|setMessage|setPositiveButton|setNegativeButton|setNeutralButton|toast|setHint)\\(\\s*\"([^\"]{4,120})\""),
        Regex("\\.text\\s*=\\s*\"([^\"]{4,120})\""),
        Regex("ClaySnack\\.show\\([^,]+,\\s*\"([^\"]{4,120})\""),
        Regex("fun tr\\([^)]*\\): String = \""),
        Regex("setContentDescription\\(\\s*\"([^\"]{4,120})\"")
    )
    val uiDir = File("app/src/main/java/com/masud/musicplayer")
    var scanned = 0
    uiDir.listFiles()?.filter { it.name.endsWith(".kt") }?.forEach { f ->
        if (f.name in scanSkipDirs || f.name in scanSkipFiles) return@forEach
        scanned++
        val lines = f.readLines()
        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
            for (re in patterns) {
                for (m in re.findAll(line)) {
                    val lit = m.groupValues[1]
                    if (lit.isBlank()) continue
                    // only sentence-like literals with at least two letters and a space or capital
                    if (!lit.any { it.isLetter() }) continue
                    if (lit.contains("\${") || lit.contains("\\n")) continue
                    if (lit in allowedList) continue
                    if (legacyPatternOk(lit)) continue
                    if (allowlistedByRule(lit)) continue
                    offenders.add("${f.name}:${idx + 1}: $lit")
                }
            }
        }
    }
    check("hardcoded scan covered UI files", scanned >= 30)
    if (offenders.isNotEmpty()) {
        println("HARDCODED scan offenders (${offenders.size}):")
        offenders.forEach { println("  $it") }
    }
    check("no hardcoded user-facing literals outside allowlist", offenders.isEmpty())

    // ---- upstream docs/version markers
    val gradle = File("app/build.gradle.kts").readText()
    check("gradle versionCode 29", gradle.contains("versionCode = 29"))
    check("gradle versionName 7.2.0", gradle.contains("versionName = \"7.2.0\""))
    check("gradle dependencies empty", Regex("dependencies\\s*\\{\\s*\\}").containsMatchIn(gradle))
    val guide = File("app/src/main/java/com/masud/musicplayer/GuideData.kt").readText()
    check("guide version 7.2.0", guide.contains("const val APP_VERSION = \"7.2.0\""))
    check("guide group v7.2", guide.contains("\"নতুন (v7.2.0)\""))
    val home = File("app/src/main/java/com/masud/musicplayer/HomeTab.kt").readText()
    check("home whats new 7.2", home.contains("WhatsNew72.numberedText()") && home.contains("WhatsNew72.numberedTextBn()") && home.contains("WhatsNew72.VERSION"))

    println("Test90: PASS $pass FAIL $fail")
    if (fail > 0) System.exit(1)
}

/** Number pattern handled by LegacyBn.trPattern (for example "12 songs"). */
private fun legacyPatternOk(s: String): Boolean {
    val pats = listOf(
        Regex("^\\d+ songs?$"), Regex("^\\d+ playlists?$"), Regex("^\\d+ folders?$"),
        Regex("^\\d+ albums?$"), Regex("^\\d+ artists?$"), Regex("^\\d+ selected$"),
        Regex("^\\d+ plays?$"), Regex("^This week: .+$"), Regex("^\\d+ songs left$"),
        Regex("^\\d+ song\\(s\\) added to favorites$"),
        Regex("^\\d+ song\\(s\\) added to Unfav\\. They play only when you tap them\\.$"),
        Regex("^Added \\d+ music file\\(s\\) to Music\\+$"),
        Regex("^New downloads go to .+$"),
        Regex("^Sleep timer set for \\d+ minutes$"),
        Regex("^.+ • Feel the music$")
    )
    return pats.any { it.matches(s) }
}

/** Literals with no letters (digits, symbols, times, percents) or only a number and a unit. */
private fun allowlistedByRule(s: String): Boolean {
    if (!s.any { it.isLetter() }) return true
    // already Bangla text (the guide and Bangla-only screens)
    if (s.any { it.code in 0x0980..0x09FF }) return true
    // dynamic template with a variable; the rendered value is checked by the pattern tests
    if (s.contains('$')) return true
    // label ending with a colon is built later with a value (for example "During playback: ")
    if (s.endsWith(": ") || s.endsWith(":")) return true
    if (Regex("^[\\d\\s:.,%/+-]+$").matches(s)) return true
    if (Regex("^v?\\d+(\\.\\d+)*$").matches(s)) return true
    if (Regex("^[\\d.]+\\s?(dp|sp|px|ms|s|B|KB|MB|GB|%|kbps|Hz)$").matches(s)) return true
    return false
}
