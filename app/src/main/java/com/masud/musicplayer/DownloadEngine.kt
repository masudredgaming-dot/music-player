package com.masud.musicplayer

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

/**
 * A ready-to-download stream found by [DownloadEngine]. When [hlsPlaylist] is not blank the
 * media is an HLS playlist (fMP4 audio): the downloader fetches the init file and all
 * segments and joins them into one .m4a file.
 */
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
    val note: String,
    val hlsPlaylist: String = "",
    // Identifies the resolver client that produced this URL (for example "VISIONOS/1.02").
    // A failed download adds it to an avoid set so the next resolve picks another client.
    val clientKey: String = ""
)

/**
 * Framework-only media resolver. It speaks plain HTTPS to the sites, the same way a browser
 * does, and returns a direct media URL. No JavaScript engine, no external server, no extra
 * library. The protocol details follow the open-source yt-dlp and NewPipeExtractor clients:
 * YouTube InnerTube app clients, the Facebook embed player JSON and the TikTok web data JSON.
 * Every result is probed with a real Range request before it is returned, so a URL that is
 * refused by the CDN is skipped and the next client/candidate is tried.
 */
object DownloadEngine {
    const val UA_DESKTOP =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    const val UA_MOBILE =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val VR_APP = "com.google." + "android.apps.youtube.vr.oculus/"
    private const val VR_SYS = " (Linux; U; Android 12; en_US; Quest 3 Build/SQ3A.220605.009.A1; Cronet/132.0.6834.83)"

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

    fun resolve(
        link: LinkInfo,
        quality: AudioQuality,
        avoidClients: Set<String> = emptySet(),
        onStage: (String) -> Unit
    ): ResolvedAudio {
        return when (link.site) {
            Site.DIRECT -> resolveDirect(link, onStage)
            Site.YOUTUBE -> resolveYouTube(link, quality, onStage, avoidClients)
            Site.FACEBOOK -> resolveFacebook(link, quality, onStage)
            Site.INSTAGRAM -> resolveInstagram(link, quality, onStage)
            Site.TIKTOK -> resolveTikTok(link, quality, onStage)
            Site.SOUNDCLOUD -> resolveSoundCloud(link, quality, onStage)
            Site.X -> resolveX(link, quality, onStage)
            Site.VIMEO, Site.DAILYMOTION -> resolveOpenPage(link, onStage)
            Site.UNKNOWN -> throw ResolveException(
                "This site is not supported. Use YouTube, Facebook, Instagram, TikTok, SoundCloud, X, Vimeo, Dailymotion or a direct media link."
            )
        }
    }

    /** v6.0.0: Vimeo and Dailymotion pages. Reads the page and takes a direct audio or media URL when the page offers one; otherwise asks the user to use the downloader tool. */
    private fun resolveOpenPage(link: LinkInfo, onStage: (String) -> Unit): ResolvedAudio {
        onStage("Reading the ${link.site.label} page...")
        val page = request(link.url, headers = mapOf("User-Agent" to UA_DESKTOP, "Accept-Language" to "en-US,en;q=0.9"))
        if (page.code !in 200..299) throw ResolveException("The ${link.site.label} page returned HTTP ${page.code}.")
        val html = page.text()
        val m = Regex("https:\\\\?/\\\\?/[^\"'\\\\ ]+?\\.(?:m4a|mp3|aac)(?:\\?[^\"'\\\\ ]*)?", RegexOption.IGNORE_CASE).find(html)
            ?: Regex("https://[^\"' ]+?\\.(?:mp4)(?:\\?[^\"' ]*)?", RegexOption.IGNORE_CASE).find(html)
        val raw = m?.value?.replace("\\/", "/")?.replace("\\u0026", "&") ?: throw ResolveException(
            "In-app audio for ${link.site.label} is not available for this link. Use the open-source downloader tool for it."
        )
        val probe = request(raw, headers = mapOf("User-Agent" to UA_DESKTOP, "Range" to "bytes=0-0"))
        if (probe.code !in 200..299) throw ResolveException("The ${link.site.label} media link was refused (HTTP ${probe.code}). Use the open-source downloader tool.")
        val mime = if (raw.contains(".mp4", true)) "audio/mp4" else if (raw.contains(".mp3", true)) "audio/mpeg" else "audio/mp4"
        val ext = if (raw.contains(".mp3", true)) "mp3" else "m4a"
        return ResolvedAudio(raw, mime, ext, "${link.site.label} audio", "", link.site, mapOf("User-Agent" to UA_DESKTOP), -1L, 0, "")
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
        val extras: JSONObject,
        val thirdPartyEmbed: Boolean = false
    ) {
        val key: String get() = "$name/$version"
    }

