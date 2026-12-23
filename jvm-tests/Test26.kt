package com.masud.musicplayer

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private fun hasBengali(s: String): Boolean = s.any { it in '\u0980'..'\u09FF' }

fun main(args: Array<String>) {
    var ok = true
    fun check(name: String, cond: Boolean, detail: String = "") {
        println((if (cond) "PASS " else "FAIL ") + name + (if (detail.isNotEmpty()) "  $detail" else ""))
        if (!cond) ok = false
    }

    // ---- version compare ----
    check("version from tag v2.6.0", ReleaseParser.versionFromTag("v2.6.0") == "2.6.0")
    check("version from name fallback", ReleaseParser.versionFromTag("", "Music Player v2.6.0 - More Colour") == "2.6.0")
    check("2.6.0 newer than 2.5.0", ReleaseParser.isNewer("2.6.0", "2.5.0"))
    check("2.5.0 newer than 2.4.0", ReleaseParser.isNewer("2.5.0", "2.4.0"))
    check("2.10.0 newer than 2.6.0", ReleaseParser.isNewer("2.10.0", "2.6.0"))
    check("2.5.0 not newer than 2.6.0", !ReleaseParser.isNewer("2.5.0", "2.6.0"))
    check("equal not newer", !ReleaseParser.isNewer("2.6.0", "2.6.0"))
    check("garbage not newer", !ReleaseParser.isNewer("beta", "2.6.0"))
    check("compare equal", ReleaseParser.compareVersions("2.6", "2.6.0") == 0)
    check("size MB", ReleaseParser.formatSize(1359317) == "1.3 MB")
    check("size KB", ReleaseParser.formatSize(358603) == "350 KB")
    check("size empty", ReleaseParser.formatSize(0) == "")
    check("date format", ReleaseParser.formatDate("2026-12-18T21:32:36Z") == "18 Dec 2026")
    check("date bad", ReleaseParser.formatDate("") == "")

    // ---- markdown notes ----
    val synthetic = """
        # Title
        - **Bold point** with [link](https://example.com)
        1. First numbered point
        2. Second numbered point
        * Bullet point
        ```
        code line that must be ignored
        ```
        | table | ignored |
        ---
        APK-file-name.apk
        - Duplicate point
        - duplicate point
    """.trimIndent()
    val syn = ReleaseParser.numberedNotes(synthetic)
    check("synthetic notes count", syn.size == 6, syn.toString())
    check("synthetic strips markdown", syn.none { it.contains("**") || it.contains("](") || it.contains("`") })
    check("synthetic keeps bold text", syn.any { it == "Bold point with link" })
    check("synthetic removes duplicates", syn.count { it.equals("Duplicate point", true) } == 1)
    check("synthetic skips code/table/apk", syn.none { it.contains("code line") || it.contains("ignored") || it.contains(".apk") })
    val synText = ReleaseParser.numberedNotesText(synthetic)
    check("numbered text starts 1.", synText.startsWith("1. Title\n2. Bold point with link"))
    check("numbered text numbers every line", synText.lines().mapIndexed { i, l -> l.startsWith("${i + 1}. ") }.all { it })
    check("empty body fallback", ReleaseParser.numberedNotesText("") == "Bug fixes and improvements.")
    check("entities decoded", ReleaseParser.decodeEntities("&lt;b&gt;A &amp; B&lt;/b&gt;") == "<b>A & B</b>")

    // ---- real release list JSON ----
    val jsonFile = File(args.getOrElse(0) { "releases.json" })
    val json = jsonFile.readText()
    val releases = ReleaseParser.parseReleases(json)
    check("real releases parsed", releases.size >= 7, "${releases.size}")
    check("real releases newest first", releases.map { it.versionName } == ReleaseParser.sortReleases(releases).map { it.versionName })
    check("real releases version order", releases.zipWithNext().all { (a, b) -> ReleaseParser.compareVersions(a.versionName, b.versionName) >= 0 },
        releases.joinToString { it.versionName })
    check("real releases all have apk url", releases.all { it.apkUrl.startsWith("https://github.com/") && it.apkUrl.endsWith(".apk") })
    check("real releases all have notes", releases.all { it.notes.isNotBlank() })
    check("real releases all have dates", releases.all { it.dateText().isNotBlank() })
    releases.forEach { r ->
        val pts = r.notesList()
        val text = r.notesText()
        check("real notes ${r.versionName}", pts.isNotEmpty() && pts.none { it.startsWith("- ") || it.contains("**") },
            "points=${pts.size} first=${pts.firstOrNull()?.take(50)}")
        check("real numbered ${r.versionName}", text.lines().mapIndexed { i, l -> l.startsWith("${i + 1}. ") }.all { it })
    }
    val v250 = releases.firstOrNull { it.versionName == "2.5.0" }
    check("v2.5.0 parsed", v250 != null)
    if (v250 != null) {
        check("v2.5.0 size", v250.sizeBytes == 1359317L, "${v250.sizeBytes}")
        check("v2.5.0 date", v250.dateText() == "18 Dec 2026", v250.dateText())
        check("v2.5.0 zip present", v250.zipUrl.endsWith("MUSIC-PLAYER-v2.5.0.zip"))
        check("v2.5.0 notes mention guide", v250.notesText().contains("Feature Guide"))
        check("v2.5.0 notes numbered 10", v250.notesList().size == 10, "${v250.notesList().size}")
        val cached = ReleaseParser.parseReleases(ReleaseParser.toCacheJson(listOf(v250)))
        check("cache roundtrip version", cached.size == 1 && cached[0].versionName == "2.5.0")
        check("cache roundtrip size/url", cached[0].sizeBytes == 1359317L && cached[0].apkUrl == v250.apkUrl && cached[0].zipUrl == v250.zipUrl)
    }
    val latest = ReleaseParser.parseLatest(JSONArray(json).getJSONObject(0).toString())
    check("parseLatest works", latest != null && latest.versionName == releases.first().versionName)

    // ---- real Atom feed ----
    val atomFile = File(args.getOrElse(1) { "releases.atom.xml" })
    if (atomFile.exists()) {
        val atom = ReleaseParser.parseAtom(atomFile.readText())
        check("atom entries parsed", atom.size >= 5, "${atom.size}")
        check("atom newest first", atom.zipWithNext().all { (a, b) -> ReleaseParser.compareVersions(a.versionName, b.versionName) >= 0 },
            atom.joinToString { it.versionName })
        check("atom entries have apk url", atom.all { it.apkUrl.contains("/releases/download/") && it.apkUrl.endsWith(".apk") })
        check("atom entries have notes", atom.all { it.notesList().isNotEmpty() })
        check("atom notes cleaned", atom.all { r -> r.notesList().none { it.startsWith("- ") || it.contains("<") || it.contains("&lt;") } })
        check("atom has 2.5.0", atom.any { it.versionName == "2.5.0" })
        check("atom has 2.4.0", atom.any { it.versionName == "2.4.0" })
        val a250 = atom.firstOrNull { it.versionName == "2.5.0" }
        check("atom 2.5.0 notes mention guide", a250?.notesText()?.contains("Feature Guide") == true)
        check("atom 2.5.0 date", a250?.dateText() == "18 Dec 2026", a250?.dateText() ?: "")
        check("atom 2.5.0 tag", a250?.tag == "v2.5.0", a250?.tag ?: "")
    } else {
        check("atom fixture present", false, atomFile.absolutePath)
    }

    // ---- Bengali error text presence in source files ----
    val checker = File("../mp20/app/src/main/java/com/masud/musicplayer/UpdateChecker.kt")
    if (checker.exists()) {
        val src = checker.readText()
        check("update source has ClipData grant", src.contains("ClipData.newRawUri") && src.contains("FLAG_GRANT_READ_URI_PERMISSION"))
        check("update source has atom fallback", src.contains("ReleaseParser.ATOM") && src.contains("parseAtom"))
        check("update source has browser fallback", src.contains("fun openInBrowser"))
        check("update source has permission resume", src.contains("fun resumePendingInstall") && src.contains("ACTION_MANAGE_UNKNOWN_APP_SOURCES"))
        check("update source checks signature", src.contains("getPackageArchiveInfo") && src.contains("signatures"))
        check("update source has timeout reset", src.contains("CHECK_TIMEOUT_MS") && src.contains("checkToken"))
        check("update source has Bengali permission text", src.contains("উপরের সেটিংসে অনুমতি দাও"))
        check("update source has Bengali verifying text", src.contains("যাচাই করা হচ্ছে"))
    } else {
        check("update source file present", false, checker.absolutePath)
    }

    println(if (ok) "ALL PASS" else "SOME FAILED")
    if (!ok) kotlin.system.exitProcess(1)
}
