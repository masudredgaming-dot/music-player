package com.masud.musicplayer

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** One GitHub release with its APK (and optional source ZIP). */
data class UpdateInfo(
    val versionName: String,
    val tag: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val notes: String,
    val title: String = "",
    val publishedAt: String = "",
    val zipUrl: String = "",
    val zipName: String = "",
    val zipSize: Long = 0L,
    val pageUrl: String = "",
    /** v5.0.0: SHA-256 of the APK, from the asset digest or the release notes. */
    val apkSha256: String = ""
) {
    fun sizeText(): String = ReleaseParser.formatSize(sizeBytes)
    fun dateText(): String = ReleaseParser.formatDate(publishedAt)
    fun notesList(): List<String> = ReleaseParser.numberedNotes(notes)
    fun notesText(): String = ReleaseParser.numberedNotesText(notes)
}

/**
 * Pure Kotlin helpers for the GitHub release data (v2.6).
 *
 * No Android classes live here, so the parsers can be tested on a plain JVM against real
 * GitHub API, Atom feed and release body text. [UpdateChecker] adds the network, cache and
 * installer layers on top.
 */
object ReleaseParser {
    const val OWNER_REPO = "masudredgaming-dot/music-player"
    const val RELEASES_PAGE = "https://github.com/$OWNER_REPO/releases"
    const val API_LATEST = "https://api.github.com/repos/$OWNER_REPO/releases/latest"
    const val API_RELEASES = "https://api.github.com/repos/$OWNER_REPO/releases?per_page=100"
    const val ATOM = "https://github.com/$OWNER_REPO/releases.atom"

    fun apkUrl(tag: String, version: String): String =
        "https://github.com/$OWNER_REPO/releases/download/$tag/MUSIC-PLAYER-$version-debug.apk"

    fun zipUrl(tag: String, version: String): String =
        "https://github.com/$OWNER_REPO/releases/download/$tag/MUSIC-PLAYER-v$version.zip"

    /** "v2.6.0" -> "2.6.0"; falls back to the version inside the release name. */
    fun versionFromTag(tag: String, name: String = ""): String {
        val cleanTag = tag.trim().removePrefix("v").trim()
        if (cleanTag.matches(Regex("\\d+(?:\\.\\d+)*"))) return cleanTag
        for (s in listOf(tag.trim(), name.trim())) {
            if (s.isEmpty()) continue
            val dotted = Regex("(?i)\\bv?(\\d+(?:\\.\\d+)+)").find(s)
            if (dotted != null) return dotted.groupValues[1]
            val simple = Regex("(\\d+)").find(s)
            if (simple != null && s == tag.trim()) return simple.groupValues[1]
        }
        return ""
    }

    /** Numeric compare: "2.1.0" is newer than "2.0.0"; "2.6.0" is newer than "2.5.1". */
    fun isNewer(latest: String, current: String): Boolean = compareVersions(latest, current) > 0