    /**
     * InnerTube clients in order of reliability without sign-in. The versions are the ones
     * the open-source yt-dlp client currently sends. Old VR builds still return plain
     * (non-SABR) stream URLs; newer clients are kept as fallbacks. Every client is probed
     * on the CDN, so if one is refused the next one is tried.
     */
    private fun ytClients(): List<YtClient> {
        fun vr(version: String, ua: String = VR_APP + version + VR_SYS, os: String = "Android", osVersion: String = "12") = YtClient(
            28, "ANDROID_VR", version, ua,
            JSONObject()
                .put("clientName", "ANDROID_VR")
                .put("clientVersion", version)
                .put("deviceMake", "Oculus")
                .put("deviceModel", "Quest 3")
                .put("androidSdkVersion", 32)
                .put("osName", os)
                .put("osVersion", osVersion)
                .put("hl", "en")
                .put("gl", "US")
                .put("utcOffsetMinutes", 0)
        )
        fun android(version: String) = YtClient(
            3, "ANDROID", version,
            "com.google.android.youtube/$version (Linux; U; Android 11) gzip",
            JSONObject()
                .put("clientName", "ANDROID")
                .put("clientVersion", version)
                .put("androidSdkVersion", 30)
                .put("osName", "Android")
                .put("osVersion", "11")
                .put("hl", "en")
                .put("gl", "US")
        )
        fun ios(version: String, osVersion: String) = YtClient(
            5, "IOS", version,
            "com.google.ios.youtube/$version (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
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
        // Same client table as yt-dlp 2026.11.23: VISIONOS is a default client and needs no
        // PO token for most videos. android_vr 1.65.10 is intentionally left out because
        // YouTube started answering 403 for all its formats in August 2026.
        val vision = YtClient(
            101, "VISIONOS", "1.02",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            JSONObject()
                .put("clientName", "VISIONOS")
                .put("clientVersion", "1.02")
                .put("deviceMake", "Apple")
                .put("deviceModel", "RealityDevice17,1")
                .put("osName", "visionOS")
                .put("osVersion", "26.5.23O471")
                .put("hl", "en")
                .put("gl", "US")
        )
        val tvSimpy = YtClient(
            75, "TVHTML5_SIMPLY", "1.0",
            "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
            JSONObject()
                .put("clientName", "TVHTML5_SIMPLY")
                .put("clientVersion", "1.0")
                .put("hl", "en")
                .put("gl", "US")
        )
        val embeddedUA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.5 Safari/605.1.15,gzip(gfe)"
        val webEmbedded = YtClient(
            56, "WEB_EMBEDDED_PLAYER", "2.20260708.00.00", embeddedUA,
            JSONObject()
                .put("clientName", "WEB_EMBEDDED_PLAYER")
                .put("clientVersion", "2.20260708.00.00")
                .put("userAgent", embeddedUA)
                .put("hl", "en")
                .put("gl", "US"),
            thirdPartyEmbed = true
        )
        val web = YtClient(
            1, "WEB", "2.20260708.00.00", UA_DESKTOP,
            JSONObject()
                .put("clientName", "WEB")
                .put("clientVersion", "2.20260708.00.00")
                .put("hl", "en")
                .put("gl", "US")
        )
        return listOf(
            vision,
            vr("1.60.19"),
            vr("1.61.48"),
            ios("21.26.4", "18.3.2.22D82"),
            ios("20.49.6", "18.3.2.22D82"),
            ios("20.10.4", "18.0"),
            android("21.26.364"),
            android("20.10.35"),
            tvSimpy,
            webEmbedded,
            web
        )
    }

    private fun resolveYouTube(
        link: LinkInfo,
        quality: AudioQuality,
        onStage: (String) -> Unit,
        avoidClients: Set<String> = emptySet()
    ): ResolvedAudio {
        val videoId = link.videoId ?: throw ResolveException("This YouTube link has no video id. Use a video link.")
        val allClients = ytClients()
        val fresh = allClients.filter { it.key !in avoidClients }
        // When every client was already refused, start over instead of giving up.
        val clients = if (fresh.isEmpty()) allClients else fresh
        var lastReason = ""
        for ((index, client) in clients.withIndex()) {
            val context = JSONObject().put("client", client.extras)
            if (client.thirdPartyEmbed) {
                context.put("thirdParty", JSONObject().put("embedUrl", "https://www.reddit.com/"))
            }
            val body = JSONObject()
                .put("context", context)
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
                        try { Thread.sleep(450L) } catch (_: InterruptedException) {
            // harmless: optional call, failure is safe to ignore
        }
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
                        try { Thread.sleep(450L) } catch (_: InterruptedException) {
            // harmless: optional call, failure is safe to ignore
        }
                        continue
                    }
                    break
                }
                val json = try {
                    JSONObject(res.text())
                } catch (_: Exception) {
                    lastReason = "YouTube returned an unreadable answer"
                    if (attempt < 2) {
                        try { Thread.sleep(350L) } catch (_: InterruptedException) {
            // harmless: optional call, failure is safe to ignore
        }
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
                    break
                }
                val streaming = json.optJSONObject("streamingData")
                val formats = collectYtFormats(streaming)
                val pickedList = ytCandidates(formats, quality)
                if (pickedList.isEmpty()) {
                    lastReason = if (formats.any { it.url.isBlank() }) {
                        "YouTube only offered a protected stream to ${client.name}"
                    } else {
                        "YouTube returned no audio stream to ${client.name}"
                    }
                    break
                }
                val dlHeaders = mapOf(
                    "User-Agent" to client.userAgent,
                    "Referer" to "https://www.youtube.com/",
                    "Origin" to "https://www.youtube.com",
                    "Accept" to "*/*",
                    "Accept-Encoding" to "identity"
                )
                // The CDN must accept this exact URL with the same headers the download
                // will send. If the first choice is refused (403/410), try another audio
                // stream from the same client (for example itag 18 muxed mp4), then move
                // on to the next client.
                var picked: MediaFormat? = null
                var probe: Probe? = null
                for (cand in pickedList) {
                    val p = probeCandidate(cand.url, dlHeaders)
                    if (p != null) {
                        picked = cand
                        probe = p
                        break
                    }
                }
                if (picked == null || probe == null) {
                    lastReason = "The media server refused ${client.name} (HTTP 403/410)"
                    onStage("YouTube ${client.name} refused, trying the next client…")
                    break
                }
                val details = json.optJSONObject("videoDetails")
                val rawTitle = details?.optString("title").orEmpty().ifBlank { "YouTube audio" }
                val author = details?.optString("author").orEmpty()
                val (title, artist) = FormatPicker.cleanTitle(rawTitle, author)
                val mime = picked.mime.substringBefore(';').trim().lowercase()
                val ext = FormatPicker.extForMime(mime)
                val size = if (probe.size > 0) probe.size else picked.sizeBytes.takeIf { it > 0 }
                    ?: (details?.optString("lengthSeconds")?.toLongOrNull()?.let { (it * picked.bitrate / 8) } ?: -1L)
                return ResolvedAudio(
                    url = picked.url,
                    mime = if (probe.mime.startsWith("audio/")) probe.mime else mime,
                    ext = ext,
                    title = title,
                    artist = artist,
                    site = Site.YOUTUBE,
                    headers = dlHeaders,
                    sizeBytes = size,
                    bitrate = picked.bitrate,
                    note = "itag ${picked.itag} • ${client.name} • ${picked.bitrate / 1000} kbps",
                    clientKey = client.key
                )
            }
            if (index < clients.lastIndex) {
                onStage("Trying the next YouTube client…")
            }
        }
        val why = if (lastReason.isBlank()) "" else " Reason: $lastReason."
        throw ResolveException(
            "YouTube did not give an audio link.$why Check your internet and tap Retry. " +
                "If it still fails, use 'Open in browser' or 'Share link' to use another app."
        )
    }

    /** The preferred stream first, then other usable audio streams as fallbacks. */
    private fun ytCandidates(formats: List<MediaFormat>, quality: AudioQuality): List<MediaFormat> {
        val out = ArrayList<MediaFormat>()
        fun add(f: MediaFormat?) {
            if (f != null && f.url.isNotBlank() && out.none { it.url == f.url }) out.add(f)
        }
        add(FormatPicker.pick(formats, quality))
        val usable = formats.filter { it.url.isNotBlank() }
        // Plain (no n-param) streams first, m4a before webm, higher bitrate first.
        usable.sortedWith(
            compareBy<MediaFormat> { it.nProtected }
                .thenBy { if (it.mime.startsWith("audio/mp4", true)) 0 else 1 }
                .thenByDescending { it.bitrate }
        ).forEach { add(it) }
        return out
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
                val itag = f.optInt("itag")
                // Muxed MP4 (itag 18 and similar) carries audio + video. Offer it as an audio
                // fallback so a download can still finish when no audio-only stream works.
                val hasAudio = !f.optString("audioQuality").isNullOrBlank() || f.optInt("audioChannels", 0) > 0 || itag == 18
                val isAudio = mime.lowercase().startsWith("audio/")
                val isMuxedMp4 = !isAudio && mime.lowercase().startsWith("video/mp4") && hasAudio
                if (!isAudio && !isMuxedMp4) continue
                out.add(
                    MediaFormat(
                        itag = itag,
                        mime = if (isMuxedMp4) "audio/mp4" else mime,
                        bitrate = f.optInt("bitrate"),
                        // A ciphered format gets an empty URL so the picker skips it honestly.
                        url = if (hasCipher) "" else url,
                        sizeBytes = f.optString("contentLength").toLongOrNull() ?: -1L,
                        nProtected = Regex("[?&]n=").containsMatchIn(url)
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
            if (m != null) return m.groupValues[1]
                .replace("&#x27;", "'").replace("&quot;", "\"").replace("&amp;", "&")
                .replace("&#039;", "'").replace("&lt;", "<").replace("&gt;", ">")
                .trim()
        }
        return ""
    }

    private class Probe(val url: String, val mime: String, val size: Long)

    private fun probeCandidate(url: String, headers: Map<String, String>): Probe? {
        return try {
            val res = request(
                url,
                headers = headers + mapOf(
                    "Range" to "bytes=0-15",
                    "Accept" to "*/*",
                    "Accept-Encoding" to "identity"
                ),
                timeoutMs = 15_000, maxBytes = 64
            )
            if (res.code !in 200..299) return null
            val ct = res.headers["content-type"].orEmpty().substringBefore(';').trim().lowercase()
            if (ct.contains("text/html") || ct.contains("application/json") || ct.contains("text/plain")) return null
            val size = FormatPicker.totalFromContentRange(res.headers["content-range"]).let {
                if (it > 0) it else res.headers["content-length"]?.toLongOrNull() ?: -1L
            }
            // Trust the real file header over the server label: TikTok sounds are sometimes
            // labelled video/mp4 but start with an ID3 (MP3) header.
            Probe(url, sniffMime(res.body) ?: ct, size)
        } catch (_: Exception) {
            null
        }
    }

    private fun sniffMime(b: ByteArray): String? {
        if (b.size >= 4 && b[0].toInt() == 0x49 && b[1].toInt() == 0x44 && b[2].toInt() == 0x33) return "audio/mpeg"
        if (b.size >= 2) {
            val b0 = b[0].toInt() and 0xFF
            val b1 = b[1].toInt() and 0xFF
            if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) {
                // ADTS AAC: layer bits are 00; MPEG audio layer is 01/10/11.
                return if ((b1 and 0x06) == 0x00) "audio/aac" else "audio/mpeg"
            }
        }
        if (b.size >= 8) {
            val tag = String(b, 0, 4, Charsets.ISO_8859_1)
            val at4 = String(b, 4, 4, Charsets.ISO_8859_1)
            if (at4 == "ftyp") return "audio/mp4"
            if (tag == "OggS") return "audio/ogg"
            if (tag == "fLaC") return "audio/flac"
            if (tag == "RIFF" && b.size >= 12 && String(b, 8, 4, Charsets.ISO_8859_1) == "WAVE") return "audio/wav"
        }
        return null
    }

    // ---------------------------------------------------------------- Facebook

    /**
     * The public embed player page (`/video/embed?video_id=...`) exposes its MP4 URLs as
     * JSON fields (hd_src, sd_src, browser_native_hd_url, ...). This is the same source the
     * yt-dlp Facebook extractor reads. A desktop User-Agent is required; the mobile page
     * answers with HTTP 400.
     */
    private fun fbUrlsFromHtml(html: String, quality: AudioQuality): List<String> {
        val audio = findAllUrls(html, "audio_playable_url") + findAllUrls(html, "playable_url_audio")
        val sd = findAllUrls(html, "browser_native_sd_url") + findAllUrls(html, "sd_src") + findAllUrls(html, "playable_url")
        val hd = findAllUrls(html, "browser_native_hd_url") + findAllUrls(html, "hd_src") + findAllUrls(html, "playable_url_quality_hd")
        val dash = findAllUrls(html, "playable_url_dash") + findAllUrls(html, "browser_native_dash_url") + findAllUrls(html, "dash_manifest")
        val ordered = ArrayList<String>()
        fun addAll(list: List<String>) {
            list.forEach { if (it !in ordered) ordered.add(it) }
        }
        if (quality == AudioQuality.BEST) {
            addAll(audio); addAll(hd); addAll(sd); addAll(dash)
        } else {
            addAll(audio); addAll(sd); addAll(hd); addAll(dash)
        }
        return ordered
    }

    private fun resolveFacebook(link: LinkInfo, quality: AudioQuality, onStage: (String) -> Unit): ResolvedAudio {
        onStage("Opening the Facebook link...")
        val desktopHeaders = mapOf(
            "User-Agent" to UA_DESKTOP,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "en-US,en;q=0.9"
        )
        val mobileHeaders = mapOf(
            "User-Agent" to UA_MOBILE,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "en-US,en;q=0.9"
        )
        val ids = LinkedHashSet<String>()
        LinkDetector.facebookIds(link.url).forEach { ids.add(it) }
        var pageHtml = ""
        var httpCode = 0
        var finalUrl = link.url
        // Follow short links (fb.watch, /share/) and read the page with both user agents.
        for (headers in listOf(desktopHeaders, mobileHeaders)) {
            try {
                val res = request(link.url, headers = headers, timeoutMs = 25_000, maxBytes = 4_000_000)
                httpCode = res.code
                finalUrl = res.finalUrl
                LinkDetector.facebookIds(finalUrl).forEach { ids.add(it) }
                if (res.code in 200..299) {
                    pageHtml = res.text()
                    if (fbUrlsFromHtml(pageHtml, quality).isNotEmpty()) break
                }
            } catch (e: ResolveException) {
                if (pageHtml.isBlank() && httpCode == 0) httpCode = -1
            }
        }
        if (LinkDetector.facebookIds(link.url).isEmpty() && ids.isEmpty() && httpCode == 404) {
            throw ResolveException("Facebook says this post does not exist (HTTP 404).")
        }

        onStage("Reading the Facebook video...")
        val ordered = ArrayList<String>()
        fun addAll(list: List<String>) {
            list.forEach { if (it !in ordered) ordered.add(it) }
        }
        addAll(fbUrlsFromHtml(pageHtml, quality))

        val embedHtml = StringBuilder()
        val embedTargets = ArrayList<String>()
        for (id in ids) {
            embedTargets.add("https://www.facebook.com/video/embed?video_id=$id")
            embedTargets.add("https://www.facebook.com/plugins/video.php?href=${enc(link.url)}&show_text=false")
        }
        if (embedTargets.isEmpty()) {
            embedTargets.add("https://www.facebook.com/plugins/video.php?href=${enc(link.url)}&show_text=false")
        }
        for (target in embedTargets) {
            if (ordered.isNotEmpty()) break
            try {
                val res = request(target, headers = desktopHeaders, timeoutMs = 25_000, maxBytes = 2_000_000)
                if (res.code in 200..299) {
                    val html = res.text()
                    val found = fbUrlsFromHtml(html, quality)
                    if (found.isNotEmpty()) {
                        embedHtml.append(html)
                        addAll(found)
                    }
                }
            } catch (_: ResolveException) {
            // harmless: optional call, failure is safe to ignore
        }
        }

        if (ordered.isEmpty()) {
            val lower = pageHtml.lowercase()
            throw ResolveException(
                when {
                    lower.contains("login") || lower.contains("log in") || lower.contains("checkpoint") ->
                        "Facebook needs a login for this link. Only public videos can be fetched."
                    httpCode == 404 -> "Facebook says this post does not exist (HTTP 404)."
                    httpCode == 403 || httpCode == 401 -> "Facebook blocked this link (HTTP $httpCode)."
                    httpCode > 0 -> "Facebook did not expose a video URL (HTTP $httpCode). The post may be private, a photo/text post or age restricted."
                    else -> "Facebook did not expose a video URL. Check your internet and tap Retry."
                }
            )
        }

        val dlHeaders = mapOf("User-Agent" to UA_DESKTOP, "Referer" to "https://www.facebook.com/", "Accept" to "*/*")
        var picked: Probe? = null
        for (candidate in ordered) {
            picked = probeCandidate(candidate, dlHeaders)
            if (picked != null) break
        }
        if (picked == null) throw ResolveException("A Facebook video URL was found, but its server refused the download.")

        var rawTitle = ogTitle(embedHtml.toString().ifBlank { pageHtml })
        if (rawTitle.isBlank() || rawTitle.equals("Facebook", true)) rawTitle = ogTitle(pageHtml)
        // Facebook often prefixes the title with "19M views · 145K reactions |".
        if (rawTitle.contains('|') && Regex("\\d+[KMB]? (views|reactions|shares)", RegexOption.IGNORE_CASE).containsMatchIn(rawTitle)) {
            rawTitle = rawTitle.substringAfterLast('|').trim()
        }
        val (title, artist0) = FormatPicker.cleanTitle(rawTitle, "Facebook")
        val ext = FormatPicker.extForMime(picked.mime, picked.url)
        val mime = if (picked.mime.startsWith("audio/")) picked.mime else FormatPicker.mimeForExt(ext)
        val artist = if (artist0.equals("Facebook", true)) "" else artist0
        val fbNote = if (picked.mime == "video/mp4") "mp4 audio" else (if (quality == AudioQuality.SMALL) "smaller stream" else "best stream")
        return ResolvedAudio(
            url = picked.url, mime = mime, ext = ext,
            title = title.ifBlank { "Facebook video" }, artist = artist,
            site = Site.FACEBOOK, headers = dlHeaders, sizeBytes = picked.size, bitrate = 0,
            note = fbNote
        )
    }

    // ---------------------------------------------------------------- Instagram

    private fun resolveInstagram(link: LinkInfo, quality: AudioQuality, onStage: (String) -> Unit): ResolvedAudio {
        val code = LinkDetector.instagramShortcode(link.url)
            ?: throw ResolveException("This Instagram link is not a post or reel link.")
        onStage("Opening the Instagram post...")
        val headers = mapOf(
            "User-Agent" to UA_MOBILE,
            "Accept-Language" to "en-US,en;q=0.9",
            "X-IG-App-ID" to "936619743392459"
        )
        val sources = ArrayList<String>()
        sources.add("https://www.instagram.com/p/$code/embed/captioned/")
        sources.add("https://www.instagram.com/reel/$code/embed/captioned/")
        sources.add("https://www.instagram.com/p/$code/embed/")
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
                val body = res.text()
                if (body.contains("video_url") || body.contains("audio_url")) {
                    html = body
                    break
                }
                if (httpNote.isBlank()) httpNote = "login wall"
            } else if (httpNote.isBlank()) {
                httpNote = "HTTP ${res.code}"
            }
        }
        val audio = findAllUrls(html, "audio_url")
        val video = findAllUrls(html, "video_url")
        val ordered = (audio + video).distinct()
        if (ordered.isEmpty()) {
            throw ResolveException(
                "Instagram did not return a media URL${if (httpNote.isNotBlank()) " ($httpNote)" else ""}. " +
                    "Instagram now needs a login for most posts from this network. Only public posts can be fetched."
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
            title = title.ifBlank { "Instagram media" }, artist = "",
            site = Site.INSTAGRAM, headers = dlHeaders, sizeBytes = picked.size, bitrate = 0, note = "post media"
        )
    }

    // ---------------------------------------------------------------- TikTok

    private fun resolveTikTok(link: LinkInfo, quality: AudioQuality, onStage: (String) -> Unit): ResolvedAudio {
        onStage("Opening the TikTok link...")
        val headers = mapOf("User-Agent" to UA_MOBILE, "Accept-Language" to "en-US,en;q=0.9")
        val res = request(link.url, headers = headers, timeoutMs = 25_000, maxBytes = 5_000_000)
        if (res.code !in 200..299) throw ResolveException("TikTok returned HTTP ${res.code} for this link.")
        val html = res.text()
        // A short link (/t/..., vm.tiktok.com) can land on the home page when the post is gone.
        if (res.finalUrl.contains("tiktok.com/?") || res.finalUrl.endsWith("tiktok.com/")) {
            throw ResolveException("This TikTok short link is expired or removed. Open TikTok, copy the video link again and paste it here.")
        }

        val musicUrls = ArrayList<String>()
        val playUrls = ArrayList<String>()
        val downloadUrls = ArrayList<String>()
        var titleText = ""
        var artistText = ""
        var musicTitle = ""
        var musicAuthor = ""
        var authorName = ""
        try {
            val m = Regex(
                "<script[^>]+id=\"__UNIVERSAL_DATA_FOR_REHYDRATION__\"[^>]*>(.*?)</script>",
                RegexOption.DOT_MATCHES_ALL
            ).find(html)
            if (m != null) {
                val root = JSONObject(m.groupValues[1])
                val scope = root.optJSONObject("__DEFAULT_SCOPE__")
                val detail = scope?.optJSONObject("webapp.reflow.video.detail")
                    ?: scope?.optJSONObject("webapp.video-detail")
                val item = detail?.optJSONObject("itemInfo")?.optJSONObject("itemStruct")
                if (item != null) {
                    titleText = item.optString("desc").orEmpty()
                    val author = item.optJSONObject("author")
                    authorName = author?.optString("nickname").orEmpty().ifBlank { author?.optString("uniqueId").orEmpty() }
                    val music = item.optJSONObject("music")
                    if (music != null) {
                        musicTitle = music.optString("title").orEmpty()
                        musicAuthor = music.optString("authorName").orEmpty().ifBlank { music.optString("author").orEmpty() }
                        music.optString("playUrl").takeIf { it.startsWith("http") }?.let { musicUrls.add(it) }
                    }
                    val video = item.optJSONObject("video")
                    if (video != null) {
                        video.optString("playAddr").takeIf { it.startsWith("http") }?.let { playUrls.add(it) }
                        video.optString("downloadAddr").takeIf { it.startsWith("http") }?.let { downloadUrls.add(it) }
                        video.optString("playApi").takeIf { it.startsWith("http") }?.let { playUrls.add(it) }
                        val bitrates = video.optJSONArray("bitrateInfo")
                        if (bitrates != null) {
                            for (i in 0 until bitrates.length()) {
                                val pa = bitrates.optJSONObject(i)?.optJSONObject("PlayAddr")
                                val list = pa?.optJSONArray("UrlList")
                                if (list != null && list.length() > 0) {
                                    val u = list.optString(0)
                                    if (u.startsWith("http") && u !in playUrls) playUrls.add(u)
                                }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // harmless: optional call, failure is safe to ignore
        }
        // Plain HTML fallback when the JSON block is missing or changed shape.
        if (musicUrls.isEmpty() && playUrls.isEmpty() && downloadUrls.isEmpty()) {
            findAllUrls(html, "playUrl").forEach { if (it !in musicUrls) musicUrls.add(it) }
            findAllUrls(html, "playAddr").forEach { if (it !in playUrls) playUrls.add(it) }
            findAllUrls(html, "downloadAddr").forEach { if (it !in downloadUrls) downloadUrls.add(it) }
        }
        val ordered = ArrayList<String>()
        fun addAll(list: List<String>) {
            list.forEach { if (it.isNotBlank() && it !in ordered) ordered.add(it) }
        }
        addAll(musicUrls)
        addAll(playUrls)
        addAll(downloadUrls)
        if (ordered.isEmpty()) {
            throw ResolveException("TikTok did not return a media URL. The link may be private, removed or age restricted.")
        }

        val dlHeaders = mapOf("User-Agent" to UA_MOBILE, "Referer" to "https://www.tiktok.com/", "Accept" to "*/*")
        var picked: Probe? = null
        var pickedMusic = false
        for (u in ordered) {
            val p = probeCandidate(u, dlHeaders)
            if (p != null) {
                picked = p
                pickedMusic = u in musicUrls
                break
            }
        }
        if (picked == null) throw ResolveException("A TikTok media URL was found, but its server refused the download.")

        // For a music download, the post's own sound track is used when it is available;
        // otherwise the clean (no-watermark) video stream is saved and plays as audio.
        val rawTitle: String
        val rawArtist: String
        if (musicTitle.isNotBlank() && !musicTitle.equals("original sound", true)) {
            rawTitle = musicTitle
            rawArtist = musicAuthor.ifBlank { authorName }
        } else if (titleText.isNotBlank()) {
            rawTitle = titleText.take(90)
            rawArtist = authorName
        } else {
            rawTitle = "TikTok sound"
            rawArtist = authorName
        }
        val (t, a) = FormatPicker.cleanTitle(rawTitle, rawArtist)
        val ext = FormatPicker.extForMime(picked.mime, picked.url)
        val mime = if (picked.mime.startsWith("audio/")) picked.mime else FormatPicker.mimeForExt(ext)
        return ResolvedAudio(
            url = picked.url, mime = mime, ext = ext,
            title = t, artist = a,
            site = Site.TIKTOK, headers = dlHeaders, sizeBytes = picked.size, bitrate = 0,
            note = if (pickedMusic) "original sound" else "video audio"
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
            // SoundCloud keeps its public web API key inside one of the JavaScript bundles.
            // Scan the asset list (usually found in the first 5-10 files).
            val scripts = Regex("https://a-v2\\.sndcdn\\.com/assets/[^\"']+\\.js").findAll(html)
                .map { it.value }.distinct().take(18).toList()
            for (script in scripts) {
                onStage("Reading the SoundCloud player…")
                try {
                    val js = request(script, headers = pageHeaders, timeoutMs = 12_000, maxBytes = 1_500_000).text()
                    val m = Regex("client_id\\s*[=:]\\s*\"?([A-Za-z0-9]{20,})").find(js)
                    if (m != null) {
                        clientId = m.groupValues[1]
                        break
                    }
                } catch (_: Exception) {
            // harmless: optional call, failure is safe to ignore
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
        var ext = "m4a"
        var mime = "audio/mp4"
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
                if (m.startsWith("audio/mp4")) score += 7
                if (m.startsWith("audio/ogg")) score += 3
                if (score > bestScore) {
                    bestScore = score
                    transcodingUrl = t.optString("url")
                    if (m.startsWith("audio/ogg")) { ext = "ogg"; mime = "audio/ogg" }
                    else if (m.startsWith("audio/mpeg")) { ext = "mp3"; mime = "audio/mpeg" }
                    else { ext = "m4a"; mime = "audio/mp4" }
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
        val (t2, a2) = FormatPicker.cleanTitle(title, artist)

        // SoundCloud now serves most tracks as an HLS playlist of fMP4 AAC segments.
        if (directUrl.contains(".m3u8", true) || transcodingUrl.contains("/hls", true)) {
            val pl = request(directUrl, headers = dlHeaders, timeoutMs = 20_000, maxBytes = 600_000)
            if (pl.code !in 200..299) throw ResolveException("SoundCloud refused the stream playlist (HTTP ${pl.code}).")
            val playlist = pl.text()
            val segs = playlist.lines().count { it.trim().startsWith("http") && !it.contains(".m3u8", true) }
            if (!playlist.contains("#EXTM3U") || segs == 0) {
                throw ResolveException("SoundCloud returned an empty stream playlist. Try again in a moment.")
            }
            return ResolvedAudio(
                url = directUrl, mime = "audio/mp4", ext = "m4a", title = t2, artist = a2,
                site = Site.SOUNDCLOUD, headers = dlHeaders, sizeBytes = -1L, bitrate = 0,
                note = "track stream", hlsPlaylist = directUrl
            )
        }

        val probe = probeCandidate(directUrl, dlHeaders)
            ?: throw ResolveException("SoundCloud returned a stream URL, but the CDN refused the download.")
        val finalMime = if (probe.mime.startsWith("audio/")) probe.mime else mime
        val finalExt = if (probe.mime.startsWith("audio/")) FormatPicker.extForMime(probe.mime) else ext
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
            // harmless: optional call, failure is safe to ignore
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
            // harmless: optional call, failure is safe to ignore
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
            url = picked.url, mime = mime, ext = ext, title = t, artist = a0,
            site = Site.X, headers = dlHeaders, sizeBytes = picked.size, bitrate = 0, note = "post media"
        )
    }
}
