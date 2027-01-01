package com.masud.musicplayer

import java.util.Locale

/**
 * v7.1.0 pure logic: no Android imports, so every rule here is JVM-tested by Test80.
 * Covers the version, multi-job Termux ports and URLs, collage UI slots, render helpers
 * for Aurora Glass (morph, collapse, bloom, scrim, tab translucency) and the bilingual
 * literal table that localizes older screens.
 */

object AppVersion8 {
    const val VERSION_NAME = "7.1.0"
    const val VERSION_CODE = 28
    const val USER_AGENT = "MusicPlayer/$VERSION_NAME (Android; com.masud.musicplayer)"
    const val TOOL_URL = AppVersion6.TOOL_URL
    const val DOWNLOADER_VERSION = "7.1.0"
}

/** Multi-job Termux ports: job slot N uses port BASE + N so several jobs can report progress. */
object TermuxPorts {
    const val BASE = TermuxSpec.PORT
    const val SLOTS = 8
    const val MAX = BASE + SLOTS - 1

    fun portFor(slot: Int): Int = BASE + slot.coerceIn(0, SLOTS - 1)

    fun slotFor(port: Int): Int = (port - BASE).coerceIn(0, SLOTS - 1)

    fun isValid(port: Int): Boolean = port in BASE..MAX

    /**
     * Picks the first port in the range that is not used by an active job. When every slot is
     * busy it falls back to the base port, so the single-job path still works.
     */
    fun choosePort(used: Set<Int>): Int {
        for (slot in 0 until SLOTS) {
            val p = portFor(slot)
            if (!used.contains(p)) return p
        }
        return BASE
    }

    fun statusUrl(port: Int, jobId: String): String {
        val safePort = if (isValid(port)) port else BASE
        return "http://127.0.0.1:$safePort/status?job=$jobId"
    }

    fun stopUrl(port: Int, jobId: String): String {
        val safePort = if (isValid(port)) port else BASE
        return "http://127.0.0.1:$safePort/stop?job=$jobId"
    }
}

/** Render-helper rules for the Aurora Glass look (pure maths, used by the views). */
object MorphMath {
    /** Corner radius in dp at t = 0..1 between the mini-player and the Now Playing disc. */
    fun cornerRadius(fromDp: Float, toDp: Float, t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return fromDp + (toDp - fromDp) * c
    }

    /** Position of a shared element at t = 0..1 (x and y lerp). */
    fun position(fromX: Float, fromY: Float, toX: Float, toY: Float, t: Float): Pair<Float, Float> {
        val c = t.coerceIn(0f, 1f)
        return Pair(fromX + (toX - fromX) * c, fromY + (toY - fromY) * c)
    }

    /** Scale of the shared element at t = 0..1. */
    fun scale(from: Float, to: Float, t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return from + (to - from) * c
    }
}

object CollapseMath {
    /** Collapsed fractional progress from a scroll distance (0 at top, 1 at full collapse). */
    fun progress(scrollY: Int, distancePx: Int): Float {
        if (distancePx <= 0) return 0f
        return (scrollY.toFloat() / distancePx).coerceIn(0f, 1f)
    }

    /** Interpolated title size in sp for a collapsing header. */
    fun titleSize(expandedSp: Float, collapsedSp: Float, progress: Float): Float {
        val c = progress.coerceIn(0f, 1f)
        return expandedSp + (collapsedSp - expandedSp) * c
    }

    /** Title alpha for a collapsing header: stays readable to the end. */
    fun titleAlpha(progress: Float): Float = 1f - 0.25f * progress.coerceIn(0f, 1f)
}

object ScrimMath {
    /** Sheet scrim alpha follows the drag progress (0 = open sheet, 1 = closed). */
    fun alpha(dragFraction: Float, maxAlpha: Float = 0.62f): Float = maxAlpha * (1f - dragFraction.coerceIn(0f, 1f))

    /** Scrim alpha for a detent height fraction (peek 0.25, half 0.55, full 0.92). */
    fun alphaForHeight(heightFraction: Float, maxAlpha: Float = 0.62f): Float {
        val f = ((heightFraction - 0.25f) / (0.92f - 0.25f)).coerceIn(0f, 1f)
        return maxAlpha * (0.35f + 0.65f * f)
    }
}

object BloomMath {
    /** Radius in px of the album-art colour bloom for a cover of [sizePx]. */
    fun radius(sizePx: Int): Float = (sizePx * 0.82f).coerceAtLeast(1f)

    /** Bloom bitmap side in px: small fixed size so it is cheap and cached. */
    fun bitmapSize(sizePx: Int): Int = (sizePx.coerceIn(64, 512) / 2).coerceAtLeast(32)

    /** Bloom alpha for the current mode (Low power keeps it static and lighter). */
    fun alpha(lowPower: Boolean): Int = if (lowPower) 92 else 150
}

