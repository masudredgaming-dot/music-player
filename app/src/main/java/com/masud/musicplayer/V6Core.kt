package com.masud.musicplayer

import org.json.JSONObject
import java.util.Locale

/**
 * v6.0.0 pure logic: no Android imports, so every rule here is JVM-tested by Test60.
 * The site list, quality map, filename rules and error texts mirror downloader/sites.json,
 * which is also shipped byte for byte in res/raw/sites.json.
 */

object AppVersion6 {
    const val VERSION_NAME = "6.0.0"
    const val VERSION_CODE = 26
    const val USER_AGENT = "MusicPlayer/$VERSION_NAME (Android; com.masud.musicplayer)"
    const val TOOL_URL = "https://github.com/masudredgaming-dot/music-player/tree/main/downloader"
}

enum class Site6(val key: String, val label: String, val hosts: List<String>) {
    YOUTUBE("YOUTUBE", "YouTube", listOf("youtube.com", "youtu.be", "music.youtube.com", "m.youtube.com")),
    FACEBOOK("FACEBOOK", "Facebook", listOf("facebook.com", "fb.watch", "fb.com", "m.facebook.com")),
    INSTAGRAM("INSTAGRAM", "Instagram", listOf("instagram.com", "m.instagram.com")),
    TIKTOK("TIKTOK", "TikTok", listOf("tiktok.com", "vm.tiktok.com", "vt.tiktok.com")),
    X("X", "X (Twitter)", listOf("x.com", "twitter.com", "mobile.twitter.com")),
    SOUNDCLOUD("SOUNDCLOUD", "SoundCloud", listOf("soundcloud.com", "m.soundcloud.com", "snd.sc")),
    VIMEO("VIMEO", "Vimeo", listOf("vimeo.com", "player.vimeo.com")),
    DAILYMOTION("DAILYMOTION", "Dailymotion", listOf("dailymotion.com", "dai.ly", "m.dailymotion.com")),
    DIRECT("DIRECT", "Direct media link", listOf("*"));

    companion object {
        fun byKey(key: String): Site6? = values().firstOrNull { it.key == key }
    }
}

/** Rules parsed from sites.json (the shared spec between the app and the Python tool). */
object V6Spec {
    const val VERSION = 1
    val siteCount: Int get() = Site6.values().size
    val audioQualities: List<String> = listOf("BEST", "AAC", "SMALL")
    val videoQualities: List<String> = listOf("144", "240", "360", "480", "720", "1080", "1440")
    val errors: Map<String, Pair<String, String>> = mapOf(
        "no_link" to ("Paste a full https:// link first." to "আগে একটি পূর্ণ https:// লিংক পেস্ট করুন।"),
        "unsupported_site" to ("This site is not supported." to "এই সাইটটি সমর্থিত নয়।"),
        "network" to ("Network error. Check your internet and try again." to "নেটওয়ার্ক সমস্যা। ইন্টারনেট দেখে আবার চেষ্টা করুন।"),
        "expired" to ("The download link expired. Tap Retry to get a fresh link." to "ডাউনলোড লিংকের মেয়াদ শেষ। নতুন লিংক পেতে Retry ট্যাপ করুন।"),
        "storage_fallback" to ("Could not save to your chosen folder. The file was saved to Music+ in the app folder. Tap Change to pick another folder." to "আপনার বাছাই করা ফোল্ডারে সেভ করা যায়নি। ফাইলটি অ্যাপের Music+ ফোল্ডারে সেভ হয়েছে। অন্য ফোল্ডার বাছতে Change ট্যাপ করুন।"),
        "storage_ok" to ("Saved to Music+ and added to your library." to "Music+ ফোল্ডারে সেভ হয়ে লাইব্রেরিতে যোগ হয়েছে।"),
        "consent" to ("Only download audio or video that you own or have the right to save. You are responsible for what you download and how you use it." to "শুধু সেই অডিও বা ভিডিও ডাউনলোড করুন যার মালিক আপনি, অথবা যা সংরক্ষণের অধিকার আপনার আছে। কী ডাউনলোড করছেন এবং কীভাবে ব্যবহার করছেন তার দায়িত্ব আপনার।")
    )
    const val FILENAME_MAX_BASE = 80
    const val FILENAME_MAX_PART = 60
    const val DEFAULT_TITLE = "Audio"
    const val AUDIO_EXT = "m4a"
    const val VIDEO_EXT = "mp4"
}

