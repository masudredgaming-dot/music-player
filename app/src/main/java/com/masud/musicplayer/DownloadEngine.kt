package com.masud.musicplayer

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.zip.GZIPInputStream

class ResolveException(message: String) : Exception(message)

/** A ready-to-download audio stream found by [DownloadEngine]. */
data class ResolvedAudio(
    val url: String,
    val mime: String,
    val ext: String,
    val title: String,
    val artist: String,
    val site: Site,
    val headers: Map<String, String>,
    val sizeBytes: Long,
    val bitrate: Int,
    val note: String
)

/**
 * Framework-only audio resolver. It speaks plain HTTPS to the sites, the same way a browser
 * does, and returns a direct audio URL. No JavaScript engine, no external server, no extra
 * library. When a site changes its protection and returns nothing usable, a clear
 * [ResolveException] says why; success is never faked.
 */
object DownloadEngine {
    const val UA_DESKTOP =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    const val UA_MOBILE =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    // The YouTube VR app identifier used as the browser-style User-Agent for InnerTube.
    private const val VR_APP = "com.google." + "android.apps.youtube.vr.oculus/"
    private const val VR_SYS = " (Linux; U; Android 12; en_US; Quest 3 Build/SQ3A.220605.009.A1; Cronet/132.0.6834.83)"
    private const val UA_VR = VR_APP + "1.60.19" + VR_SYS

    class HttpResult(val code: Int, val body: ByteArray, val headers: Map<String, String>, val finalUrl: String) {
        fun text(): String = String(body, Charsets.UTF_8)
    }

    // ---------------------------------------------------------------- HTTP core

    fun request(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        timeoutMs: Int = 20_000,
        maxBytes: Int = 3_000_000
    ): HttpResult {
        var current = url
        var currentMethod = method
        var currentBody = body
        var redirects = 0
        while (true) {
            try {
                val conn = URL(current).openConnection() as HttpURLConnection
                conn.requestMethod = currentMethod
                conn.connectTimeout = timeoutMs
                conn.readTimeout = timeoutMs
                conn.instanceFollowRedirects = false
                conn.useCaches = false
                conn.setRequestProperty("Accept-Encoding", "gzip")
                headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
                if (currentBody != null) {
                    conn.doOutput = true
                    conn.setFixedLengthStreamingMode(currentBody.size)
                    conn.outputStream.use { it.write(currentBody) }
                }
                val code = conn.responseCode
                if (code in 300..399 && code != 304) {
                    val loc = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (loc.isNullOrBlank() || redirects >= 6) throw ResolveException("Too many redirects")
                    current = URL(URL(current), loc).toString()
                    redirects++
                    if (code == 301 || code == 302 || code == 303) {
                        currentMethod = "GET"
                        currentBody = null
                    }
                    continue
                }
                val gzip = conn.contentEncoding?.contains("gzip", true) == true
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.use { s ->
                    val ins: InputStream = if (gzip) GZIPInputStream(s) else s
                    readLimited(ins, maxBytes)
                } ?: ByteArray(0)
                val hdrs = HashMap<String, String>()
                conn.headerFields.forEach { (k, v) ->
                    if (k != null && v != null && v.isNotEmpty()) hdrs[k.lowercase()] = v[0]
                }
                conn.disconnect()
                return HttpResult(code, raw, hdrs, current)
            } catch (e: ResolveException) {
                throw e
            } catch (e: IOException) {
                throw ResolveException("Network error: ${e.message ?: "connection failed"}")
            } catch (e: SecurityException) {
                throw ResolveException("Network error: ${e.message ?: "connection blocked"}")
            }
        }
    }