object TabBarMath {
    /** Translucent tab bar alpha (cheap translucency instead of a blur pass). */
    fun barAlpha(dark: Boolean, lowPower: Boolean): Float = when {
        lowPower -> if (dark) 0.92f else 0.94f
        dark -> 0.78f
        else -> 0.84f
    }

    /** Top hairline alpha for the glass tab bar. */
    fun hairlineAlpha(dark: Boolean): Float = if (dark) 0.22f else 0.30f
}

/** Collage UI slots: rectangles in 0..1 for 1 to 4 cover tiles. */
object CollageUiMath {
    const val MAX = 4

    /** Tile count the UI will draw for a playlist (0 when there is nothing to draw). */
    fun tileCount(ids: List<Long>): Int = CollageMath.pick(ids).size

    /** True when a playlist should draw the 4-tile collage instead of the default icon. */
    fun shouldDraw(ids: List<Long>, hasCustomCover: Boolean): Boolean =
        !hasCustomCover && CollageMath.hasCollage(ids)

    /**
     * Rectangles [left, top, right, bottom] in 0..1 for [count] tiles:
     * 1 = full, 2 = two halves, 3 = two top + one full-width bottom, 4 = 2x2.
     */
    fun slots(count: Int): List<FloatArray> = when (count.coerceIn(0, MAX)) {
        1 -> listOf(floatArrayOf(0f, 0f, 1f, 1f))
        2 -> listOf(floatArrayOf(0f, 0f, 0.5f, 1f), floatArrayOf(0.5f, 0f, 1f, 1f))
        3 -> listOf(
            floatArrayOf(0f, 0f, 0.5f, 0.5f),
            floatArrayOf(0.5f, 0f, 1f, 0.5f),
            floatArrayOf(0f, 0.5f, 1f, 1f)
        )
        4 -> listOf(
            floatArrayOf(0f, 0f, 0.5f, 0.5f),
            floatArrayOf(0.5f, 0f, 1f, 0.5f),
            floatArrayOf(0f, 0.5f, 0.5f, 1f),
            floatArrayOf(0.5f, 0.5f, 1f, 1f)
        )
        else -> emptyList()
    }

    /** Stable cache key for the collage drawable (same rule as CollageMath). */
    fun cacheKey(ids: List<Long>): String = "collage:" + CollageMath.cacheKey(ids)
}


/**
 * v7.1.0 bilingual table for older screens. The app's older UI literals are mapped here to
 * natural Bangla. Localizer (V8Ui.kt) applies this table to views, snacks and toasts when the
 * saved language is Bangla, and restores the English original when it is switched back.
 */
