package com.masud.musicplayer

/**
 * Pure Kotlin helpers for the in-app audio downloader: link recognition, audio format
 * selection and file-name cleaning. Nothing here touches Android, so the logic can be
 * checked on a plain JVM.
 */

enum class Site(val label: String) {
    YOUTUBE("YouTube"),
    FACEBOOK("Facebook"),
    INSTAGRAM("Instagram"),
    TIKTOK("TikTok"),
    SOUNDCLOUD("SoundCloud"),
    X("X (Twitter)"),
    VIMEO("Vimeo"),
    DAILYMOTION("Dailymotion"),
    DIRECT("Direct media link"),
    UNKNOWN("Unknown site")
}

enum class AudioQuality(val label: String) {
    BEST("Best"),
    AAC("AAC ~128k"),
    SMALL("Small ~64k")
}

data class LinkInfo(
    val site: Site,
    val url: String,
    val videoId: String? = null,
    val directExt: String? = null
)

/** One selectable audio stream returned by a resolver. */
data class MediaFormat(
    val itag: Int,
    val mime: String,
    val bitrate: Int,
    val url: String,
    val sizeBytes: Long,
    // True when the media URL carries YouTube's "n" throttle parameter. Such URLs still
    // download but are slower, so a format without it is preferred when both exist.
    val nProtected: Boolean = false
)

object LinkDetector {
    private val URL_RE = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)
    val DIRECT_EXTENSIONS = setOf("mp3", "m4a", "aac", "mp4", "webm", "opus", "ogg", "wav", "flac", "m4b", "3gp")

    /** Pulls the first http/https URL out of shared text and trims trailing punctuation. */
    fun extractUrl(text: String): String {
        val match = URL_RE.find(text.trim()) ?: return ""
        return match.value.trimEnd('.', ',', ')', ']', '}', '!', ';', '\'')
    }

    fun hostOf(url: String): String {
        val afterScheme = url.substringAfter("://", "")
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        return authority.substringAfterLast('@').substringBefore(':').lowercase()
    }

    /** Recognises the site of [raw] (a URL or text that contains one). Null if not a link. */
    fun detect(raw: String): LinkInfo? {
        val url = extractUrl(raw)
        if (url.isEmpty()) return null
        val h = hostOf(url)
        if (h.isEmpty()) return null
        val bare = h.removePrefix("www.").removePrefix("m.").removePrefix("mobile.").removePrefix("music.")

        if (bare == "youtu.be" || bare == "youtube.com" || bare.endsWith(".youtube.com")) {
            return LinkInfo(Site.YOUTUBE, url, videoId = youtubeId(url))
        }
        if (bare == "fb.watch" || bare == "fb.com" || bare == "facebook.com" || bare.endsWith(".facebook.com")) {
            return LinkInfo(Site.FACEBOOK, url)
        }
        if (bare == "instagram.com" || bare.endsWith(".instagram.com")) {
            return LinkInfo(Site.INSTAGRAM, url)
        }
        if (bare == "tiktok.com" || bare.endsWith(".tiktok.com")) {
            return LinkInfo(Site.TIKTOK, url)
        }
        if (bare == "soundcloud.com" || bare.endsWith(".soundcloud.com")) {
            return LinkInfo(Site.SOUNDCLOUD, url)
        }
        if (bare == "x.com" || bare == "twitter.com" || bare.endsWith(".twitter.com") || bare.endsWith(".x.com") || bare == "t.co") {
            return LinkInfo(Site.X, url)
        }
        if (bare == "vimeo.com" || bare.endsWith(".vimeo.com")) {
            return LinkInfo(Site.VIMEO, url)
        }
        if (bare == "dailymotion.com" || bare.endsWith(".dailymotion.com") || bare == "dai.ly") {
            return LinkInfo(Site.DAILYMOTION, url)
        }
        if (bare == "snd.sc") return LinkInfo(Site.SOUNDCLOUD, url)
        val ext = pathExtension(url)
        if (ext in DIRECT_EXTENSIONS) return LinkInfo(Site.DIRECT, url, directExt = ext)
        return LinkInfo(Site.UNKNOWN, url)
    }

    fun pathExtension(url: String): String {
        val path = url.substringAfter("://", "").substringBefore('#').substringBefore('?')
            .substringAfter('/', "").substringBefore('?')
        val last = path.substringAfterLast('/')
        return if (last.contains('.')) last.substringAfterLast('.').lowercase() else ""
    }

    /** Extracts the 11-character YouTube video id from any common YouTube URL form. */
    fun youtubeId(url: String): String? {
        val patterns = listOf(
            Regex("[?&]v=([A-Za-z0-9_-]{11})"),
            Regex("youtu\\.be/([A-Za-z0-9_-]{11})"),
            Regex("/(?:shorts|live|embed|v)/([A-Za-z0-9_-]{11})")
        )
        for (p in patterns) {
            val m = p.find(url)
            if (m != null) return m.groupValues[1]
        }
        return null
    }

    fun instagramShortcode(url: String): String? {
        val m = Regex("/(?:p|reel|reels|tv)/([A-Za-z0-9_-]+)").find(url) ?: return null
        return m.groupValues[1]
    }

    fun tweetId(url: String): String? {
        val m = Regex("/status(?:es)?/(\\d+)").find(url) ?: return null
        return m.groupValues[1]
    }

    /** Numeric Facebook video ids from /videos/, /reel/, watch?v=, video.php and story links. */
    fun facebookIds(url: String): List<String> {
        val out = ArrayList<String>()
        val patterns = listOf(
            Regex("/videos/(?:[^/?#]+/)?(\\d{6,})"),
            Regex("/reel/(\\d{6,})"),
            Regex("[?&]v=(\\d{6,})"),
            Regex("[?&]video_id=(\\d{6,})"),
            Regex("video_id=(\\d{6,})"),
            Regex("[?&]story_fbid=(\\d{6,})")
        )
        for (p in patterns) {
            p.findAll(url).forEach { m ->
                val id = m.groupValues[1]
                if (id !in out) out.add(id)
            }
        }
        return out
    }

    /** Numeric TikTok aweme id from /video/<id>, /photo/<id> or ?item_id=. */
    fun tiktokId(url: String): String? {
        val patterns = listOf(
            Regex("/(?:video|photo)/(\\d{8,})"),
            Regex("[?&](?:item_id|aweme_id)=(\\d{8,})")
        )
        for (p in patterns) {
            val m = p.find(url)
            if (m != null) return m.groupValues[1]
        }
        return null
    }
}

