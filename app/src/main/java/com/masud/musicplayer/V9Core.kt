package com.masud.musicplayer

/**
 * v7.2.0 pure logic: version, per-track bloom colour maths, glass dialog text mapping,
 * open-row action strip rules and the v7.2 What's new text. No Android imports.
 */

object AppVersion9 {
    const val VERSION_NAME = "7.2.0"
    const val VERSION_CODE = 29
    const val USER_AGENT = "MusicPlayer/$VERSION_NAME (Android; com.masud.musicplayer)"
    const val TOOL_URL = AppVersion6.TOOL_URL
    const val DOWNLOADER_VERSION = "7.1.0"
}

/**
 * Per-track bloom colour: the dominant usable colour of a cover bitmap, cached per track.
 * Pixels that are too dark, too pale or nearly grey are skipped so the bloom stays colourful.
 */
object BloomColorMath {
    private const val MIN_LUM = 28f
    private const val MAX_LUM = 232f
    private const val MIN_SAT = 0.12f

    fun luminance(r: Int, g: Int, b: Int): Float = 0.299f * r + 0.587f * g + 0.114f * b

    fun saturation(r: Int, g: Int, b: Int): Float {
        val max = maxOf(r, maxOf(g, b)).toFloat()
        val min = minOf(r, minOf(g, b)).toFloat()
        return if (max <= 0f) 0f else (max - min) / max
    }

    /** True when a pixel can feed the bloom (opaque, mid brightness, some colour). */
    fun usable(argb: Int): Boolean {
        val a = (argb ushr 24) and 0xFF
        if (a < 160) return false
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val lum = luminance(r, g, b)
        if (lum < MIN_LUM || lum > MAX_LUM) return false
        return saturation(r, g, b) >= MIN_SAT
    }

    /**
     * Dominant colour of an ARGB pixel array. Saturation-weighted average over usable pixels.
     * Returns [fallback] when there is no usable pixel (for example a black and white cover).
     */
    fun dominant(pixels: IntArray, fallback: Int): Int {
        var wr = 0f
        var wg = 0f
        var wb = 0f
        var wsum = 0f
        for (p in pixels) {
            if (!usable(p)) continue
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val weight = 0.25f + saturation(r, g, b)
            wr += r * weight
            wg += g * weight
            wb += b * weight
            wsum += weight
        }
        if (wsum <= 0f) return fallback
        val r = (wr / wsum).toInt().coerceIn(0, 255)
        val g = (wg / wsum).toInt().coerceIn(0, 255)
        val b = (wb / wsum).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Track part of the bloom cache key: the cover uri, or "accent" when there is none. */
    fun trackKey(uri: String?): String = if (uri.isNullOrBlank()) "accent" else uri.trim()

    /** Cache key for the bloom bitmap: track plus colour, so each track has its own entry. */
    fun cacheKey(trackKey: String?, color: Int): String =
        "bloom:" + trackKey(trackKey) + ":" + Integer.toHexString(color)

    /** Track colour chosen for a bloom: cover colour when known, else the accent fallback. */
    fun colorFor(trackColor: Int?, fallback: Int): Int = trackColor ?: fallback
}

/** Glass dialog text mapping: what the one dialog builder shows for each field. */
data class GlassDialogTexts(
    val title: String,
    val message: String,
    val positive: String,
    val negative: String,
    val neutral: String
) {
    fun all(): List<String> = listOf(title, message, positive, negative, neutral)
    fun actionLabels(): List<String> = listOf(positive, negative, neutral).filter { it.isNotBlank() }
}

object GlassDialogSpec {
    /**
     * Resolves title, message and the three action labels for the chosen language.
     * Bangla goes through LegacyBn at render time, so a dialog built later is still correct.
     */
    fun resolve(
        title: String,
        message: String = "",
        positive: String = "",
        negative: String = "",
        neutral: String = "",
        bangla: Boolean
    ): GlassDialogTexts = GlassDialogTexts(
        title = LegacyBn.tr(title, bangla),
        message = LegacyBn.tr(message, bangla),
        positive = LegacyBn.tr(positive, bangla),
        negative = LegacyBn.tr(negative, bangla),
        neutral = LegacyBn.tr(neutral, bangla)
    )