object LegacyBn {
    val map: Map<String, String> = mapOf(
        "+ Add Music" to "+ গান যোগ করুন",
        "A-B repeat" to "A-B রিপিট",
        "About" to "সম্পর্কে",
        "Accent colour, clay shape, depth and text size - live preview" to "রঙ, কার্ডের আকার, গভীরতা আর লেখার সাইজ - লাইভ প্রিভিউ",
        "Accent from album cover" to "অ্যালবাম কভার থেকে রঙ",
        "Add to playlist" to "প্লেলিস্টে যোগ করুন",
        "Albums" to "অ্যালবাম",
        "All Songs" to "সব গান",
        "Animations" to "অ্যানিমেশন",
        "Appearance" to "দেখার ধরন",
        "Artists" to "শিল্পী",
        "Auto DJ" to "অটো ডিজে",
        "Back" to "পেছনে",
        "Backup settings & playlists" to "সেটিংস আর প্লেলিস্ট ব্যাকআপ",
        "Block" to "ব্লক",
        "Cache & temp files" to "ক্যাশ আর টেম্প ফাইল",
        "Clear selection" to "বাছাই মুছুন",
        "Clear upcoming" to "পরের সারি মুছুন",
        "Close update banner" to "আপডেট ব্যানার বন্ধ করুন",
        "Close What's new" to "নতুন কী বন্ধ করুন",
        "Crossfade between songs" to "গান বদলের সময় ক্রসফেড",
        "Delete playlist" to "প্লেলিস্ট মুছুন",
        "Design Studio" to "ডিজাইন স্টুডিও",
        "Download music" to "গান ডাউনলোড",
        "Download music from links" to "লিংক থেকে গান ডাউনলোড",
        "Downloads folder" to "ডাউনলোড ফোল্ডার",
        "EQ" to "ইকুয়ালাইজার",
        "Equalizer, bass, loudness, speed, pitch and balance" to "ইকুয়ালাইজার, বেস, লাউডনেস, স্পিড, পিচ আর ব্যালান্স",
        "Favorite" to "প্রিয়",
        "Favorites" to "প্রিয় গান",
        "Feel the music" to "গানের সুরে ভাসুন",
        "Find duplicate songs" to "একই গান খুঁজুন",
        "Find new songs on your phone" to "ফোনে নতুন গান খুঁজুন",
        "Flat • equalizer off" to "ফ্ল্যাট • ইকুয়ালাইজার বন্ধ",
        "Folders" to "ফোল্ডার",
        "Gapless playback" to "গ্যাপলেস প্লেব্যাক",
        "Haptic feedback" to "হ্যাপটিক ফিডব্যাক",
        "Hidden folders" to "লুকানো ফোল্ডার",
        "Hide chosen folders from the library" to "বাছাই করা ফোল্ডার লাইব্রেরিতে দেখাবেন না",
        "Home" to "হোম",
        "Import M3U" to "M3U আনুন",
        "Later" to "পরে",
        "Library" to "লাইব্রেরি",
        "Light mode • ON" to "লাইট মোড • চালু",
        "Listening Stats" to "শোনার হিসাব",
        "Listening stats" to "শোনার হিসাব",
        "Listening time, top songs, 7-day chart, 30-day total" to "শোনার সময়, সেরা গান, ৭ দিনের চার্ট, ৩০ দিনের মোট",
        "Load a backup file made by this app" to "এই অ্যাপের ব্যাকআপ ফাইল লোড করুন",
        "Low power effects" to "লো পাওয়ার ইফেক্ট",
        "Manage audio access in system settings" to "সিস্টেম সেটিংসে অডিও অনুমতি দিন",
        "Midnight Neon" to "মিডনাইট নিয়ন",
        "More" to "আরও",
        "MUSIC PLAYER" to "মিউজিক প্লেয়ার",
        "Music+ Folder" to "Music+ ফোল্ডার",
        "New playlist" to "নতুন প্লেলিস্ট",
        "New version available" to "নতুন সংস্করণ এসেছে",
        "Next" to "পরের",
        "No songs found. Grant audio permission or add music to your phone." to "কোনো গান পাওয়া যায়নি। অডিও অনুমতি দিন বা ফোনে গান যোগ করুন।",
        "No songs here yet.\\nAdd songs with Library → Add Music." to "এখানে এখনো গান নেই।\\nলাইব্রেরি → Add Music দিয়ে গান যোগ করুন।",
        "Now Playing" to "এখন চলছে",
        "Off" to "বন্ধ",
        "On" to "চালু",
        "Paste a YouTube, Facebook or direct link, or share one to the app" to "YouTube, Facebook বা সরাসরি লিংক পেস্ট করুন, বা অন্য অ্যাপ থেকে শেয়ার করুন",
        "Permissions" to "অনুমতি",
        "Pick a song from your library" to "লাইব্রেরি থেকে একটি গান বাছুন",
        "Play" to "চালান",
        "Play all" to "সব চালান",
        "Play music" to "গান চালান",
        "Play or pause" to "চালান বা থামান",
        "Play selected" to "বাছাই করা চালান",
        "Playlist" to "প্লেলিস্ট",
        "Playlists" to "প্লেলিস্ট",
        "Previous" to "আগের",
        "Queue" to "সারি",
        "Queue and playlist actions" to "সারি আর প্লেলিস্টের কাজ",
        "Queue is empty.\\nPlay a song and the next ones appear here." to "সারি খালি।\\nএকটি গান চালান, পরের গানগুলো এখানে দেখাবে।",
        "Quick access" to "দ্রুত যাওয়া",
        "Recently Played" to "সম্প্রতি শোনা",
        "Rename playlist" to "প্লেলিস্টের নাম বদলান",
        "Repeat" to "রিপিট",
        "Rescan" to "আবার স্ক্যান",
        "Rescan library" to "লাইব্রেরি আবার স্ক্যান",
        "Restore from backup" to "ব্যাকআপ থেকে ফিরিয়ে আনুন",
        "Resume long tracks" to "লম্বা গান যেখানে থেমেছিল সেখান থেকে",
        "Rotating glow ring" to "ঘূর্ণায়মান গ্লো রিং",
        "Same title and length in more than one file" to "একই নাম আর দৈর্ঘ্যের একাধিক ফাইল",
        "Save" to "সেভ করুন",
        "Save everything into one file" to "সব এক ফাইলে সেভ করুন",
        "Search" to "খুঁজুন",
        "Search songs, artists, albums" to "গান, শিল্পী, অ্যালবাম খুঁজুন",
        "Search songs, artists, albums, folders" to "গান, শিল্পী, অ্যালবাম, ফোল্ডার খুঁজুন",
        "Settings" to "সেটিংস",
        "Shuffle" to "শাফল",
        "Skip version" to "এই সংস্করণ বাদ",
        "Sleep timer" to "স্লিপ টাইমার",
        "Songs" to "গান",
        "Songs that only play when you tap them" to "যে গান শুধু ট্যাপ করলেই চলে",
        "Sort" to "সাজান",
        "Sound" to "সাউন্ড",
        "Sound & equalizer" to "সাউন্ড আর ইকুয়ালাইজার",
        "Sound controls" to "সাউন্ড কন্ট্রোল",
        "Tap to check and clear cached previews" to "ট্যাপ করে ক্যাশ করা প্রিভিউ দেখুন আর মুছুন",
        "Tap to jump. Long-press and drag to reorder." to "ট্যাপ করে যান। চেপে ধরে টেনে সাজান।",
        "Tap to pick Midnight Neon, Sunset, Ocean or Mono" to "ট্যাপ করে Midnight Neon, Sunset, Ocean বা Mono বাছুন",
        "Theme presets" to "থিম প্রিসেট",
        "Unfav (blocked from autoplay)" to "আনফেভ (অটোপ্লে থেকে ব্লক)",
        "Unfav: block from autoplay" to "আনফেভ: অটোপ্লে থেকে ব্লক",
        "Update" to "আপডেট",
        "Update now" to "এখন আপডেট",
        "Your listening time, top songs and 7-day chart" to "আপনার শোনার সময়, সেরা গান আর ৭ দিনের চার্ট",
        "Add to favorites" to "প্রিয় গানে যোগ করুন",
        "Remove from favorites" to "প্রিয় গান থেকে বাদ দিন",
        "Play next" to "পরের গান হিসেবে চালান",
        "Add to queue" to "সারিতে যোগ করুন",
        "Lyrics" to "লিরিক্স",
        "Edit tags" to "ট্যাগ এডিট",
        "Add to Unfav" to "আনফেভে যোগ করুন",
        "Remove from Unfav" to "আনফেভ থেকে বাদ দিন",
        "Song info" to "গানের তথ্য",
        "Share" to "শেয়ার",
        "Share link" to "লিংক শেয়ার",
        "Cancel" to "বাতিল",
        "OK" to "ঠিক আছে",
        "Delete" to "মুছুন",
        "Rename" to "নাম বদলান",
        "Create" to "তৈরি করুন",
        "Close" to "বন্ধ",
        "Done" to "হয়ে গেছে",
        "Loading..." to "লোড হচ্ছে...",
        "Loading lyrics..." to "লিরিক্স লোড হচ্ছে...",
        "Loading artwork..." to "আর্টওয়ার্ক লোড হচ্ছে...",
        "Song not found in the library." to "গানটি লাইব্রেরিতে পাওয়া যায়নি।",
        "Lyrics (no timestamps)" to "লিরিক্স (সময় নেই)",
        "No lyrics found for this song." to "এই গানের লিরিক্স পাওয়া যায়নি।",
        "Enter a name" to "একটি নাম দিন",
        "Enter a preset name" to "প্রিসেটের নাম দিন",
        "Enter a valid link first." to "আগে একটি সঠিক লিংক দিন।",
        "Enter 1 to 1440 minutes" to "১ থেকে ১৪৪০ মিনিট লিখুন",
        "English • tap to switch to বাংলা" to "English • বাংলায় বদলাতে ট্যাপ করুন",
        "No internet connection" to "ইন্টারনেট সংযোগ নেই",
        "No network. Check your internet." to "নেটওয়ার্ক নেই। ইন্টারনেট দেখুন।",
        "Network error. Check your internet and try again." to "নেটওয়ার্ক সমস্যা। ইন্টারনেট দেখে আবার চেষ্টা করুন।",
        "Could not load. Tap Retry." to "লোড হয়নি। Retry ট্যাপ করুন।",
        "Nothing here yet" to "এখনো কিছু নেই",
        "No songs here yet" to "এখানে এখনো গান নেই",
        "No favorites yet" to "এখনো কোনো প্রিয় গান নেই",
        "Tap the heart on a song to add it here." to "গান যোগ করতে হার্ট আইকনে ট্যাপ করুন।",
        "No playlists yet" to "এখনো কোনো প্লেলিস্ট নেই",
        "Open a playlist or create one with +" to "প্লেলিস্ট খুলুন বা + চেপে নতুন বানান",
        "No downloads yet" to "এখনো কোনো ডাউনলোড নেই",
        "No history yet" to "এখনো কোনো ইতিহাস নেই",
        "Recently Added" to "সম্প্রতি যোগ হওয়া",
        "Most Played" to "সবচেয়ে বেশি শোনা",
        "Never Played" to "কখনো শোনা হয়নি",
        "Unfav (blocked, manual only)" to "আনফেভ (ব্লক, শুধু নিজে চালাবেন)",
        "Search library" to "লাইব্রেরি খুঁজুন",
        "Search songs, albums, artists, playlists and folders" to "গান, অ্যালবাম, শিল্পী, প্লেলিস্ট আর ফোল্ডার খুঁজুন",
        "Recent searches" to "সাম্প্রতিক খোঁজা",
        "No results found" to "কিছু পাওয়া যায়নি",
        "Try another word or check the spelling." to "অন্য শব্দ লিখুন বা বানান দেখুন।",
        "Try another name" to "অন্য নাম দিয়ে চেষ্টা করুন",
        "Clear" to "মুছুন",
        "Clear search" to "খোঁজা মুছুন",
        "Play all songs" to "সব গান চালান",
        "Shuffle all songs" to "সব গান শাফল করুন",
        "Shuffle all" to "সব শাফল",
        "Create playlist" to "প্লেলিস্ট বানান",
        "New playlist name" to "নতুন প্লেলিস্টের নাম",
        "Playlist name" to "প্লেলিস্টের নাম",
        "Playlist saved" to "প্লেলিস্ট সেভ হয়েছে",
        "Playlist deleted" to "প্লেলিস্ট মুছে ফেলা হয়েছে",
        "Removed from playlist" to "প্লেলিস্ট থেকে বাদ দেওয়া হয়েছে",
        "Added to playlist" to "প্লেলিস্টে যোগ হয়েছে",
        "Favorite: on" to "প্রিয়: চালু",
        "Favorite: off" to "প্রিয়: বন্ধ",
        "No playlist yet" to "এখনো প্লেলিস্ট নেই",
        "Queue cleared" to "সারি খালি হয়েছে",
        "Queue saved as playlist" to "সারি প্লেলিস্ট হিসেবে সেভ হয়েছে",
        "Sleep timer turned off" to "স্লিপ টাইমার বন্ধ হয়েছে",
        "Sleep timer set" to "স্লিপ টাইমার সেট হয়েছে",
        "Resumed" to "আবার চালু হয়েছে",
        "Paused" to "থেমে আছে",
        "Stopped" to "থেমে গেছে",
        "Playing" to "চলছে",
        "Deleted" to "মুছে ফেলা হয়েছে",
        "Copied" to "কপি হয়েছে",
        "Saved" to "সেভ হয়েছে",
        "Retry" to "আবার চেষ্টা",
        "Refresh" to "রিফ্রেশ",
        "Failed" to "ব্যর্থ হয়েছে",
        "Something went wrong. Try again." to "কিছু একটা ভুল হয়েছে। আবার চেষ্টা করুন।",
        "Update check failed" to "আপডেট দেখা যায়নি",
        "Check for updates" to "আপডেট দেখুন",
        "All updates" to "সব আপডেট",
        "Download APK" to "APK ডাউনলোড",
        "Browser download" to "ব্রাউজারে ডাউনলোড",
        "Installed" to "ইনস্টল আছে",
        "New" to "নতুন",
        "Source ZIP" to "সোর্স ZIP",
        "No releases found" to "কোনো রিলিজ পাওয়া যায়নি",
        "Downloading" to "ডাউনলোড হচ্ছে",
        "Download complete" to "ডাউনলোড শেষ",
        "Download failed" to "ডাউনলোড ব্যর্থ",
        "Guide" to "গাইড",
        "Feature Guide" to "ফিচার গাইড",
        "Search the guide" to "গাইডে খুঁজুন",
        "What's new" to "নতুন কী",
        "Developer" to "ডেভেলপার",
        "Version" to "সংস্করণ",
        "WhatsApp" to "হোয়াটসঅ্যাপ",
        "Open" to "খুলুন",
        "Back up" to "ব্যাকআপ",
        "Restore" to "ফিরিয়ে আনুন",
        "Reset" to "রিসেট",
        "Resume" to "চালু করুন",
        "Pause" to "থামান",
        "Remove" to "মুছুন",
        "Stop" to "থামান",
        "Start" to "শুরু",
        "Next song" to "পরের গান",
        "Previous song" to "আগের গান",
        "Playback speed" to "প্লেব্যাক স্পিড",
        "Balance" to "ব্যালান্স",
        "Bass boost" to "বেস বুস্ট",
        "Virtualizer" to "ভার্চুয়ালাইজার",
        "Loudness" to "লাউডনেস",
        "Normalizer" to "নরমালাইজার",
        "Presets" to "প্রিসেট",
        "Custom" to "কাস্টম",
        "Reset sound" to "সাউন্ড রিসেট",
        "Equalizer unavailable" to "ইকুয়ালাইজার পাওয়া যায়নি",
        "Title" to "শিরোনাম",
        "Artist" to "শিল্পী",
        "Album" to "অ্যালবাম",
        "Save changes" to "পরিবর্তন সেভ করুন",
        "Folder" to "ফোল্ডার",
        "Duration" to "সময়",
        "Size" to "সাইজ",
        "Path" to "পথ",
        "File" to "ফাইল",
        "Name" to "নাম",
        "Ascending" to "বাড়তি ক্রমে",
        "Descending" to "কমতি ক্রমে",
        "Name (A to Z)" to "নাম (A থেকে Z)",
        "Name (Z to A)" to "নাম (Z থেকে A)",
        "Artist (A to Z)" to "শিল্পী (A থেকে Z)",
        "Duration (short first)" to "সময় (কম আগে)",
        "Duration (long first)" to "সময় (বেশি আগে)",
        "Date added (newest first)" to "যোগের তারিখ (নতুন আগে)",
        "Date added (oldest first)" to "যোগের তারিখ (পুরোনো আগে)",
        "Select all" to "সব বাছুন",
        "Select" to "বাছুন",
        "Multi-select" to "একাধিক বাছাই",
        "Select songs" to "গান বাছুন",
        "1 selected" to "১টি বাছাই",
        "Play next (selected)" to "পরের গান (বাছাই)",
        "Add queue (selected)" to "সারিতে যোগ (বাছাই)",
        "Add to playlist (selected)" to "প্লেলিস্টে যোগ (বাছাই)",
        "Add to favorites (selected)" to "প্রিয় গানে যোগ (বাছাই)",
        "Unfav (selected)" to "আনফেভ (বাছাই)",
        "Export M3U" to "M3U রপ্তানি",
        "Save queue as playlist" to "সারি প্লেলিস্ট হিসেবে সেভ",
        "Share queue" to "সারি শেয়ার",
        "Now playing" to "এখন চলছে",
        "Up next" to "এর পর",
        "Nothing up next" to "পরের কিছু নেই",
        "Sleep at end of song" to "গান শেষে ঘুম",
        "Sleep at end of queue" to "সারি শেষে ঘুম",
        "10 minutes" to "১০ মিনিট",
        "15 minutes" to "১৫ মিনিট",
        "30 minutes" to "৩০ মিনিট",
        "45 minutes" to "৪৫ মিনিট",
        "60 minutes" to "৬০ মিনিট",
        "90 minutes" to "৯০ মিনিট",
        "Custom minutes" to "নিজের মিনিট",
        "Turn off" to "বন্ধ করুন",
        "Fade out" to "ফেড আউট",
        "Play similar (Auto DJ)" to "একই ধরনের গান (অটো ডিজে)",
        "Start from beginning" to "শুরু থেকে চালান",
        "Resume from last" to "শেষ জায়গা থেকে চালান",
        "Cancel download" to "ডাউনলোড বাতিল",
        "Open in browser" to "ব্রাউজারে খুলুন",
        "Open in another app" to "অন্য অ্যাপে খুলুন",
        "Save to library" to "লাইব্রেরিতে সেভ",
        "Scanning library" to "লাইব্রেরি স্ক্যান হচ্ছে",
        "Library scanned" to "লাইব্রেরি স্ক্যান শেষ",
        "Rescan done" to "আবার স্ক্যান শেষ",
        "Permission needed" to "অনুমতি দরকার",
        "Allow access to your music" to "গানের ফাইল পড়ার অনুমতি দিন",
        "Open settings" to "সেটিংস খুলুন",
        "Allow" to "অনুমতি দিন",
        "Not now" to "এখন না",
        "Never ask again" to "আর জিজ্ঞেস করবেন না",
    )