object FormatPicker {

    /**
     * Picks the best audio stream for [quality]. Streams without a direct URL are ignored.
     * An M4A (audio/mp4) stream is preferred when one is offered, so the saved file is a
     * normal .m4a that every music app and the Music+ folder understand.
     */
    fun pick(formats: List<MediaFormat>, quality: AudioQuality): MediaFormat? {
        val audio = formats.filter { it.url.isNotBlank() && it.mime.lowercase().startsWith("audio/") }
        if (audio.isEmpty()) return null
        val m4a = audio.filter { it.mime.lowercase().startsWith("audio/mp4") }
        val basePool = if (m4a.isNotEmpty()) m4a else audio
        val plain = basePool.filter { !it.nProtected }
        val pool = if (plain.isNotEmpty()) plain else basePool
        return when (quality) {
            AudioQuality.BEST -> pool.maxByOrNull { it.bitrate }
            AudioQuality.AAC -> {
                val near = pool.filter { it.bitrate in 80_000..160_000 }
                if (near.isNotEmpty()) near.maxByOrNull { it.bitrate } else pool.maxByOrNull { it.bitrate }
            }
            AudioQuality.SMALL -> {
                val lowPool = if (pool.any { it.bitrate in 1..80_000 }) pool else audio
                val plainLow = lowPool.filter { !it.nProtected }
                val usePool = if (plainLow.isNotEmpty()) plainLow else lowPool
                val low = usePool.filter { it.bitrate in 1..80_000 }
                if (low.isNotEmpty()) low.minByOrNull { it.bitrate } else usePool.minByOrNull { it.bitrate }
            }
        }
    }