    /** Fallback action label when a dialog has only a message ("OK" / "ঠিক আছে"). */
    fun defaultPositive(bangla: Boolean): String = if (bangla) "ঠিক আছে" else "OK"
}

/** Open-row action strip rules: how far a swiped row opens and how visible the strip is. */
object RowStripMath {
    const val STRIP_DP = 132f
    const val SNAP_FRACTION = 0.35f

    fun reveal(swipePx: Int, widthPx: Int): Float {
        if (widthPx <= 0) return 0f
        return (swipePx.toFloat() / widthPx).coerceIn(0f, 1f)
    }

    /** True when the row should stay open after the finger lifts. */
    fun shouldOpen(swipePx: Int, widthPx: Int): Boolean = reveal(swipePx, widthPx) >= SNAP_FRACTION

    /** Strip visibility: fades in over the first 35 percent, then stays fully visible. */
    fun stripAlpha(swipePx: Int, widthPx: Int): Float {
        val r = reveal(swipePx, widthPx) / SNAP_FRACTION
        return r.coerceIn(0f, 1f)
    }

    /** Strip width in dp for a number of actions, clamped so it never covers the whole row. */
    fun stripWidthDp(actions: Int): Float = (actions.coerceIn(1, 3) * 44f).coerceAtMost(STRIP_DP)
}

/** v7.2.0 What's new card text (English, 12 points, no em dash). */
object WhatsNew72 {
    const val VERSION = AppVersion9.VERSION_NAME
    val points: List<String> = listOf(
        "Per-track bloom: the glow behind the cover art now uses a colour taken from each cover bitmap (cached per track), not only the theme accent. Black and white covers fall back to the accent.",
        "One glass dialog builder now handles the old AlertDialog call sites. Titles, messages and buttons are translated when the dialog opens. A built dialog re-reads the current language, so a label created later is still correct.",
        "Text is translated at render time: the localizer re-checks view text on every layout pass, so a label set after the theme apply is translated too.",
        "Aurora Glass surfaces, glass tab bar and the accent rim and sheen from v7.1 now run on all 12 presets in light and dark, with the per-track bloom behind the main cover art on Home and Now Playing.",
        "New messages in both languages for dialogs, long error bodies, permission texts and update notices through the shared translation table (now over 340 entries plus number patterns).",
        "Library and Settings keep their collapsing titles; the open-row action strip and drag scrim rules are tested pure helpers.",
        "Playlist collage covers and playlist detail collage header stay from v7.1, refreshed when tracks change.",
        "Termux multi-job progress stays from v7.1: one port per job (8765 to 8772), one card per job.",
        "Downloader tool 7.1.0 stays compatible; sites.json is shared byte for byte with the app.",
        "Same framework-only app: empty dependencies, build.sh unchanged, same package and same fixed debug key, so v7.2.0 installs over v7.1.0.",
        "Version 7.2.0 (versionCode 29). All earlier features stay and earlier tests remain green.",
        "Tests: Test26, Test30, Test40, Test50, Test60, Test70, Test80 stay green and new Test90 covers both languages, dialog mapping, bloom colour and cache keys, row strip rules, wiring markers and the hardcoded-string allowlist scan. Python tool tests pass."
    )
    val pointsBn: List<String> = listOf(
        "প্রতি গানের ব্লুম: কভারের পেছনের আলো এখন প্রতিটি কভার বিটম্যাপ থেকে নেওয়া রঙে তৈরি (প্রতি গানে ক্যাশ করা), শুধু থিমের অ্যাকসেন্ট নয়। সাদা-কালো কভারে অ্যাকসেন্ট রঙ ব্যবহার হয়।",
        "একটি গ্লাস ডায়ালগ বিল্ডার এখন আগের AlertDialog জায়গাগুলো সামলায়। শিরোনাম, বার্তা আর বাটন খোলার সময় অনুবাদ হয়। পরে বানানো লেখাও সঠিক ভাষায় আসে।",
        "রেন্ডার সময় অনুবাদ: প্রতি লেআউট পাসে লেখা আবার দেখা হয়, তাই থিম অ্যাপ্লাইয়ের পরে বসানো লেবেলও অনূদিত হয়।",
        "v7.1-এর Aurora Glass সারফেস, গ্লাস ট্যাব বার, অ্যাকসেন্ট রিম আর শিন ১২টি প্রিসেটেই লাইট ও ডার্কে চলে, আর হোম ও এখন চলছে-র মূল কভারের পেছনে প্রতি গানের ব্লুম থাকে।",
        "ডায়ালগ, লম্বা এরর বার্তা, অনুমতির লেখা আর আপডেট নোটিশের নতুন বার্তা দুই ভাষায় ভাগ করা অনুবাদ টেবিলে (এখন ৩৪০-এর বেশি এন্ট্রি ও সংখ্যার প্যাটার্ন)।",
        "লাইব্রেরি আর সেটিংসে স্ক্রলে ছোট হওয়া শিরোনাম আছে; খোলা রোর অ্যাকশন স্ট্রিপ আর ড্র্যাগ স্ক্রিমের নিয়ম খাঁটি হেল্পার হিসেবে পরীক্ষিত।",
        "v7.1-এর প্লেলিস্ট কোলাজ কভার আর ডিটেইল হেডারের কোলাজ আছে, গান বদলালে নিজেই রিফ্রেশ হয়।",
        "v7.1-এর Termux মাল্টি-জব প্রগ্রেস আছে: প্রতি জব আলাদা পোর্টে (৮৭৬৫ থেকে ৮৭৭২), প্রতি জবের আলাদা কার্ড।",
        "ডাউনলোডার টুল 7.1.0 আগের মতোই চলে; sites.json অ্যাপের সঙ্গে বাইটে বাইটে এক।",
        "আগের মতোই ফ্রেমওয়ার্ক-অনলি অ্যাপ: খালি dependencies, অপরিবর্তিত build.sh, একই প্যাকেজ আর একই ফিক্সড ডিবাগ কী, তাই v7.2.0 ইনস্টল করলে v7.1.0-র ওপর বসে।",
        "সংস্করণ 7.2.0 (versionCode 29)। আগের সব ফিচার আছে আর আগের সব পরীক্ষা সবুজ আছে।",
        "পরীক্ষা: Test26, Test30, Test40, Test50, Test60, Test70, Test80 সবুজ থাকে আর নতুন Test90 দুই ভাষা, ডায়ালগ ম্যাপিং, ব্লুম রঙ ও ক্যাশ কী, রো স্ট্রিপ নিয়ম, তারের চিহ্ন আর হার্ডকোড লেখার স্ক্যান যাচাই করে। Python টুল পরীক্ষা পাস করে।"
    )