    fun tr(text: String, bangla: Boolean): String {
        if (!bangla) return text
        map[text]?.let { return it }
        // v7.2.0: dialog, error, permission and update sentences live in the extra table.
        WhatsNew72.extraBn[text]?.let { return it }
        // v7.3.0: widget labels, descriptions and Settings text.
        WidgetTexts.bn[text]?.let { return it }
        return trPattern(text)
    }

    /** Every key in both tables, checked by Test90 for non-empty Bangla that differs. */
    val allKeys: Set<String> get() = map.keys + WhatsNew72.extraBn.keys + WidgetTexts.bn.keys
    val totalEntries: Int get() = allKeys.size

    /** Dynamic labels with numbers: "12 songs", "3 playlists", counts and times. */
    fun trPattern(text: String): String {
        val m = Regex("^(\\d+) songs?$").matchEntire(text)
        if (m != null) return m.groupValues[1] + "টি গান"
        val p = Regex("^(\\d+) playlists?$").matchEntire(text)
        if (p != null) return p.groupValues[1] + "টি প্লেলিস্ট"
        val h = Regex("^(\\d+) folders?$").matchEntire(text)
        if (h != null) return h.groupValues[1] + "টি ফোল্ডার"
        val a = Regex("^(\\d+) albums?$").matchEntire(text)
        if (a != null) return a.groupValues[1] + "টি অ্যালবাম"
        val r = Regex("^(\\d+) artists?$").matchEntire(text)
        if (r != null) return r.groupValues[1] + "জন শিল্পী"
        val s = Regex("^(\\d+) selected$").matchEntire(text)
        if (s != null) return s.groupValues[1] + "টি বাছাই"
        val pl = Regex("^(\\d+) plays?$").matchEntire(text)
        if (pl != null) return pl.groupValues[1] + " বার চালানো"
        val ps = Regex("^This week: (.+)$").matchEntire(text)
        if (ps != null) return "এই সপ্তাহ: " + ps.groupValues[1]
        val left = Regex("^(\\d+) songs left$").matchEntire(text)
        if (left != null) return left.groupValues[1] + "টি গান বাকি"
        // v7.2.0: dynamic templates used by older screens (counts, folder and timer notices).
        val fav = Regex("^(\\d+) song\\(s\\) added to favorites$").matchEntire(text)
        if (fav != null) return fav.groupValues[1] + "টি গান প্রিয় তালিকায় যোগ হয়েছে"
        val unfav = Regex("^(\\d+) song\\(s\\) added to Unfav\\. They play only when you tap them\\.$").matchEntire(text)
        if (unfav != null) return unfav.groupValues[1] + "টি গান আনফেভে যোগ হয়েছে। শুধু ট্যাপ করলে চলবে।"
        val added = Regex("^Added (\\d+) music file\\(s\\) to Music\\+$").matchEntire(text)
        if (added != null) return "Music+ ফোল্ডারে " + added.groupValues[1] + "টি গান যোগ হয়েছে"
        if (text == "New downloads go to Music+") return "নতুন ডাউনলোড Music+ ফোল্ডারে যাবে"
        val nd = Regex("^New downloads go to (.+)$").matchEntire(text)
        if (nd != null) return "নতুন ডাউনলোড যাবে: " + nd.groupValues[1]
        val st = Regex("^Sleep timer set for (\\d+) minutes$").matchEntire(text)
        if (st != null) return "স্লিপ টাইমার " + st.groupValues[1] + " মিনিটে সেট হয়েছে"
        val greet = Regex("^(.+) • Feel the music$").matchEntire(text)
        if (greet != null) return greet.groupValues[1] + " • গানের সুরে ভাসুন"
        return text
    }