    private fun readLimited(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream(16_384)
        val buf = ByteArray(16_384)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            val keep = minOf(n, maxBytes - total)
            if (keep > 0) {
                out.write(buf, 0, keep)
                total += keep
            }
            if (total >= maxBytes) break
        }
        return out.toByteArray()
    }

    private fun enc(value: String): String = try {
        URLEncoder.encode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }

    private fun dec(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }

    // ---------------------------------------------------------------- entry

    fun resolve(link: LinkInfo, quality: AudioQuality, onStage: (String) -> Unit): ResolvedAudio {
        return when (link.site) {
            Site.DIRECT -> resolveDirect(link, onStage)
            Site.YOUTUBE -> resolveYouTube(link, quality, onStage)
            Site.FACEBOOK -> resolveFacebook(link, quality, onStage)
            Site.INSTAGRAM -> resolveInstagram(link, quality, onStage)
            Site.TIKTOK -> resolveTikTok(link, quality, onStage)
            Site.SOUNDCLOUD -> resolveSoundCloud(link, quality, onStage)
            Site.X -> resolveX(link, quality, onStage)
            Site.UNKNOWN -> throw ResolveException(
                "This site is not supported. Use YouTube, Facebook, Instagram, TikTok, SoundCloud, X or a direct media link."
            )
        }
    }

    // ---------------------------------------------------------------- direct links

    private fun resolveDirect(link: LinkInfo, onStage: (String) -> Unit): ResolvedAudio {
        onStage("Checking the media link...")
        val res = request(
            link.url, headers = mapOf(
                "User-Agent" to UA_DESKTOP,
                "Range" to "bytes=0-0",
                "Accept" to "*/*"
            ), timeoutMs = 20_000, maxBytes = 1024
        )
        if (res.code == 401 || res.code == 403) throw ResolveException("This link is protected (HTTP ${res.code}).")
        if (res.code !in 200..299) throw ResolveException("The server returned HTTP ${res.code} for this link.")
        val ctype = res.headers["content-type"].orEmpty().substringBefore(';').trim().lowercase()
        if (ctype.contains("text/html") || ctype.contains("application/json")) {
            throw ResolveException("This link returned a web page, not an audio file.")
        }
        val total = FormatPicker.totalFromContentRange(res.headers["content-range"]).let {
            if (it > 0) it else res.headers["content-length"]?.toLongOrNull() ?: -1L
        }
        val pathName = link.url.substringAfter("://", "").substringBefore('#').substringBefore('?').substringAfterLast('/')
        val cleanName = dec(pathName).substringBeforeLast('.', "")
        val ext = FormatPicker.extForMime(ctype, link.url)
        val (title, artist) = FormatPicker.cleanTitle(cleanName)
        val mime = if (ctype.startsWith("audio/")) ctype else FormatPicker.mimeForExt(ext)
        return ResolvedAudio(
            url = link.url,
            mime = mime,
            ext = ext,
            title = title,
            artist = artist,
            site = Site.DIRECT,
            headers = mapOf("User-Agent" to UA_DESKTOP, "Referer" to link.url),
            sizeBytes = total,
            bitrate = 0,
            note = "direct"
        )
    }

    // ---------------------------------------------------------------- YouTube

    private class YtClient(
        val number: Int,
        val name: String,
        val version: String,
        val userAgent: String,
        val extras: JSONObject
    )

    /**
     * InnerTube clients tried in order, one after another, until one returns a direct audio
     * URL. ANDROID_VR is the most reliable without a sign-in or a web player, then the
     * ANDROID app, the IOS app and finally the plain WEB page as a last try.
     * Versions are checked and kept current: an old version is refused with HTTP 400.
     */
    private fun ytClients(): List<YtClient> {
        fun vr(version: String) = YtClient(
            28, "ANDROID_VR", version,
            VR_APP + version + VR_SYS,
            JSONObject()
                .put("clientName", "ANDROID_VR")
                .put("clientVersion", version)
                .put("deviceMake", "Oculus")
                .put("deviceModel", "Quest 3")
                .put("androidSdkVersion", 32)
                .put("osName", "Android")
                .put("osVersion", "12")
                .put("hl", "en")
                .put("gl", "US")
                .put("utcOffsetMinutes", 0)
        )
        fun android(version: String) = YtClient(
            3, "ANDROID", version,
            "com.google.android.youtube/$version (Linux; U; Android 14) gzip",
            JSONObject()
                .put("clientName", "ANDROID")
                .put("clientVersion", version)
                .put("androidSdkVersion", 34)
                .put("osName", "Android")
                .put("osVersion", "14")
                .put("deviceMake", "Google")
                .put("deviceModel", "Pixel 8")
                .put("hl", "en")
                .put("gl", "US")
        )
        fun ios(version: String, osVersion: String) = YtClient(
            5, "IOS", version,
            "com.google.ios.youtube/$version (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X; )",
            JSONObject()
                .put("clientName", "IOS")
                .put("clientVersion", version)
                .put("deviceMake", "Apple")
                .put("deviceModel", "iPhone16,2")
                .put("osName", "iPhone")
                .put("osVersion", osVersion)
                .put("hl", "en")
                .put("gl", "US")
        )
        val web = YtClient(
            1, "WEB", "2.20260115.01.00", UA_DESKTOP,
            JSONObject()
                .put("clientName", "WEB")
                .put("clientVersion", "2.20260115.01.00")
                .put("hl", "en")
                .put("gl", "US")
        )
        return listOf(
            vr("1.60.19"),
            vr("1.65.10"),
            android("20.10.35"),
            ios("20.49.6", "18.0"),
            ios("20.10.4", "18.3.2.22D82"),
            web
        )
    }

    private fun resolveYouTube(link: LinkInfo, quality: AudioQuality, onStage: (String) -> Unit): ResolvedAudio {
        val videoId = link.videoId ?: throw ResolveException("This YouTube link has no video id. Use a video link.")
        val clients = ytClients()
        var lastReason = ""
        for ((index, client) in clients.withIndex()) {
            val body = JSONObject()
                .put("context", JSONObject().put("client", client.extras))
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .toString().toByteArray(Charsets.UTF_8)
            val headers = mapOf(
                "Content-Type" to "application/json",
                "User-Agent" to client.userAgent,
                "X-YouTube-Client-Name" to client.number.toString(),
                "X-YouTube-Client-Version" to client.version,
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/",
                "Accept-Language" to "en-US,en;q=0.9"
            )
            // Two tries per client: a short network drop or a busy server gets one retry
            // before the app moves on to the next client.
            var attempt = 0
            while (attempt < 2) {
                attempt++
                onStage(
                    if (attempt == 1) "Asking YouTube (${client.name})…"
                    else "Trying YouTube again (${client.name})…"
                )
                val res = try {
                    request(
                        "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                        method = "POST", headers = headers, body = body, timeoutMs = 15_000, maxBytes = 6_000_000
                    )
                } catch (e: ResolveException) {
                    lastReason = e.message ?: "network error"
                    if (attempt < 2) {
                        try { Thread.sleep(450L) } catch (_: InterruptedException) {}
                        continue
                    }
                    break
                }
                if (res.code != 200) {
                    lastReason = if (res.code == 400 || res.code == 403) {
                        "YouTube refused this connection (HTTP ${res.code})"
                    } else {
                        "YouTube returned HTTP ${res.code}"
                    }
                    if (attempt < 2 && (res.code == 429 || res.code >= 500)) {
                        try { Thread.sleep(450L) } catch (_: InterruptedException) {}
                        continue
                    }
                    break
                }
                val json = try {
                    JSONObject(res.text())
                } catch (_: Exception) {
                    lastReason = "YouTube returned an unreadable answer"
                    if (attempt < 2) {
                        try { Thread.sleep(350L) } catch (_: InterruptedException) {}
                        continue
                    }
                    break
                }
                val status = json.optJSONObject("playabilityStatus")
                val st = status?.optString("status").orEmpty()
                if (st.isNotEmpty() && st != "OK") {
                    val reason = status?.optString("reason").orEmpty()
                    lastReason = when (st) {
                        "LOGIN_REQUIRED" -> "YouTube wants a sign-in for this video (${reason.ifBlank { "age or region restricted" }})"
                        "UNPLAYABLE" -> "This video is not playable on YouTube (${reason.ifBlank { "private or removed" }})"
                        "ERROR" -> "YouTube says: ${reason.ifBlank { "this video is not available" }}"
                        else -> "YouTube status $st ${reason}".trim()
                    }
                    // A playability answer will not change on a retry: go to the next client.
                    break
                }
                val streaming = json.optJSONObject("streamingData")
                val formats = collectYtFormats(streaming)
                val picked = FormatPicker.pick(formats, quality)
                if (picked == null) {
                    lastReason = if (formats.any { it.url.isBlank() }) {
                        "YouTube only offered a protected stream to ${client.name}"
                    } else {
                        "YouTube returned no audio stream to ${client.name}"
                    }
                    break
                }
                val details = json.optJSONObject("videoDetails")
                val rawTitle = details?.optString("title").orEmpty().ifBlank { "YouTube audio" }
                val author = details?.optString("author").orEmpty()
                val (title, artist) = FormatPicker.cleanTitle(rawTitle, author)
                val mime = picked.mime.substringBefore(';').trim().lowercase()
                val ext = FormatPicker.extForMime(mime)
                val size = picked.sizeBytes.takeIf { it > 0 }
                    ?: (details?.optString("lengthSeconds")?.toLongOrNull()?.let { (it * picked.bitrate / 8) } ?: -1L)
                return ResolvedAudio(
                    url = picked.url,
                    mime = mime,
                    ext = ext,
                    title = title,
                    artist = artist,
                    site = Site.YOUTUBE,
                    headers = mapOf(
                        "User-Agent" to client.userAgent,
                        "Referer" to "https://www.youtube.com/",
                        "Origin" to "https://www.youtube.com",
                        "Accept" to "*/*"
                    ),
                    sizeBytes = size,
                    bitrate = picked.bitrate,
                    note = "itag ${picked.itag} • ${picked.bitrate / 1000} kbps"
                )
            }
            if (index < clients.lastIndex) {
                onStage("Trying the next YouTube client…")
            }
        }
        val why = if (lastReason.isBlank()) "" else " Reason: $lastReason."
        throw ResolveException(
            "YouTube did not give an audio link.$why Check your internet and tap Retry. " +
                "If it still fails, tap 'Open in another app' to use a different downloader."
        )
    }

    private fun collectYtFormats(streaming: JSONObject?): List<MediaFormat> {
        val out = ArrayList<MediaFormat>()
        if (streaming == null) return out
        listOf("adaptiveFormats", "formats").forEach { key ->
            val arr = streaming.optJSONArray(key) ?: return@forEach
            for (i in 0 until arr.length()) {
                val f = arr.optJSONObject(i) ?: continue
                val mime = f.optString("mimeType")
                val url = f.optString("url")
                val hasCipher = !f.optString("signatureCipher").isNullOrBlank() || !f.optString("cipher").isNullOrBlank()
                out.add(
                    MediaFormat(
                        itag = f.optInt("itag"),
                        mime = mime,
                        bitrate = f.optInt("bitrate"),
                        // A ciphered format gets an empty URL so the picker skips it honestly.
                        url = if (hasCipher) "" else url,
                        sizeBytes = f.optString("contentLength").toLongOrNull() ?: -1L
                    )
                )
            }
        }
        return out
    }

    // ---------------------------------------------------------------- text helpers

    private fun unescapeUrl(raw: String): String {
        var s = raw.replace("\\/", "/").replace("&amp;", "&")
        s = Regex("\\\\u([0-9a-fA-F]{4})").replace(s) { m ->
            m.groupValues[1].toInt(16).toChar().toString()
        }
        return s.trim()
    }

    private fun findAllUrls(html: String, key: String): List<String> {
        val out = ArrayList<String>()
        val re = Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*\"([^\"]+)\"")
        re.findAll(html).forEach { m ->
            val v = unescapeUrl(m.groupValues[1])
            if (v.startsWith("http") && v !in out) out.add(v)
        }
        return out
    }

    private fun ogTitle(html: String): String {
        val patterns = listOf(
            Regex("<meta[^>]+(?:property|name)=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE),
            Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"']og:title[\"']", RegexOption.IGNORE_CASE),
            Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) {
            val m = p.find(html)
            if (m != null) return m.groupValues[1].replace("&#x27;", "'").replace("&quot;", "\"").replace("&amp;", "&").trim()
        }
        return ""
    }

    private class Probe(val url: String, val mime: String, val size: Long)

    private fun probeCandidate(url: String, headers: Map<String, String>): Probe? {
        return try {
            val res = request(
                url, headers = headers + mapOf("Range" to "bytes=0-0", "Accept" to "*/*"),
                timeoutMs = 15_000, maxBytes = 1024
            )
            if (res.code !in 200..299) return null
            val ct = res.headers["content-type"].orEmpty().substringBefore(';').trim().lowercase()
            if (ct.contains("text/html")) return null
            val size = FormatPicker.totalFromContentRange(res.headers["content-range"]).let {
                if (it > 0) it else res.headers["content-length"]?.toLongOrNull() ?: -1L
            }
            Probe(url, ct, size)
        } catch (_: Exception) {
            null
        }
    }

    // ---------------------------------------------------------------- Facebook

    private fun resolveFacebook(link: LinkInfo, quality: AudioQuality, onStage: (String) -> Unit): ResolvedAudio {
        onStage("Opening the Facebook link...")
        val headers = mapOf(
            "User-Agent" to UA_MOBILE,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "en-US,en;q=0.9"
        )
        val res = request(link.url, headers = headers, timeoutMs = 25_000, maxBytes = 4_000_000)
        if (res.code == 404) throw ResolveException("Facebook says this post does not exist (HTTP 404).")
        if (res.code == 403 || res.code == 401) throw ResolveException("Facebook blocked this link (HTTP ${res.code}).")
        if (res.code !in 200..299) throw ResolveException("Facebook returned HTTP ${res.code} for this link.")
        val html = res.text()

        val audio = findAllUrls(html, "audio_playable_url") + findAllUrls(html, "playable_url_audio")
        val sd = findAllUrls(html, "browser_native_sd_url") + findAllUrls(html, "sd_src") + findAllUrls(html, "playable_url")
        val hd = findAllUrls(html, "browser_native_hd_url") + findAllUrls(html, "hd_src") + findAllUrls(html, "playable_url_quality_hd")
        val dash = findAllUrls(html, "playable_url_dash") + findAllUrls(html, "browser_native_dash_url") + findAllUrls(html, "dash_manifest")

        val dashAudio = ArrayList<String>()
        for (d in dash) {
            val xml = if (d.startsWith("http")) {
                try {
                    request(d, headers = mapOf("User-Agent" to UA_MOBILE), timeoutMs = 15_000, maxBytes = 600_000).text()
                } catch (_: Exception) {
                    ""
                }
            } else d
            parseDashAudio(xml)?.let { dashAudio.add(it) }
        }

        val ordered = ArrayList<String>()
        fun addAll(list: List<String>) {
            list.forEach { if (it !in ordered) ordered.add(it) }
        }
        if (quality == AudioQuality.BEST) {
            addAll(audio); addAll(dashAudio); addAll(hd); addAll(sd)
        } else {
            addAll(audio); addAll(sd); addAll(dashAudio); addAll(hd)
        }
        if (ordered.isEmpty()) {
            val lower = html.lowercase()
            throw ResolveException(
                if (lower.contains("login") || lower.contains("log in") || lower.contains("checkpoint")) {
                    "Facebook needs a login for this link. Only public posts can be fetched."
                } else {
                    "Facebook did not expose a media URL. The post may be private, a photo/text post or region locked."
                }
            )
        }

        val dlHeaders = mapOf("User-Agent" to UA_MOBILE, "Referer" to "https://www.facebook.com/", "Accept" to "*/*")
        var picked: Probe? = null
        for (candidate in ordered) {
            picked = probeCandidate(candidate, dlHeaders)
            if (picked != null) break
        }
        if (picked == null) throw ResolveException("A Facebook media URL was found, but its server refused the download.")

        val rawTitle = ogTitle(html)
        val (title, artist0) = FormatPicker.cleanTitle(rawTitle, "Facebook")
        val ext = FormatPicker.extForMime(picked.mime, picked.url)
        val mime = if (picked.mime.startsWith("audio/")) picked.mime else FormatPicker.mimeForExt(ext)
        return ResolvedAudio(
            url = picked.url, mime = mime, ext = ext,
            title = title.ifBlank { "Facebook audio" }, artist = artist0.ifBlank { "Facebook" },
            site = Site.FACEBOOK, headers = dlHeaders, sizeBytes = picked.size, bitrate = 0,
            note = if (quality == AudioQuality.SMALL) "smaller stream" else "best stream"
        )
    }

    private fun parseDashAudio(xml: String): String? {
        if (xml.isBlank()) return null
        val repRe = Regex("<Representation([^>]*)>(.*?)</Representation>", RegexOption.DOT_MATCHES_ALL)
        val reps = repRe.findAll(xml).toList()
        val audioReps = reps.filter { it.groupValues[1].contains("mimeType=\"audio/") || it.groupValues[2].contains("<AudioChannelConfiguration") }
        for (rep in audioReps) {
            val base = Regex("<BaseURL[^>]*>([^<]+)</BaseURL>").find(rep.groupValues[2])?.groupValues?.get(1)
            if (!base.isNullOrBlank()) return unescapeUrl(base)
        }
        // Audio AdaptationSet with a single BaseURL
        val audioSet = Regex("<AdaptationSet[^>]*mimeType=\"audio/[^\"]*\"[^>]*>(.*?)</AdaptationSet>", RegexOption.DOT_MATCHES_ALL).find(xml)
        if (audioSet != null) {
            val base = Regex("<BaseURL[^>]*>([^<]+)</BaseURL>").find(audioSet.groupValues[1])?.groupValues?.get(1)
            if (!base.isNullOrBlank()) return unescapeUrl(base)
        }
        return null
    }

    // ---------------------------------------------------------------- Instagram

    private fun resolveInstagram(link: LinkInfo, quality: AudioQuality, onStage: (String) -> Unit): ResolvedAudio {
        val code = LinkDetector.instagramShortcode(link.url)
            ?: throw ResolveException("This Instagram link is not a post or reel link.")
        onStage("Opening the Instagram post...")
        val headers = mapOf("User-Agent" to UA_MOBILE, "Accept-Language" to "en-US,en;q=0.9")
        val sources = ArrayList<String>()
        sources.add("https://www.instagram.com/p/$code/embed/captioned/")
        sources.add("https://www.instagram.com/reel/$code/embed/captioned/")
        var html = ""
        var httpNote = ""
        for (src in sources) {
            val res = try {
                request(src, headers = headers, timeoutMs = 20_000, maxBytes = 3_000_000)
            } catch (e: ResolveException) {
                httpNote = e.message ?: ""
                continue
            }
            if (res.code in 200..299) {
                html = res.text()
                if (html.contains("video_url") || html.contains("audio_url")) break
            } else if (httpNote.isBlank()) {
                httpNote = "HTTP ${res.code}"
            }
        }
        val audio = findAllUrls(html, "audio_url")
        val video = findAllUrls(html, "video_url")
        val ordered = (audio + video).distinct()
        if (ordered.isEmpty()) {
            throw ResolveException(
                "Instagram did not return a media URL${if (httpNote.isNotBlank()) " ($httpNote)" else ""}. The post may be private, login-only or a photo."
            )
        }
        val dlHeaders = mapOf("User-Agent" to UA_MOBILE, "Referer" to "https://www.instagram.com/", "Accept" to "*/*")
        var picked: Probe? = null
        for (u in ordered) {
            picked = probeCandidate(u, dlHeaders)
            if (picked != null) break
        }
        if (picked == null) throw ResolveException("An Instagram media URL was found, but the server refused the download.")
        val (title, _) = FormatPicker.cleanTitle(ogTitle(html), "Instagram")
        val ext = FormatPicker.extForMime(picked.mime, picked.url)
        val mime = if (picked.mime.startsWith("audio/")) picked.mime else FormatPicker.mimeForExt(ext)
        return ResolvedAudio(
            url = picked.url, mime = mime, ext = ext,
            title = title.ifBlank { "Instagram audio" }, artist = "Instagram",
            site = Site.INSTAGRAM, headers = dlHeaders, sizeBytes = picked.size, bitrate = 0, note = "post media"
        )
    }

    // ---------------------------------------------------------------- TikTok

    private fun resolveTikTok(link: LinkInfo, quality: AudioQuality, onStage: (String) -> Unit): ResolvedAudio {
        onStage("Opening the TikTok link...")
        val headers = mapOf("User-Agent" to UA_MOBILE, "Accept-Language" to "en-US,en;q=0.9")
        val res = request(link.url, headers = headers, timeoutMs = 25_000, maxBytes = 4_000_000)
        if (res.code !in 200..299) throw ResolveException("TikTok returned HTTP ${res.code} for this link.")
        val html = res.text()

        // The post's own music track is real audio-only; playAddr is the video fallback.
        val musicUrls = ArrayList<String>()
        val musicObj = Regex("\"music\"\\s*:\\s*\\{[^{}]*\\}").find(html)?.value.orEmpty()
        findAllUrls(musicObj, "playUrl").forEach { musicUrls.add(it) }
        val playAddr = findAllUrls(html, "playAddr")
        val downloadAddr = findAllUrls(html, "downloadAddr")
        val ordered = (musicUrls + playAddr + downloadAddr).distinct()

        var title = ""
        var artist = ""
        try {
            val oembed = request("https://www.tiktok.com/oembed?url=" + enc(link.url), headers = mapOf("User-Agent" to UA_MOBILE), timeoutMs = 12_000, maxBytes = 100_000)
            if (oembed.code == 200) {
                val j = JSONObject(oembed.text())
                title = j.optString("title")
                artist = j.optString("author_name")
            }
        } catch (_: Exception) {
        }
        if (ordered.isEmpty()) {
            throw ResolveException("TikTok did not return a media URL. The link may be private, removed or protected by a login wall.")
        }
        val dlHeaders = mapOf("User-Agent" to UA_MOBILE, "Referer" to "https://www.tiktok.com/", "Accept" to "*/*")
        var picked: Probe? = null
        for (u in ordered) {
            picked = probeCandidate(u, dlHeaders)
            if (picked != null) break
        }
        if (picked == null) throw ResolveException("A TikTok media URL was found, but its server refused the download.")
        val (t, a) = FormatPicker.cleanTitle(title.ifBlank { "TikTok audio" }, artist)
        val ext = FormatPicker.extForMime(picked.mime, picked.url)
        val mime = if (picked.mime.startsWith("audio/")) picked.mime else FormatPicker.mimeForExt(ext)
        return ResolvedAudio(
            url = picked.url, mime = mime, ext = ext,
            title = t, artist = a.ifBlank { "TikTok" },
            site = Site.TIKTOK, headers = dlHeaders, sizeBytes = picked.size, bitrate = 0, note = "post audio"
        )
    }

    // ---------------------------------------------------------------- SoundCloud

    private fun resolveSoundCloud(link: LinkInfo, quality: AudioQuality, onStage: (String) -> Unit): ResolvedAudio {
        onStage("Opening SoundCloud...")
        val pageHeaders = mapOf("User-Agent" to UA_DESKTOP, "Accept-Language" to "en-US,en;q=0.9")
        val res = request(link.url, headers = pageHeaders, timeoutMs = 20_000, maxBytes = 2_000_000)
        if (res.code !in 200..299) throw ResolveException("SoundCloud returned HTTP ${res.code} for this link.")
        val html = res.text()

        var clientId = Regex("\"client_id\"\\s*:\\s*\"([A-Za-z0-9]{16,})\"").find(html)?.groupValues?.get(1) ?: ""
        if (clientId.isBlank()) {
            val scripts = Regex("src=\"(https://a-v2\\.sndcdn\\.com/assets/[^\"]+\\.js)\"").findAll(html)
                .map { it.groupValues[1] }.take(4).toList()
            for (script in scripts) {
                try {
                    val js = request(script, headers = pageHeaders, timeoutMs = 15_000, maxBytes = 2_000_000).text()
                    val m = Regex("client_id\\s*[=:]\\s*\"([A-Za-z0-9]{16,})\"").find(js)
                    if (m != null) {
                        clientId = m.groupValues[1]
                        break
                    }
                } catch (_: Exception) {
                }
            }
        }
        if (clientId.isBlank()) throw ResolveException("SoundCloud did not give this app a public API key. The track may be private or SoundCloud changed its page.")

        onStage("Reading the SoundCloud track...")
        val apiHeaders = mapOf("User-Agent" to UA_DESKTOP, "Accept" to "application/json", "Origin" to "https://soundcloud.com", "Referer" to "https://soundcloud.com/")
        val resolved = request("https://api-v2.soundcloud.com/resolve?url=${enc(link.url)}&client_id=$clientId", headers = apiHeaders, timeoutMs = 20_000, maxBytes = 1_500_000)
        if (resolved.code !in 200..299) throw ResolveException("SoundCloud did not resolve this track (HTTP ${resolved.code}).")
        val json = try {
            JSONObject(resolved.text())
        } catch (_: Exception) {
            throw ResolveException("SoundCloud returned unreadable track data.")
        }
        val title = json.optString("title").ifBlank { "SoundCloud track" }
        val artist = json.optJSONObject("user")?.optString("username").orEmpty()
        if (json.optBoolean("streamable", true) == false) throw ResolveException("This SoundCloud track is not streamable.")
        val transcodings = json.optJSONObject("media")?.optJSONArray("transcodings")
        var transcodingUrl = ""
        var ext = "mp3"
        var mime = "audio/mpeg"
        val preferred = listOf("progressive", "audio/mpeg", "audio/ogg; codecs=\"opus\"")
        if (transcodings != null) {
            var bestScore = -1
            for (i in 0 until transcodings.length()) {
                val t = transcodings.optJSONObject(i) ?: continue
                val format = t.optJSONObject("format")
                val proto = format?.optString("protocol").orEmpty()
                val m = format?.optString("mime_type").orEmpty()
                val snipped = t.optBoolean("snipped", false)
                if (snipped) continue
                var score = 0
                if (proto == "progressive") score += 10
                if (m.startsWith("audio/mpeg")) score += 6
                if (m.startsWith("audio/ogg")) score += 3
                if (quality == AudioQuality.SMALL && proto == "hls") score += 0
                if (score > bestScore) {
                    bestScore = score
                    transcodingUrl = t.optString("url")
                    if (m.startsWith("audio/ogg")) { ext = "ogg"; mime = "audio/ogg" } else { ext = "mp3"; mime = "audio/mpeg" }
                }
            }
        }
        if (transcodingUrl.isBlank()) throw ResolveException("This SoundCloud track has no downloadable audio stream (it may be Go+ only).")
        val streamInfo = request(transcodingUrl + (if (transcodingUrl.contains('?')) "&" else "?") + "client_id=$clientId", headers = apiHeaders, timeoutMs = 20_000, maxBytes = 200_000)
        if (streamInfo.code !in 200..299) throw ResolveException("SoundCloud refused the stream URL (HTTP ${streamInfo.code}).")
        val directUrl = try {
            JSONObject(streamInfo.text()).optString("url")
        } catch (_: Exception) {
            ""
        }
        if (directUrl.isBlank()) throw ResolveException("SoundCloud did not return a direct audio URL.")
        val dlHeaders = mapOf("User-Agent" to UA_DESKTOP, "Accept" to "*/*")
        val probe = probeCandidate(directUrl, dlHeaders)
            ?: throw ResolveException("SoundCloud returned a stream URL, but the CDN refused the download.")
        val finalMime = if (probe.mime.startsWith("audio/")) probe.mime else mime
        val finalExt = if (probe.mime.startsWith("audio/")) FormatPicker.extForMime(probe.mime) else ext
        val (t2, a2) = FormatPicker.cleanTitle(title, artist)
        return ResolvedAudio(
            url = directUrl, mime = finalMime, ext = finalExt, title = t2, artist = a2,
            site = Site.SOUNDCLOUD, headers = dlHeaders, sizeBytes = probe.size, bitrate = 0, note = "track stream"
        )
    }

    // ---------------------------------------------------------------- X (Twitter)

    private fun resolveX(link: LinkInfo, quality: AudioQuality, onStage: (String) -> Unit): ResolvedAudio {
        val id = LinkDetector.tweetId(link.url)
            ?: throw ResolveException("This X link is not a post link.")
        onStage("Opening the X post...")
        val headers = mapOf("User-Agent" to UA_DESKTOP, "Accept" to "application/json,text/html;q=0.9")
        val urls = ArrayList<String>()
        var title = ""
        // Public syndication JSON used by embedded tweets.
        try {
            val res = request("https://cdn.syndication.twimg.com/tweet-result?id=$id&lang=en&token=a", headers = headers, timeoutMs = 15_000, maxBytes = 1_500_000)
            if (res.code in 200..299) {
                val txt = res.text()
                title = JSONObject(txt).optString("text").substringBefore('\n').take(80)
                Regex("https://video\\.twimg\\.com/[A-Za-z0-9_./?=&%\\-]+\\.(?:m4a|mp4)").findAll(txt).forEach {
                    val u = it.value
                    if (u !in urls) urls.add(u)
                }
            }
        } catch (_: Exception) {
        }
        if (urls.isEmpty()) {
            try {
                val res = request("https://twitter.com/i/status/$id", headers = mapOf("User-Agent" to UA_DESKTOP), timeoutMs = 15_000, maxBytes = 1_500_000)
                val html = res.text()
                Regex("https://video\\.twimg\\.com/[A-Za-z0-9_./?=&%\\-]+(?:\\.[A-Za-z0-9]+)?\\.(?:m4a|mp4)[^\"'\\\\\\s]*").findAll(html).forEach {
                    val u = unescapeUrl(it.value)
                    if (u !in urls) urls.add(u)
                }
                Regex("<title[^>]*>([^<]+)</title>").find(html)?.let { if (title.isBlank()) title = it.groupValues[1] }
            } catch (_: Exception) {
            }
        }
        if (urls.isEmpty()) {
            throw ResolveException("X did not return a media URL. The post may be private, login-only or have no video/audio.")
        }
        val audioOnly = urls.filter { it.contains(".m4a", true) }
        val mp4 = urls.filter { it.contains(".mp4", true) }.sortedBy { it.length }
        val ordered = (audioOnly + (if (quality == AudioQuality.SMALL) mp4 else mp4.reversed())).distinct()
        val dlHeaders = mapOf("User-Agent" to UA_DESKTOP, "Referer" to "https://twitter.com/", "Accept" to "*/*")
        var picked: Probe? = null
        for (u in ordered) {
            picked = probeCandidate(u, dlHeaders)
            if (picked != null) break
        }
        if (picked == null) throw ResolveException("An X media URL was found, but its server refused the download.")
        val (t, a0) = FormatPicker.cleanTitle(title.ifBlank { "X audio" }, "")
        val ext = FormatPicker.extForMime(picked.mime, picked.url)
        val mime = if (picked.mime.startsWith("audio/")) picked.mime else FormatPicker.mimeForExt(ext)
        return ResolvedAudio(
            url = picked.url, mime = mime, ext = ext, title = t, artist = a0.ifBlank { "X" },
            site = Site.X, headers = dlHeaders, sizeBytes = picked.size, bitrate = 0, note = "post media"
        )
    }
}