    fun numberedText(): String = points.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
    fun numberedTextBn(): String = pointsBn.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
    /** Extra v7.2 entries appended to the shared Bangla table at runtime by LegacyBnExtra. */
    val extraBn: Map<String, String> = mapOf(
        "OK" to "ঠিক আছে",
        "Version" to "সংস্করণ",
        "Loading..." to "লোড হচ্ছে...",
        "Downloading..." to "ডাউনলোড হচ্ছে...",
        "Connecting..." to "সংযোগ করা হচ্ছে...",
        "Are you sure?" to "আপনি নিশ্চিত?",
        "Delete this item?" to "এটি মুছে ফেলবেন?",
        "This cannot be undone." to "এটি আর ফেরানো যাবে না।",
        "Permission is needed to read your music." to "গান পড়ার জন্য অনুমতি দরকার।",
        "Permission denied. You can allow it in system settings." to "অনুমতি দেওয়া হয়নি। সিস্টেম সেটিংসে দিতে পারেন।",
        "No internet. Check your connection and try again." to "ইন্টারনেট নেই। সংযোগ দেখে আবার চেষ্টা করুন।",
        "The server did not respond. Try again later." to "সার্ভার সাড়া দেয়নি। পরে আবার চেষ্টা করুন।",
        "This link is not supported." to "এই লিংকটি সমর্থিত নয়।",
        "The download failed. Check the link and try again." to "ডাউনলোড ব্যর্থ হয়েছে। লিংক দেখে আবার চেষ্টা করুন।",
        "Not enough space to save this file." to "এই ফাইল সেভ করার জায়গা নেই।",
        "The file was saved to your downloads folder." to "ফাইলটি ডাউনলোড ফোল্ডারে সেভ হয়েছে।",
        "A new version is available." to "নতুন সংস্করণ এসেছে।",
        "You already have the latest version." to "আপনার কাছে নতুন সংস্করণ আছে।",
        "Update check finished." to "আপডেট দেখা শেষ।",
        "Could not check for updates right now." to "এখন আপডেট দেখা যাচ্ছে না।",
        "The update file was downloaded. Install it from the downloads folder." to "আপডেট ফাইল ডাউনলোড হয়েছে। ডাউনলোড ফোল্ডার থেকে ইনস্টল করুন।",
        "The update file could not be downloaded." to "আপডেট ফাইল ডাউনলোড হয়নি।",
        "Open the file to install it." to "ইনস্টল করতে ফাইলটি খুলুন।",
        "Installation cancelled." to "ইনস্টল বাতিল হয়েছে।",
        "Cancel" to "বাতিল",
        "Delete" to "মুছুন",
        "Rename" to "নাম বদলান",
        "Save" to "সেভ করুন",
        "Done" to "হয়ে গেছে",
        "Retry" to "আবার চেষ্টা",
        "Close" to "বন্ধ",
        "No" to "না",
        "Yes" to "হ্যাঁ",
        "Later" to "পরে",
        "Update" to "আপডেট",
        "Open" to "খুলুন",
        "Share" to "শেয়ার",
        "Move up" to "উপরে নিন",
        "Move down" to "নিচে নিন",
        "Remove from playlist" to "প্লেলিস্ট থেকে বাদ দিন",
        "Delete playlist?" to "প্লেলিস্ট মুছবেন?",
        "Songs stay on your phone. Only this playlist is removed." to "গানগুলো ফোনে থেকে যাবে। শুধু এই প্লেলিস্ট মুছে যাবে।",
        "Open Termux" to "Termux খুলুন",
        "Copy" to "কপি করুন",
        "Copied" to "কপি হয়েছে",
        "Use Termux mode" to "Termux মোড চালু করুন",
        "Connect" to "কানেক্ট",
        "Send to Termux" to "Termux-এ পাঠান",
        "Termux" to "Termux অ্যাপ",
        "Sleep timer" to "স্লিপ টাইমার",
        "Custom sleep timer" to "নিজের স্লিপ টাইমার",
        "Off" to "বন্ধ",
        "10 minutes" to "১০ মিনিট",
        "15 minutes" to "১৫ মিনিট",
        "30 minutes" to "৩০ মিনিট",
        "45 minutes" to "৪৫ মিনিট",
        "60 minutes" to "৬০ মিনিট",
        "90 minutes" to "৯০ মিনিট",
        "End of current song" to "চলতি গান শেষে",
        "End of queue" to "সারি শেষে",
        "Choose a folder" to "ফোল্ডার বাছুন",
        "Choose a language" to "ভাষা বাছুন",
        "Choose a theme" to "থিম বাছুন",
        "Choose a sort order" to "সাজানোর নিয়ম বাছুন",
        "Choose a quality" to "কোয়ালিটি বাছুন",
        "Choose a format" to "ফরম্যাট বাছুন",
        "Choose an action" to "কাজ বাছুন",
        "Select all" to "সব বাছুন",
        "Clear selection" to "বাছাই মুছুন",
        "Play selected" to "বাছাই করা চালান",
        "Queue selected" to "বাছাই করা সারিতে দিন",
        "Add selected to playlist" to "বাছাই করা প্লেলিস্টে দিন",
        "Unfav selected" to "বাছাই করা আনফেভ করুন",
        "Settings" to "সেটিংস",
        "Library" to "লাইব্রেরি",
        "Playlists" to "প্লেলিস্ট",
        "Queue" to "সারি",
        "Home" to "হোম",
        "Search" to "খুঁজুন",
        "About" to "সম্পর্কে",
        "Guide" to "গাইড",
        "Downloads" to "ডাউনলোড",
        "Update Center" to "আপডেট সেন্টার",
        "Listening Stats" to "শোনার হিসাব",
        "Equalizer" to "ইকুয়ালাইজার",
        "Sleep timer set" to "স্লিপ টাইমার সেট হয়েছে",
        "Sleep timer turned off" to "স্লিপ টাইমার বন্ধ হয়েছে",
        "Nothing to undo" to "ফেরানোর কিছু নেই",
        "Added to favorites" to "প্রিয় গানে যোগ হয়েছে",
        "Removed from favorites" to "প্রিয় গান থেকে বাদ হয়েছে",
        "Added to Unfav. It will only play when you tap it." to "আনফেভে যোগ হয়েছে। শুধু ট্যাপ করলে চলবে।",
        "Removed from Unfav" to "আনফেভ থেকে বাদ হয়েছে",
        "Added to queue" to "সারিতে যোগ হয়েছে",
        "Will play next" to "পরের গান হিসেবে চলবে",
        "Lyrics not found" to "লিরিক্স পাওয়া যায়নি",
        "Copied to clipboard" to "ক্লিপবোর্ডে কপি হয়েছে",
        "Moved to top" to "উপরে নেওয়া হয়েছে",
        "Hidden folders updated" to "লুকানো ফোল্ডার আপডেট হয়েছে",
        "Folder selected" to "ফোল্ডার বাছা হয়েছে",
        "Rescan finished" to "আবার স্ক্যান শেষ",
        "Scanning music" to "গান স্ক্যান হচ্ছে",
        "No music found on this phone yet." to "এই ফোনে এখনো কোনো গান পাওয়া যায়নি।",
        "Add some music or grant audio permission." to "গান যোগ করুন বা অডিও অনুমতি দিন।",
        "Favorites" to "প্রিয় গান",
        "Recently Played" to "সম্প্রতি শোনা",
        "Recently Added" to "সম্প্রতি যোগ হওয়া",
        "Most Played" to "সবচেয়ে বেশি শোনা",
        "Never Played" to "কখনো শোনা হয়নি",
        "All Songs" to "সব গান",
        "Artists" to "শিল্পী",
        "Albums" to "অ্যালবাম",
        "Folders" to "ফোল্ডার",
        "Songs" to "গান",
        "Play all" to "সব চালান",
        "Shuffle" to "শাফল",
        "Now Playing" to "এখন চলছে",
        "Up next" to "এর পর",
        "Lyrics" to "লিরিক্স",
        "Save as playlist" to "প্লেলিস্ট হিসেবে সেভ",
        "Clear queue" to "সারি খালি করুন",
        "Remove from queue" to "সারি থেকে বাদ দিন",
        "Play next" to "পরের গান হিসেবে চালান",
        "Add to queue" to "সারিতে যোগ করুন",
        "Add to playlist" to "প্লেলিস্টে যোগ করুন",
        "Add to favorites" to "প্রিয় গানে যোগ করুন",
        "Remove from favorites" to "প্রিয় গান থেকে বাদ দিন",
        "Song info" to "গানের তথ্য",
        "Edit tags" to "ট্যাগ এডিট",
        "Share" to "শেয়ার",
        "Delete file" to "ফাইল মুছুন",
        "Add music to your phone to start" to "শুরু করতে ফোনে গান যোগ করুন",
        "Audio access needed" to "অডিও অনুমতি দরকার",
        "Audio permission is needed first" to "আগে অডিও অনুমতি দরকার",
        "Blocked from autoplay. Tap a song to play it once." to "অটোপ্লে থেকে ব্লক। একবার চালাতে গানটিতে ট্যাপ করুন।",
        "Colour cycle" to "কালার সাইকেল",
        "Colour cycle period" to "কালার সাইকেলের সময়",
        "Continue" to "চালিয়ে যান",
        "Could not create folder. Choose Internal Storage root and try again." to "ফোল্ডার বানানো যায়নি। Internal Storage root বেছে আবার চেষ্টা করুন।",
        "Could not save the playlist" to "প্লেলিস্ট সেভ করা যায়নি",
        "Create Music+ folder" to "Music+ ফোল্ডার বানান",
        "Folder hidden" to "ফোল্ডার লুকানো হয়েছে",
        "Folder is visible again" to "ফোল্ডার আবার দেখা যাচ্ছে",
        "Hide folder" to "ফোল্ডার লুকান",
        "Hide this folder?" to "এই ফোল্ডারটি লুকাবেন?",
        "Listening time, the 7-day chart and play counts are cleared. Your songs, favorites and playlists stay." to "শোনার সময়, ৭ দিনের চার্ট আর চালানোর হিসাব মুছে যাবে। গান, প্রিয় গান আর প্লেলিস্ট থেকে যাবে।",
        "MUSIC PLAYER needs permission to read the music files on your phone so it can show your songs." to "গান দেখাতে MUSIC PLAYER-এর ফোনের মিউজিক ফাইল পড়ার অনুমতি দরকার।",
        "Music stops at the end of the queue. Volume fades out first." to "সারি শেষ হলে গান থামবে। আগে ভলিউম ধীরে কমবে।",
        "Music stops at the end of this song. Volume fades out first." to "এই গান শেষ হলে গান থামবে। আগে ভলিউম ধীরে কমবে।",
        "My Queue" to "আমার সারি",
        "No duplicate songs found" to "একই গান পাওয়া যায়নি",
        "No file picker is available" to "ফাইল বাছার সুবিধা পাওয়া যায়নি",
        "No hidden folders. Long-press a folder in Library → Folders to hide it." to "লুকানো ফোল্ডার নেই। লুকাতে লাইব্রেরি → Folders-এ ফোল্ডার চেপে ধরে রাখুন।",
        "No songs yet" to "এখনো গান নেই",
        "Reset stats?" to "হিসাব রিসেট করবেন?",
        "Reset to Music+" to "Music+ ফোল্ডারে ফেরান",
        "Scanning library..." to "লাইব্রেরি স্ক্যান হচ্ছে...",
        "Scanning library…" to "লাইব্রেরি স্ক্যান হচ্ছে…",
        "Sort songs by" to "গান সাজান",
        "Stats reset" to "হিসাব রিসেট হয়েছে",
        "Tap a copy to play it once" to "একবার চালাতে একটি কপিতে ট্যাপ করুন",
        "The queue is empty. Play songs first." to "সারি খালি। আগে গান চালান।",
        "Theme preset" to "থিম প্রিসেট",
        "Unfav" to "আনফেভ",
        "Feel the music" to "গানের সুরে ভাসুন",
        "Search songs, artists, albums, folders" to "গান, শিল্পী, অ্যালবাম, ফোল্ডার খুঁজুন",
        "Search songs, artists, albums" to "গান, শিল্পী, অ্যালবাম খুঁজুন",
        "Play all" to "সব চালান",
        "Now Playing" to "এখন চলছে",
        "Sleep timer" to "স্লিপ টাইমার",
        "Download music" to "গান ডাউনলোড",
        "Downloads folder" to "ডাউনলোড ফোল্ডার",
        "Import M3U" to "M3U আনুন",
        "New playlist" to "নতুন প্লেলিস্ট",
        "Rename playlist" to "প্লেলিস্টের নাম বদলান",
        "Delete playlist" to "প্লেলিস্ট মুছুন",
        "Player" to "প্লেয়ার",
        "Dismiss" to "বন্ধ করুন",
        "Apply" to "প্রয়োগ করুন",
        "A shared media file was received, but this version accepts shareable links. Paste a public direct media URL below." to "একটি শেয়ার করা মিডিয়া ফাইল এসেছে, কিন্তু এই সংস্করণ শেয়ার করা লিংক নেয়। নিচে একটি পাবলিক সরাসরি মিডিয়া URL পেস্ট করুন।",
        "A-B repeat cleared" to "A-B রিপিট মুছে ফেলা হয়েছে",
        "All songs here are in Unfav. Tap one song to play it manually." to "এখানে সব গান আনফেভে আছে। নিজে চালাতে একটি গানে ট্যাপ করুন।",
        "Cannot play this song" to "এই গানটি চালানো যায়নি",
        "Could not export the playlist" to "প্লেলিস্ট রপ্তানি করা যায়নি",
        "Could not save tags" to "ট্যাগ সেভ করা যায়নি",
        "Design reset" to "ডিজাইন রিসেট হয়েছে",
        "Design saved" to "ডিজাইন সেভ হয়েছে",
        "Download started" to "ডাউনলোড শুরু হয়েছে",
        "Edits removed" to "এডিট মুছে ফেলা হয়েছে",
        "Music will stop at the end of the queue" to "সারি শেষ হলে গান থামবে",
        "Music will stop at the end of this song" to "এই গান শেষ হলে গান থামবে",
        "No browser or app is available to open this link." to "এই লিংক খোলার জন্য কোনো ব্রাউজার বা অ্যাপ নেই।",
        "No songs matched the M3U file" to "M3U ফাইলে কোনো গান মেলেনি",
        "Playing this Unfav song once. Next songs skip Unfav." to "এই আনফেভ গানটি একবার চলছে। পরের গানগুলো আনফেভ বাদ দেবে।",
        "Please enter a valid http:// or https:// media URL." to "একটি সঠিক http:// বা https:// মিডিয়া URL লিখুন।",
        "Preset deleted" to "প্রিসেট মুছে ফেলা হয়েছে",
        "Preset renamed" to "প্রিসেটের নাম বদলানো হয়েছে",
        "Rename preset" to "প্রিসেটের নাম বদলান",
        "Save preset" to "প্রিসেট সেভ করুন",
        "Sound controls closed after an error. Details are in Download/appcrash.txt" to "সমস্যার পরে সাউন্ড কন্ট্রোল বন্ধ হয়েছে। বিস্তারিত Download/appcrash.txt-এ আছে।",
        "Sound reset to normal" to "সাউন্ড আগের অবস্থায় এসেছে",
        "Sound screen closed after an error. Details are in Download/appcrash.txt" to "সমস্যার পরে সাউন্ড স্ক্রিন বন্ধ হয়েছে। বিস্তারিত Download/appcrash.txt-এ আছে।",
        "Started from 0:00" to "0:00 থেকে শুরু",
        "Started from the beginning" to "শুরু থেকে চালু হয়েছে",
        "Tags saved" to "ট্যাগ সেভ হয়েছে",
        "That name is already used" to "এই নাম আগেই ব্যবহার হয়েছে",
        "The library is still updating. The song will be in Library in a moment." to "লাইব্রেরি এখনো আপডেট হচ্ছে। গানটি একটু পরেই লাইব্রেরিতে থাকবে।",
        "The song is still being added to the library. Try again in a moment." to "গানটি এখনো লাইব্রেরিতে যোগ হচ্ছে। একটু পরে আবার চেষ্টা করুন।",
        "This link does not look like a direct supported media file. A webpage URL cannot be treated as an MP3/MP4 download." to "এই লিংকটি সরাসরি সমর্থিত মিডিয়া ফাইল নয়। একটি ওয়েবপেজ URL-কে MP3/MP4 ডাউনলোড বলা যায় না।",
        "This song is in Unfav. Remove it from Unfav to queue it." to "এই গানটি আনফেভে আছে। সারিতে দিতে আগে আনফেভ থেকে বাদ দিন।",
        "Unfav songs are skipped" to "আনফেভ গানগুলো বাদ দেওয়া হয়",
    )
}