    val size: Int get() = map.size
    val allInBothLanguages: Boolean
        get() = map.all { it.key.isNotBlank() && it.value.isNotBlank() && it.key != it.value }
}

/** v7.1.0 What's new card text (English, 12 points, no em dash). */
object WhatsNew71 {
    const val VERSION = "7.1.0"
    val points: List<String> = listOf(
        "Full English and বাংলা: the Language switch now covers the older screens too. Home, Library, Playlist, Now Playing, Queue, Settings, Guide controls, dialogs, toasts, notifications, update screens, What's new, empty states and About read in the chosen language.",
        "Aurora Glass redesign: new glass cards with soft depth and a top highlight, accent gradient stops that follow the album colour cycle, a translucent glass tab bar, redesigned headers and rows, and a cleaner light theme. All 12 themes use the new surfaces and the default theme keeps its neon-pink and black glass identity.",
        "Home and Now Playing new look: a larger hero with the album-art colour bloom (a small cached bitmap, not a live blur), a new mini player with corner-radius and position morph into Now Playing, and collapsing titles on Library and Settings.",
        "Finishing touches from v5 and v6: drag-following sheet scrim, open row action strip, edge-back on more screens and live recolour on more surfaces. Animations pause when hidden and Low power keeps a static, lighter frame.",
        "Playlist collage: a playlist with no custom cover now draws a 2, 3 or 4 tile collage from its songs, cached by song ids and refreshed when the tracks change. The same collage shows in the playlist detail header.",
        "Termux multi-job progress: each Termux job gets its own port from 8765 to 8772 and its own status card, so a second job reports live percent, speed, ETA and title too. The single-job path on port 8765 works as before.",
        "Bilingual termux and update messages, natural Bangla for every new v7.1 label, and a guide group নতুন (v7.1.0).",
        "Accessibility and readability: larger type on key labels, clearer contrast on the light theme and a soft bloom behind cover art that stays readable.",
        "Same framework-only app: empty dependencies, build.sh unchanged, same package and same fixed debug key, so v7.1.0 installs over v7.0.0.",
        "New messages for every state: no network, permission needed, empty library, empty queue, empty downloads, no playlists and no favorites, in both languages.",
        "Version 7.1.0 (versionCode 28). All earlier features stay and earlier tests remain green.",
        "Tests: Test26, Test30, Test40, Test50, Test60, Test70 and new Test80 cover multi-job ports, poll URLs, collage slots, render helpers and every language key in both languages. Python tool tests cover two jobs on two ports."
    )