/** Language keys. Every key exists in English and Bangla; Test60 fails if one is missing. */
object LangStrings {
    const val EN = "en"
    const val BN = "bn"

    val keys: Map<String, Pair<String, String>> = mapOf(
        "app_name" to ("Music Player" to "মিউজিক প্লেয়ার"),
        "language" to ("Language" to "ভাষা"),
        "language_state" to ("English • tap to switch to বাংলা" to "বাংলা • English করতে ট্যাপ করুন"),
        "new_v6" to ("New in v6.0.0" to "নতুন (v6.0.0)"),
        "download_title" to ("Download music" to "গান ডাউনলোড"),
        "download_sub" to ("Paste a link or share one from another app" to "লিংক পেস্ট করুন বা অন্য অ্যাপ থেকে শেয়ার করুন"),
        "paste_link" to ("Paste link" to "লিংক পেস্ট করুন"),
        "paste_hint" to ("Paste a link:\nhttps://youtu.be/…  •  example.com/song.mp3" to "একটি লিংক পেস্ট করুন:\nhttps://youtu.be/…  •  example.com/song.mp3"),
        "paste" to ("Paste" to "পেস্ট"),
        "download" to ("Download" to "ডাউনলোড"),
        "preview" to ("Link preview" to "লিংক প্রিভিউ"),
        "preview_loading" to ("Reading link details..." to "লিংকের তথ্য পড়া হচ্ছে..."),
        "preview_fail" to ("Preview is not available. Check the link or download now." to "প্রিভিউ পাওয়া যায়নি। লিংক দেখুন বা এখনই ডাউনলোড করুন।"),
        "preview_ready" to ("Ready to download" to "ডাউনলোডের জন্য প্রস্তুত"),
        "rename" to ("Rename" to "নাম বদলান"),
        "rename_title" to ("File name" to "ফাইলের নাম"),
        "save" to ("Save" to "সেভ"),
        "cancel" to ("Cancel" to "বাতিল"),
        "music_quality" to ("MUSIC QUALITY" to "মিউজিক কোয়ালিটি"),
        "video_quality" to ("VIDEO QUALITY" to "ভিডিও কোয়ালিটি"),
        "video_tool_note" to ("Video (MP4) downloads: use the open-source downloader tool." to "ভিডিও (MP4) ডাউনলোড: ওপেন সোর্স ডাউনলোডার টুল ব্যবহার করুন।"),
        "quality_best" to ("Best M4A" to "সেরা M4A"),
        "quality_aac" to ("128K M4A" to "১২৮K M4A"),
        "quality_small" to ("64K M4A" to "৬৪K M4A"),
        "path" to ("SAVE LOCATION" to "সেভের জায়গা"),
        "path_app" to ("App folder: Android/data/com.masud.musicplayer/files/Music/Music+" to "অ্যাপ ফোল্ডার: Android/data/com.masud.musicplayer/files/Music/Music+"),
        "path_mediastore" to ("Phone storage: Music/Music+" to "ফোন স্টোরেজ: Music/Music+"),
        "path_saf" to ("Your chosen folder" to "আপনার বাছাই করা ফোল্ডার"),
        "path_change" to ("Change" to "বদলান"),
        "path_reset" to ("Use phone storage" to "ফোন স্টোরেজ ব্যবহার করুন"),
        "free_space" to ("Free" to "খালি"),
        "folder_picker_title" to ("Choose download folder" to "ডাউনলোড ফোল্ডার বাছুন"),
        "folder_saved" to ("Folder saved. New downloads go there." to "ফোল্ডার সেভ হয়েছে। নতুন ডাউনলোড সেখানে যাবে।"),
        "tool_row" to ("Open-source downloader tool" to "ওপেন সোর্স ডাউনলোডার টুল"),
        "tool_row_sub" to ("Python + yt-dlp tool on GitHub: video and audio for all sites" to "GitHub-এ Python + yt-dlp টুল: সব সাইটের ভিডিও ও অডিও"),
        "supported" to ("Supported: YouTube, Facebook, Instagram, TikTok, X, SoundCloud, Vimeo, Dailymotion and direct links." to "সমর্থিত: YouTube, Facebook, Instagram, TikTok, X, SoundCloud, Vimeo, Dailymotion আর সরাসরি লিংক।"),
        "no_link_found" to ("No link found yet. Paste a full https:// link." to "এখনো কোনো লিংক পাওয়া যায়নি। পূর্ণ https:// লিংক পেস্ট করুন।"),
        "unsupported_now" to ("Detected: this site is not supported." to "শনাক্ত: এই সাইটটি সমর্থিত নয়।"),
        "detected" to ("Detected" to "শনাক্ত"),
        "links_found" to ("links found • tap Download to add them all" to "লিংক পাওয়া গেছে • সব যোগ করতে ডাউনলোড ট্যাপ করুন"),
        "downloads" to ("DOWNLOADS" to "ডাউনলোড"),
        "history" to ("HISTORY" to "ইতিহাস"),
        "active" to ("ACTIVE" to "চলছে"),
        "empty" to ("No downloads yet.\nPaste a link above and your music will appear here with real progress." to "এখনো কোনো ডাউনলোড নেই।\nউপরে একটি লিংক পেস্ট করুন, আপনার গান এখানে আসল প্রগ্রেসসহ দেখা যাবে।"),
        "queued" to ("Waiting in queue" to "সারিতে অপেক্ষা"),
        "resolving" to ("Reading the link..." to "লিংক পড়া হচ্ছে..."),
        "downloading_audio" to ("Downloading audio" to "অডিও ডাউনলোড হচ্ছে"),
        "saved_musicplus" to ("Saved to Music+" to "Music+-এ সেভ হয়েছে"),
        "download_failed" to ("Download failed" to "ডাউনলোড ব্যর্থ"),
        "cancelled" to ("Cancelled" to "বাতিল হয়েছে"),
        "paused" to ("Paused. Tap Continue to resume." to "থেমে আছে। চালু করতে Continue ট্যাপ করুন।"),
        "retry_resumes" to ("Stopped at %1\$s MB of %2\$s MB • Retry resumes" to "%2\$s MB-এর মধ্যে %1\$s MB-এ থেমেছে • Retry চালু করবে"),
        "nothing_saved" to ("Nothing was saved" to "কিছু সেভ হয়নি"),
        "pause" to ("Pause" to "থামান"),
        "resume" to ("Continue" to "চালু করুন"),
        "retry" to ("Retry" to "আবার চেষ্টা"),
        "remove" to ("Remove" to "মুছুন"),
        "play_now" to ("Play now" to "এখন চালান"),
        "add_playlist" to ("Add to playlist" to "প্লেলিস্টে যোগ"),
        "open_browser" to ("Open in browser" to "ব্রাউজারে খুলুন"),
        "share_link" to ("Share link" to "লিংক শেয়ার"),
        "open" to ("Open" to "খুলুন"),
        "consent_title" to ("Download consent" to "ডাউনলোডের অনুমতি"),
        "consent_ok" to ("I understand" to "আমি বুঝেছি"),
        "close" to ("Close" to "বন্ধ"),
        "consent_saved" to ("Consent saved. Download is ready." to "অনুমতি সেভ হয়েছে। ডাউনলোড প্রস্তুত।"),
        "clipboard_empty" to ("The clipboard is empty" to "ক্লিপবোর্ড খালি"),
        "clipboard_error" to ("Could not read the clipboard" to "ক্লিপবোর্ড পড়া যায়নি"),
        "added_one" to ("Added to the download queue" to "ডাউনলোড সারিতে যোগ হয়েছে"),
        "added_many" to ("Added links to the download queue" to "লিংক ডাউনলোড সারিতে যোগ হয়েছে"),
        "skipped" to ("skipped" to "বাদ গেছে"),
        "no_browser" to ("No browser found to open this link" to "এই লিংক খোলার ব্রাউজার নেই"),
        "no_share" to ("No app found to share this link" to "এই লিংক শেয়ার করার অ্যাপ নেই"),
        "retrying" to ("Retrying..." to "আবার চেষ্টা হচ্ছে..."),
        "choose_folder" to ("Choose folder" to "ফোল্ডার বাছুন"),
        "good_to_know" to ("GOOD TO KNOW" to "জেনে রাখুন"),
        "hint_body" to ("• Files are saved to Music+ and added to your library at once.\n• Downloads run in the background with a progress notification.\n• If your chosen folder is not allowed, the app saves to its own Music+ folder and tells you.\n• A failed or cancelled download never leaves a half file in your library." to "• ফাইল Music+-এ সেভ হয়ে সঙ্গে সঙ্গে লাইব্রেরিতে যোগ হয়।\n• ডাউনলোড ব্যাকগ্রাউন্ডে প্রগ্রেস নোটিফিকেশনসহ চলে।\n• আপনার বাছাই করা ফোল্ডার অনুমোদিত না হলে অ্যাপ নিজের Music+ ফোল্ডারে সেভ করে আপনাকে জানায়।\n• ব্যর্থ বা বাতিল ডাউনলোড কখনো লাইব্রেরিতে অর্ধেক ফাইল রাখে না।"),
        "risk_note" to ("Download only content you have the right to save. Respect copyright and the rules of each site." to "শুধু সেই কনটেন্ট ডাউনলোড করুন যা সংরক্ষণের অধিকার আপনার আছে। কপিরাইট আর প্রতিটি সাইটের নিয়ম মানুন।"),
        "shared_link" to ("Link received from another app. Check the preview and tap Download." to "অন্য অ্যাপ থেকে লিংক পাওয়া গেছে। প্রিভিউ দেখে ডাউনলোড ট্যাপ করুন।"),
        "opened_done" to ("Opened from a finished download." to "শেষ হওয়া ডাউনলোড থেকে খোলা হয়েছে।"),
        "storage_note" to ("Storage: MediaStore Music/Music+ (Android 10+), a folder you choose, or the app Music+ folder as a safe fallback." to "স্টোরেজ: MediaStore Music/Music+ (Android 10+), আপনার বাছাই করা ফোল্ডার, বা নিরাপদ ফলব্যাক হিসেবে অ্যাপের Music+ ফোল্ডার।"),
        "tool_unavailable" to ("No browser found to open the downloader tool" to "ডাউনলোডার টুল খোলার ব্রাউজার নেই"),
        "whats_new" to ("What's new in 6.0.0" to "৬.০.০-এ নতুন কী"),
        "got_it" to ("Got it" to "বুঝেছি"),
        "guide_title" to ("Feature Guide" to "ফিচার গাইড"),
        "no_link" to ("Paste a full https:// link first." to "আগে একটি পূর্ণ https:// লিংক পেস্ট করুন।"),
        "unsupported_site" to ("This site is not supported." to "এই সাইটটি সমর্থিত নয়।"),
        "network" to ("Network error. Check your internet and try again." to "নেটওয়ার্ক সমস্যা। ইন্টারনেট দেখে আবার চেষ্টা করুন।"),
        "expired" to ("The download link expired. Tap Retry to get a fresh link." to "ডাউনলোড লিংকের মেয়াদ শেষ। নতুন লিংক পেতে Retry ট্যাপ করুন।"),
        "storage_fallback" to ("Could not save to your chosen folder. The file was saved to Music+ in the app folder. Tap Change to pick another folder." to "আপনার বাছাই করা ফোল্ডারে সেভ করা যায় না। ফাইলটি অ্যাপের Music+ ফোল্ডারে সেভ হয়েছে। অন্য ফোল্ডার বাছতে Change ট্যাপ করুন।".replace("যায় না", "যায়নি")),
        "storage_ok" to ("Saved to Music+ and added to your library." to "Music+ ফোল্ডারে সেভ হয়ে লাইব্রেরিতে যোগ হয়েছে।"),
        "consent" to ("Only download audio or video that you own or have the right to save. You are responsible for what you download and how you use it." to "শুধু সেই অডিও বা ভিডিও ডাউনলোড করুন যার মালিক আপনি, অথবা যা সংরক্ষণের অধিকার আপনার আছে। কী ডাউনলোড করছেন এবং কীভাবে ব্যবহার করছেন তার দায়িত্ব আপনার।")
    ) + V7Extra.keys + V10Extra.keys