    /** Returns 1 when [a] is newer, -1 when older, 0 when equal. */
    fun compareVersions(a: String, b: String): Int {
        val x = parts(a)
        val y = parts(b)
        if (x.isEmpty() && y.isEmpty()) return 0
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }
            val q = y.getOrElse(i) { 0 }
            if (p != q) return if (p > q) 1 else -1
        }
        return 0
    }

    private fun parts(v: String): List<Int> =
        Regex("\\d+").findAll(v).map { it.value.toIntOrNull() ?: 0 }.toList()

    /** Newest version first; equal versions keep their order. */
    fun sortReleases(list: List<UpdateInfo>): List<UpdateInfo> =
        list.sortedWith { a, b -> compareVersions(b.versionName, a.versionName) }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / 1048576.0
        return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
        else String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }

    /** "2026-12-18T21:32:36Z" -> "18 Dec 2026". */
    fun formatDate(iso: String): String {
        val s = iso.trim()
        if (s.length < 10) return ""
        val y = s.substring(0, 4).toIntOrNull() ?: return ""
        val m = s.substring(5, 7).toIntOrNull() ?: return ""
        val d = s.substring(8, 10).toIntOrNull() ?: return ""
        if (m !in 1..12 || d !in 1..31) return ""
        val months = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        return "$d ${months[m - 1]} $y"
    }

    /** Turns a GitHub release body (markdown headings, bullets, numbered lines) into clean
     *  numbered points: "1. ...\n2. ...\n3. ...". */
    fun numberedNotes(body: String): List<String> {
        val out = ArrayList<String>()
        var inCode = false
        for (raw in body.replace("\r\n", "\n").lines()) {
            val line = raw.trim()
            if (line.startsWith("```")) {
                inCode = !inCode
                continue
            }
            if (inCode || line.isEmpty()) continue
            if (line.startsWith("<!--")) continue
            if (line.matches(Regex("^[-_*]{3,}$"))) continue
            if (line.startsWith("|")) continue
            val isHeading = line.startsWith("#")
            val isBullet = Regex("^[-*+]\\s+").containsMatchIn(line)
            val isNumber = Regex("^\\d+[.)]\\s+").containsMatchIn(line)
            if (!isHeading && !isBullet && !isNumber && !line.startsWith(">")) continue
            var text = line
                .replace(Regex("^#{1,6}\\s*"), "")
                .replace(Regex("^[-*+>]\\s+"), "")
                .replace(Regex("^\\d+[.)]\\s+"), "")
            text = cleanInline(text)
            if (text.length < 2) continue
            val lower = text.lowercase()
            if (lower == "assets" || lower == "downloads" || lower == "what's new" || lower == "whats new") continue
            if (Regex("^[A-Za-z0-9._-]+\\.(apk|zip|txt|md)\\b").containsMatchIn(text)) continue
            if (text.length > 190) text = text.take(187).trimEnd() + "…"
            if (out.none { it.equals(text, true) }) out.add(text)
            if (out.size >= 14) break
        }
        return out
    }

    /** Release body as one numbered text block, ready for a TextView or dialog. */
    fun numberedNotesText(body: String): String {
        val points = numberedNotes(body)
        if (points.isEmpty()) return "Bug fixes and improvements."
        return points.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
    }

    fun cleanInline(s: String): String {
        var t = s
        t = Regex("!?\\[([^\\]]*)\\]\\([^)]*\\)").replace(t) { it.groupValues[1] }
        t = t.replace(Regex("\\*\\*([^*]+)\\*\\*")) { it.groupValues[1] }
        t = t.replace(Regex("__([^_]+)__")) { it.groupValues[1] }
        t = t.replace(Regex("`([^`]*)`")) { it.groupValues[1] }
        t = t.replace(Regex("(?<!\\w)[*_]([^*_]+)[*_](?!\\w)")) { it.groupValues[1] }
        t = t.replace(Regex("\\s+"), " ").trim()
        return FormatPicker.sanitizeText(t)
    }

    /** Parses one release object from the GitHub Releases API. */
    fun parseRelease(o: JSONObject): UpdateInfo? {
        val tag = o.optString("tag_name").trim()
        val name = o.optString("name").trim()
        val version = versionFromTag(tag, name)
        if (version.isBlank()) return null
        val safeTag = tag.ifBlank { "v$version" }
        var apk = ""
        var apkSize = 0L
        var apkDigest = ""
        var zip = ""
        var zipName = ""
        var zipSize = 0L
        val assets = o.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val n = a.optString("name")
                val u = a.optString("browser_download_url")
                val sz = a.optLong("size", 0L)
                if (n.endsWith(".apk", true) && apk.isBlank()) {
                    apk = u
                    apkSize = sz
                    apkDigest = a.optString("digest")
                } else if (n.endsWith(".zip", true) && zip.isBlank()) {
                    zip = u
                    zipName = n
                    zipSize = sz
                }
            }
        }
        if (apk.isBlank()) apk = apkUrl(safeTag, version)
        val body = o.optString("body")
        val digestHex = Sha256.normalize(apkDigest)
        val apkSha = if (digestHex.length == 64) digestHex else Sha256.fromNotes(body)
        return UpdateInfo(
            versionName = version,
            tag = safeTag,
            apkUrl = apk,
            sizeBytes = apkSize,
            notes = body,
            title = name.ifBlank { "Music Player v$version" },
            publishedAt = o.optString("published_at"),
            zipUrl = zip,
            zipName = zipName,
            zipSize = zipSize,
            pageUrl = o.optString("html_url"),
            apkSha256 = apkSha
        )
    }

    fun parseLatest(json: String): UpdateInfo? = try {
        parseRelease(JSONObject(json))
    } catch (_: Throwable) {
        null
    }

    /** Parses the releases list API answer, newest version first. */
    fun parseReleases(json: String): List<UpdateInfo> = try {
        val arr = JSONArray(json)
        val out = ArrayList<UpdateInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optBoolean("draft", false)) continue
            parseRelease(o)?.let { out.add(it) }
        }
        sortReleases(out)
    } catch (_: Throwable) {
        emptyList()
    }

    /**
     * Fallback parser for the public Atom feed (releases.atom). The feed has the tag,
     * date, title and notes, but no asset list, so the APK and ZIP URLs follow the fixed
     * file names used by every release of this project. Sizes stay 0 (unknown).
     */
    fun parseAtom(xml: String): List<UpdateInfo> {
        val out = ArrayList<UpdateInfo>()
        val entries = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL).findAll(xml)
        for (m in entries) {
            val e = m.groupValues[1]
            val linkTag = Regex("<link\\b[^>]*>").findAll(e)
                .map { it.value }.firstOrNull { it.contains("/releases/tag/") } ?: continue
            val href = Regex("href=\"([^\"]+)\"").find(linkTag)?.groupValues?.getOrNull(1) ?: continue
            val tag = href.substringAfter("/releases/tag/", "").trim().trimEnd('/')
            if (tag.isBlank()) continue
            val title = decodeEntities(Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(e)?.groupValues?.getOrNull(1) ?: "")
            val updated = Regex("<updated>(.*?)</updated>").find(e)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val content = Regex("<content[^>]*>(.*?)</content>", RegexOption.DOT_MATCHES_ALL).find(e)?.groupValues?.getOrNull(1).orEmpty()
            val version = versionFromTag(tag, title)
            if (version.isBlank()) continue
            val notes = atomNotes(content)
            out.add(
                UpdateInfo(
                    versionName = version,
                    tag = tag,
                    apkUrl = apkUrl(tag, version),
                    sizeBytes = 0L,
                    notes = notes,
                    title = title.ifBlank { "Music Player v$version" },
                    publishedAt = updated,
                    zipUrl = zipUrl(tag, version),
                    zipName = "MUSIC-PLAYER-v$version.zip",
                    zipSize = 0L,
                    pageUrl = href,
                    apkSha256 = Sha256.fromNotes(notes)
                )
            )
        }
        return sortReleases(out)
    }

    private fun atomNotes(contentHtml: String): String {
        val html = decodeEntities(contentHtml)
        val items = Regex("<li>(.*?)</li>", RegexOption.DOT_MATCHES_ALL).findAll(html)
            .map { stripTags(it.groupValues[1]) }
            .filter { it.length >= 2 }
            .toList()
        if (items.isNotEmpty()) return items.joinToString("\n") { "- $it" }
        val plain = stripTags(html)
        if (plain.isBlank()) return ""
        return plain.lines().map { it.trim() }.filter { it.length >= 2 }
            .joinToString("\n") { "- $it" }
    }

    fun stripTags(html: String): String {
        val withBreaks = html
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|li|h[1-6]|div)>"), "\n")
            .replace(Regex("(?i)<li[^>]*>"), "- ")
        val noTags = withBreaks.replace(Regex("<[^>]+>"), " ")
        return decodeEntities(noTags).lines()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    fun decodeEntities(s: String): String = s
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")

    /** Small JSON cache so the All updates screen still works offline. */
    fun toCacheJson(list: List<UpdateInfo>): String {
        val arr = JSONArray()
        for (r in list) {
            val o = JSONObject()
            o.put("tag_name", r.tag)
            o.put("name", r.title)
            o.put("body", r.notes)
            o.put("published_at", r.publishedAt)
            o.put("html_url", r.pageUrl)
            val assets = JSONArray()
            if (r.apkUrl.isNotBlank()) {
                assets.put(JSONObject().apply {
                    put("name", "MUSIC-PLAYER-${r.versionName}-debug.apk")
                    put("size", r.sizeBytes)
                    put("browser_download_url", r.apkUrl)
                })
            }
            if (r.zipUrl.isNotBlank()) {
                assets.put(JSONObject().apply {
                    put("name", r.zipName.ifBlank { "MUSIC-PLAYER-v${r.versionName}.zip" })
                    put("size", r.zipSize)
                    put("browser_download_url", r.zipUrl)
                })
            }
            o.put("assets", assets)
            arr.put(o)
        }
        return arr.toString()
    }
}