    val pointsBn: List<String> = listOf(
        "পুরো English ও বাংলা: Language সুইচ এখন আগের সব স্ক্রিনেও কাজ করে। হোম, লাইব্রেরি, প্লেলিস্ট, এখন চলছে, সারি, সেটিংস, গাইডের কন্ট্রোল, ডায়ালগ, টোস্ট, নোটিফিকেশন, আপডেট স্ক্রিন, নতুন কী, খালি অবস্থা আর সম্পর্কে বাছাই করা ভাষায় দেখা যায়।",
        "Aurora Glass redesign: নরম গভীরতা আর ওপরের হাইলাইটসহ নতুন গ্লাস কার্ড, অ্যালবাম রঙের সঙ্গে চলা অ্যাকসেন্ট গ্রেডিয়েন্ট, স্বচ্ছ গ্লাস ট্যাব বার, নতুন হেডার আর রো, আর পরিষ্কার লাইট থিম। ১২টি থিমই নতুন সারফেস ব্যবহার করে, আর ডিফল্ট থিমে নিয়ন-পিঙ্ক ও কালো গ্লাসের পরিচয় আগের মতোই আছে।",
        "হোম ও এখন চলছে-র নতুন রূপ: অ্যালবাম রঙের ব্লুমসহ (ছোট ক্যাশ করা বিটম্যাপ, লাইভ ব্লার নয়) বড় হিরো, কর্নার রেডিয়াস ও অবস্থান মরফসহ নতুন মিনি প্লেয়ার, আর লাইব্রেরি ও সেটিংসে স্ক্রলে ছোট হওয়া শিরোনাম।",
        "v5 আর v6-র বাকি থাকা কাজ: ড্র্যাগের সঙ্গে চলা শিট স্ক্রিম, খোলা রোর অ্যাকশন স্ট্রিপ, আরও স্ক্রিনে এজ-ব্যাক আর আরও জায়গায় লাইভ রিকালার। স্ক্রিন লুকিয়ে থাকলে অ্যানিমেশন থামে, আর লো পাওয়ারে স্থির হালকা ফ্রেম থাকে।",
        "প্লেলিস্ট কোলাজ: নিজের কভার না থাকলে প্লেলিস্টের গান থেকে ২, ৩ বা ৪ টাইলের কোলাজ আঁকা হয়, গানের আইডি দিয়ে ক্যাশ হয় আর গান বদলালে নিজেই রিফ্রেশ হয়। একই কোলাজ প্লেলিস্ট ডিটেইল হেডারেও দেখা যায়।",
        "Termux মাল্টি-জব প্রগ্রেস: প্রতিটি Termux জব আলাদা পোর্ট পায় (৮৭৬৫ থেকে ৮৭৭২) আর আলাদা প্রগ্রেস কার্ড, তাই দ্বিতীয় জবও আসল শতাংশ, গতি, বাকি সময় আর শিরোনাম দেখায়। ৮৭৬৫ পোর্টের একক-জব পথ আগের মতোই কাজ করে।",
        "নতুন সব লেবেল, বার্তা আর গাইড গ্রুপ নতুন (v7.1.0) স্বাভাবিক বাংলায় লেখা।",
        "পাঠযোগ্যতা: গুরুত্বপূর্ণ লেবেলে বড় লেখা, লাইট থিমে পরিষ্কার কনট্রাস্ট আর কভারের পেছনে নরম ব্লুম।",
        "আগের মতোই ফ্রেমওয়ার্ক-অনলি অ্যাপ: খালি dependencies, অপরিবর্তিত build.sh, একই প্যাকেজ আর একই ফিক্সড ডিবাগ কী, তাই v7.1.0 ইনস্টল করলে v7.0.0-র ওপর বসে।",
        "প্রতিটি অবস্থার জন্য নতুন বার্তা: নেটওয়ার্ক নেই, অনুমতি দরকার, খালি লাইব্রেরি, খালি সারি, খালি ডাউনলোড, প্লেলিস্ট নেই আর প্রিয় গান নেই, দুই ভাষাতেই।",
        "সংস্করণ 7.1.0 (versionCode 28)। আগের সব ফিচার আছে আর আগের সব পরীক্ষা সবুজ আছে।",
        "পরীক্ষা: Test26, Test30, Test40, Test50, Test60, Test70 আর নতুন Test80 মাল্টি-জব পোর্ট, পোল URL, কোলাজ স্লট, রেন্ডার হেল্পার আর দুই ভাষার প্রতিটি ভাষা কী যাচাই করে। Python টুল পরীক্ষা দুই পোর্টে দুই জব যাচাই করে।"
    )

    fun numberedText(): String = points.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")

    fun numberedTextBn(): String = pointsBn.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
}