    fun t(key: String, lang: String): String {
        val pair = keys[key] ?: return key
        return if (lang == BN) pair.second else pair.first
    }
}

/** Pure storage rules: one resolver used by the Android saver in Downloads.kt. */
object StorageRules {
    const val MODE_SAF = "saf"
    const val MODE_MEDIASTORE = "mediastore"
    const val MODE_APP = "app"
    const val PUBLIC_FOLDER = "Music/Music+"
    const val APP_FOLDER = "Music+"
    const val LEGACY_FOLDER = "Music+"

    /** Normalises a folder for MediaStore RELATIVE_PATH. Never returns a bare "Music+". */
    fun mediaStoreRelative(folder: String, api: Int): String {
        val clean = sanitizeFolder(folder)
        if (api < 29) return clean
        if (clean == PUBLIC_FOLDER || clean.startsWith("$PUBLIC_FOLDER/")) return clean
        if (clean == LEGACY_FOLDER || clean.isBlank()) return PUBLIC_FOLDER
        if (clean == "Music" || clean.startsWith("Music/")) return clean
        return "Music/$clean"
    }

    /** Same rules as UserData.sanitizeFolder, kept pure so it can be JVM-tested. */
    fun sanitizeFolder(raw: String): String {
        val parts = raw.trim().replace('\\', '/').split('/')
            .map { it.trim().replace(Regex("[\\\\:*?\"<>|\\p{Cntrl}]"), "_") }
            .filter { it.isNotEmpty() && it != "." && it != ".." && !it.startsWith("..") }
        val out = parts.joinToString("/")
        return out.ifBlank { LEGACY_FOLDER }.take(80)
    }