    fun extForMime(mime: String, fallbackUrl: String = ""): String {
        val m = mime.lowercase().substringBefore(';').trim()
        return when {
            m == "audio/mp4" || m == "audio/x-m4a" || m == "audio/m4a" -> "m4a"
            m == "audio/webm" -> "webm"
            m == "audio/mpeg" || m == "audio/mp3" -> "mp3"
            m == "audio/ogg" || m == "audio/opus" -> "ogg"
            m == "audio/aac" || m == "audio/aacp" -> "aac"
            m == "audio/flac" || m == "audio/x-flac" -> "flac"
            m == "audio/wav" || m == "audio/x-wav" -> "wav"
            m == "video/mp4" || m == "video/x-m4v" -> "m4a"
            m == "video/webm" -> "webm"
            m == "video/3gpp" -> "m4a"
            else -> {
                val u = LinkDetector.pathExtension(fallbackUrl)
                if (u in LinkDetector.DIRECT_EXTENSIONS) {
                    if (u == "mp4" || u == "3gpp") "m4a" else u
                } else "m4a"
            }
        }
    }

    fun mimeForExt(ext: String): String = when (ext.lowercase()) {
        "m4a" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "webm" -> "audio/webm"
        "ogg", "opus" -> "audio/ogg"
        "aac" -> "audio/aac"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        else -> "audio/mp4"
    }

    /**
     * Turns URL-encoded text such as "%F0%9F%94%A5+Song%20Name" into readable text.
     * Handles double encoding, turns '+' into a space and removes leftover % codes.
     */
    fun decodeTitle(raw: String): String {
        if (raw.isEmpty()) return ""
        var s = raw
        val hadPercent = s.contains('%')
        var loops = 0
        while (loops < 3 && s.contains('%')) {
            val d = try {
                java.net.URLDecoder.decode(s, "UTF-8")
            } catch (_: Throwable) {
                s
            }
            if (d == s) break
            s = d
            loops++
        }
        // Leftover codes and encoded plus signs never reach the screen.
        s = s.replace(Regex("%[0-9A-Fa-f]{2}"), " ")
        if (hadPercent) s = s.replace('+', ' ')
        return sanitizeText(s.replace(Regex("\\s+"), " ").trim())
    }