    /** Places to try, in order, for a new file. SAF only when the user picked a tree. */
    fun plan(api: Int, hasTree: Boolean): List<String> {
        val out = ArrayList<String>()
        if (hasTree) out.add(MODE_SAF)
        if (api >= 29) out.add(MODE_MEDIASTORE)
        out.add(MODE_APP)
        return out
    }

    fun appFallbackDir(base: String?): String =
        if (base.isNullOrBlank()) APP_FOLDER else "$base/$APP_FOLDER"

    /** True when a MediaStore error means the folder is refused (scoped storage). */
    fun isFolderRefused(error: String?): Boolean {
        val e = error?.lowercase(Locale.US).orEmpty()
        return e.contains("primary directory") || e.contains("not allowed") ||
            e.contains("eacces") || e.contains("permission denied") ||
            e.contains("illegalargument") || e.contains("volume not found")
    }
}

/** Resume and progress maths shared by the queue UI and the tests. */
object V6ResumeMath {
    fun offset(existingBytes: Long, total: Long): Long {
        if (existingBytes <= 0L) return 0L
        if (total > 0L) return existingBytes.coerceAtMost(total)
        return existingBytes
    }

    fun percent(written: Long, total: Long): Int {
        if (total <= 0L) return 0
        return ((written.coerceAtLeast(0L) * 100L) / total).toInt().coerceIn(0, 100)
    }

    fun remaining(written: Long, total: Long): Long {
        if (total <= 0L) return -1L
        return (total - written.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    fun canResume(existingBytes: Long, total: Long): Boolean =
        existingBytes > 0L && (total <= 0L || existingBytes < total)

    fun etaSeconds(written: Long, total: Long, speedBps: Long): Int {
        if (speedBps <= 0L || total <= written) return 0
        val sec = (total - written) / speedBps
        return sec.coerceIn(1L, 86_400L).toInt()
    }
}

/** Link preview result and fallback rules. */
data class LinkPreview(
    val title: String,
    val thumbnailUrl: String,
    val durationSec: Int,
    val site: String,
    val fromNetwork: Boolean
)

object LinkPreviewMath {
    /** Parses an oEmbed/OpenGraph JSON body (YouTube, Vimeo, SoundCloud style). */
    fun fromJson(body: String, fallbackTitle: String, site: String): LinkPreview? {
        return try {
            val o = JSONObject(body)
            val title = o.optString("title", "").trim()
            val thumb = o.optString("thumbnail_url", "").ifBlank { o.optString("thumbnail", "") }.trim()
            val dur = o.optInt("duration", 0).coerceAtLeast(0)
            if (title.isEmpty() && thumb.isEmpty()) null
            else LinkPreview(title.ifBlank { fallbackTitle }, thumb, dur, site, true)
        } catch (_: Throwable) {
            null
        }
    }

    /** Fallback when the network preview fails: still shows something real and honest. */
    fun fallback(url: String, title: String, site: String): LinkPreview {
        val clean = title.trim().ifBlank { "Audio" }
        return LinkPreview(clean, "", 0, site, false)
    }

    fun formatDuration(sec: Int): String {
        if (sec <= 0) return ""
        val m = sec / 60
        val s = sec % 60
        return String.format(Locale.US, "%d:%02d", m, s)
    }
}

/** v6.0.0 What's new card text (English, 12 points, no em dash). */
object WhatsNew60 {
    const val VERSION = "6.0.0"
    val points: List<String> = listOf(
        "Download fix: the app no longer tries to write to the blocked Music+ folder at the storage root. It saves to Music/Music+ through MediaStore on Android 10 and newer, to a folder you choose, or to its own Music+ folder as a safe fallback. Every failure falls back and tells you.",
        "New Download music screen: a preview card with thumbnail, title, duration and Rename, the save location with free space and Change, a two-column quality grid with real formats only, and one big Download button.",
        "Link preview before download: paste a link and the app reads the title and thumbnail in a glass card before you download.",
        "Background download manager: a progress notification with Pause, Continue, Cancel and Open, so downloads keep running when you leave the screen.",
        "Open-source downloader tool: a Python 3 and yt-dlp tool lives in the downloader folder of this repo. It downloads video and audio from YouTube, Facebook, Instagram, TikTok, X, SoundCloud, Vimeo, Dailymotion and direct links. One shared sites.json connects the tool and the app.",
        "Language switch: Settings has a Language row with English and বাংলা. The choice applies at once and is saved.",
        "The in-app downloader now also recognises Vimeo and Dailymotion links, plus YouTube Shorts, youtu.be, music.youtube.com, Instagram reels and posts, TikTok short links and direct media links.",
        "Downloader consent stays: the first time you open Download music, a consent screen explains that you must own the right to save what you download.",
        "Safer file names: one shared sanitizer cleans titles and artists in both the app and the Python tool, so files are named the same way everywhere.",
        "Settings has a new 'নতুন (v6.0.0)' group in both languages, the Guide has new v6 entries, and Home shows this What's new card once.",
        "Version 6.0.0 (versionCode 26). All v4.0.0 and v5.0.0 features still work and the APK uses the same fixed debug key.",
        "Tests: Test26 (70), Test30 (116), Test40 (72), Test50 (126) and new Test60 cover storage rules, the shared site spec, both languages, file names, quality mapping, link parsing, resume maths and preview fallback."
    )

    fun numberedText(): String = points.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
}