    /**
     * Removes characters that many phones draw as empty boxes (emoji surrogates, variation
     * selectors, zero-width marks, dingbats and control characters). Normal letters in any
     * language, digits and normal punctuation stay.
     */
    fun sanitizeText(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            val code = c.code
            when {
                Character.isHighSurrogate(c) -> {
                    // Emoji and other astral symbols are dropped completely (no half pair).
                    i += if (i + 1 < raw.length && Character.isLowSurrogate(raw[i + 1])) 2 else 1
                    continue
                }
                Character.isLowSurrogate(c) -> { i++; continue }
                code < 0x20 || code == 0x7F -> { sb.append(' ') }
                code in 0x200B..0x200F || code in 0x202A..0x202E || code in 0x2060..0x206F ||
                    code == 0xFEFF || code == 0x061C || code == 0x00AD -> { }
                code in 0xFE00..0xFE0F || code == 0x20E3 -> { }
                code in 0x2300..0x23FF || code in 0x25A0..0x25FF || code in 0x2600..0x27BF ||
                    code in 0x2B00..0x2BFF || code == 0x3030 || code == 0x303D || code == 0x3297 ||
                    code == 0x3299 -> { }
                else -> sb.append(c)
            }
            i++
        }
        return sb.toString().replace(Regex("[ \t]{2,}"), " ").trim()
    }

    /** Title/artist text for the library: underscores become spaces, spaces collapse. */
    fun tidyText(raw: String): String {
        return sanitizeText(decodeTitle(raw).replace('_', ' ').replace(Regex("\\s+"), " ").trim())
    }

    /** Cleans "Artist - Title (Official Video) [4K]" into a title and an artist. */
    fun cleanTitle(raw: String, fallbackArtist: String = ""): Pair<String, String> {
        val cleanRaw = tidyText(raw)
        val cleanArtist = tidyText(fallbackArtist)
        var s = cleanRaw.replace('_', ' ').replace(Regex("\\s+"), " ").trim()
        val junk = listOf(
            "official music video", "official video", "official audio", "official lyric video",
            "lyric video", "lyrics video", "lyrics", "lyric", "audio", "visualizer", "visualiser",
            "music video", "mv", "m/v", "hd", "hq", "4k", "8k", "remastered", "remaster",
            "full video", "full song", "video song", "song", "explicit", "clean", "audio only",
            "official", "video", "full", "version", "edit", "original", "soundtrack"
        )
        var changed = true
        while (changed) {
            changed = false
            val m = Regex("\\s*[（(\\[【]([^()\\[\\]（）【】]*)[)）\\]】]").find(s)
            if (m != null) {
                val inner = m.groupValues[1].lowercase()
                val parts = inner.split(' ', ',', '/', '|', ';').filter { it.isNotBlank() }
                val isJunk = parts.isNotEmpty() && parts.all { it in junk || it.matches(Regex("\\d+")) || it == "k" || it == "p" || it == "fps" || it == "bit" }
                if (isJunk) {
                    s = s.removeRange(m.range).trim()
                    changed = true
                }
            }
        }
        // Bare trailing words such as "Song Lyrics" or "Song Official Video".
        val trailing = listOf(
            "official music video", "official video", "official audio", "official lyric video",
            "lyric video", "lyrics video", "music video", "full video", "full song", "video song",
            "official", "topic", "channel", "lyrics", "lyric", "audio", "video", "hd", "hq", "4k", "mv"
        )
        var stripped = true
        while (stripped) {
            stripped = false
            val lower = s.lowercase()
            for (w in trailing) {
                if (lower.endsWith(" " + w) && s.length > w.length + 1) {
                    s = s.dropLast(w.length + 1).trim()
                    stripped = true
                    break
                }
            }
        }
        s = s.trim(' ', '-', '–', '—', '|')
        var artist = cleanArtist.trim()
        if (isJunkArtistName(artist)) artist = ""
        var title = s
        val sep = Regex("\\s+[-–—]\\s+")
        val dash = sep.find(s)
        if (dash != null) {
            val left = s.substring(0, dash.range.first).trim()
            val right = s.substring(dash.range.last + 1).trim()
            if (left.length in 1..60 && right.isNotEmpty()) {
                if (artist.isEmpty() && !isJunkArtistName(left)) artist = left
                title = right
            }
        }
        // Never show junk artist names; the UI hides the artist line when it is empty.
        if (isJunkArtistName(artist)) artist = ""
        title = title.replace('_', ' ').replace(Regex("\\s+[–—-]\\s*"), " - ")
            .replace(Regex("\\s+"), " ").trim(' ', '-', '–', '—', '|', '.').trim()
        if (title.isBlank()) title = cleanRaw.ifBlank { "Audio" }
        return title to artist
    }

    /** True for junk artist values such as "<unknown>" or "Unknown artist". */
    fun isJunkArtistName(raw: String): Boolean {
        val a = raw.trim().lowercase()
        return a.isEmpty() || a == "<unknown>" || a == "unknown" || a == "unknown artist" ||
            a == "unknown_artist" || a == "download" || a == "downloads" ||
            a == "none" || a == "n/a" || a == "null"
    }

    /** Safe "Title - Artist" file name with the extension. */
    fun fileName(title: String, artist: String, ext: String): String {
        val t = cleanPart(tidyText(title)).ifBlank { "Audio" }
        val a = cleanPart(tidyText(artist))
        var base = if (isJunkArtistName(a)) t else "$t - $a"
        if (base.length > 80) base = base.take(80).trim()
        return "$base.$ext"
    }

    private fun cleanPart(value: String): String =
        value.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.', '-')
            .take(60)
            .trim()

    /** Parses "bytes 0-0/12345" or "bytes 100-200/300" into the total, or -1. */
    fun totalFromContentRange(header: String?): Long {
        val h = header ?: return -1L
        val total = h.substringAfter('/', "").trim()
        return total.toLongOrNull() ?: -1L
    }
}
