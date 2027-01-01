package com.masud.musicplayer

/**
 * v7.3.0 pure logic: version, widget rules (size to layout, resize, progress and time text,
 * next-track line, cache keys, update interval, control to action mapping), widget labels
 * and text in English and Bangla, and the v7.3 What's new text. No Android imports, so
 * every rule here is JVM-tested by Test100.
 */

object AppVersion10 {
    const val VERSION_NAME = "7.3.0"
    const val VERSION_CODE = 30
    const val USER_AGENT = "MusicPlayer/$VERSION_NAME (Android; com.masud.musicplayer)"
    const val TOOL_URL = AppVersion6.TOOL_URL
    const val DOWNLOADER_VERSION = "7.1.0"
}

object WidgetMath {
    const val NOW_PLAYING = 1
    const val PREMIUM = 2
    const val MINI = 3
    const val QUICK = 4

    val ALL: List<Int> = listOf(NOW_PLAYING, PREMIUM, MINI, QUICK)

    /** Backup update period written in every appwidget-provider XML. */
    const val UPDATE_PERIOD_MS = 30 * 60 * 1000
    const val BACKUP_MINUTES = 30

    /** Live progress tick: about 1 s while playing, 0 when paused, 5 s in Low power. */
    const val TICK_PLAYING_MS = 1000L
    const val TICK_LOW_POWER_MS = 5000L

    /** Largest art edge sent to RemoteViews, to stay well under the Binder 1 MB limit. */
    const val MAX_ART_PX = 256

    /** Android launcher cell size to dp: cells * 70 - 30. */
    fun cellDp(cells: Int): Int = cells.coerceAtLeast(1) * 70 - 30

    /** Layout chosen for a widget kind at a given size (dp). Used on add and on resize. */
    fun layoutFor(kind: Int, widthDp: Int, heightDp: Int): String = when {
        kind == QUICK -> "widget_quick_play"
        widthDp < 180 -> "widget_mini"
        heightDp >= 250 && widthDp >= 300 -> "widget_premium"
        kind == MINI -> "widget_mini"
        kind == PREMIUM -> "widget_premium"
        else -> "widget_now_playing"
    }

    /** True when a resize changed the layout choice, so the widget must be rebuilt. */
    fun resizeChangesLayout(kind: Int, oldW: Int, oldH: Int, newW: Int, newH: Int): Boolean =
        layoutFor(kind, oldW, oldH) != layoutFor(kind, newW, newH)

    /** Progress percent 0..100, safe for a zero or unknown duration. */
    fun percent(positionMs: Long, durationMs: Long): Int {
        if (durationMs <= 0L) return 0
        val pos = positionMs.coerceIn(0L, durationMs)
        return ((pos * 100L) / durationMs).toInt().coerceIn(0, 100)
    }

    /** Time text: m:ss under one hour, h:mm:ss above. */
    fun timeText(ms: Long): String {
        val total = ms.coerceAtLeast(0L) / 1000L
        val h = total / 3600L
        val m = (total % 3600L) / 60L
        val s = total % 60L
        val ss = if (s < 10) "0$s" else "$s"
        return if (h > 0) "$h:${if (m < 10) "0$m" else "$m"}:$ss" else "$m:$ss"
    }

    /** "elapsed / total" line shown under a progress bar. */
    fun elapsedTotal(positionMs: Long, durationMs: Long): String =
        timeText(positionMs) + " / " + timeText(durationMs)

    /** Next-track line for the Premium widget. */
    fun upNextLine(title: String?, artist: String?, bangla: Boolean = false): String {
        val t = title?.trim().orEmpty()
        if (t.isEmpty()) return if (bangla) "পরের গান নেই" else "Up next: nothing queued"
        val a = artist?.trim().orEmpty()
        val body = if (a.isEmpty()) t else "$t • $a"
        return if (bangla) "পরের গান: $body" else "Up next: $body"
    }

    /** Art cache key: song id, target size and cover uri hash. */
    fun artCacheKey(songId: Long, uri: String?, px: Int): String {
        val hash = (uri ?: "").hashCode().toLong() and 0xFFFFFFFFL
        return "wart:$songId:${px.coerceIn(16, MAX_ART_PX)}:$hash"
    }

    /** Bloom cache key: track key, colour and target size. */
    fun bloomCacheKey(trackKey: String?, color: Int, px: Int): String =
        "wbloom:" + BloomColorMath.trackKey(trackKey) + ":" + Integer.toHexString(color) + ":" + px.coerceIn(16, MAX_ART_PX)

    /** Art edge in pixels for a widget width in dp, clamped to the Binder-safe limit. */
    fun artSizePx(widthDp: Int, density: Float): Int {
        val raw = (widthDp.coerceIn(24, MAX_ART_PX) * density.coerceAtLeast(0.5f)).toInt()
        return raw.coerceIn(32, MAX_ART_PX)
    }

    /** Art edge for the mini and quick strip (smaller, so the bitmap stays tiny). */
    fun smallArtSizePx(density: Float): Int = (52f * density.coerceAtLeast(0.5f)).toInt().coerceIn(24, 128)

    /** Progress update interval in ms: 1 s playing, 0 paused, 5 s Low power. */
    fun updateIntervalMs(playing: Boolean, lowPower: Boolean): Long = when {
        !playing -> 0L
        lowPower -> TICK_LOW_POWER_MS
        else -> TICK_PLAYING_MS
    }

    /** Only the widgets with a progress bar need the per-second tick. */
    fun needsProgressTick(kind: Int): Boolean = kind == NOW_PLAYING || kind == PREMIUM

    /** Seconds skipped by a tap on the seek bar area in the Premium widget. */
    const val SEEK_STEP_MS = 15_000

    fun seekTarget(positionMs: Long, durationMs: Long, forward: Boolean): Int {
        if (durationMs <= 0L) return 0
        val next = if (forward) positionMs + SEEK_STEP_MS else positionMs - SEEK_STEP_MS
        return next.coerceIn(0L, durationMs).toInt()
    }

    /** Control names shown by each widget kind. */
    fun controlsFor(kind: Int): List<String> = when (kind) {
        NOW_PLAYING -> listOf("open", "prev", "play_pause", "next")
        PREMIUM -> listOf("open", "shuffle", "prev", "play_pause", "next", "like", "seek")
        MINI -> listOf("open", "play_pause")
        QUICK -> listOf("fav", "recent", "playlist", "open", "play_pause")
        else -> emptyList()
    }

    /** Broadcast action for a widget control, or null for an unknown control. */
    fun actionFor(control: String): String? = when (control) {
        "play_pause" -> Actions.PLAY_PAUSE
        "next" -> Actions.NEXT
        "prev" -> Actions.PREV
        "shuffle" -> Actions.SHUFFLE
        "like" -> Actions.LIKE
        "fav" -> Actions.QUICK_FAVORITE
        "recent" -> Actions.QUICK_RECENT
        "playlist" -> Actions.QUICK_PLAYLIST
        "open" -> Actions.OPEN
        "seek" -> Actions.SEEK_FORWARD
        else -> null
    }

    /** Stable PendingIntent request code for a control on a kind. */
    fun requestCode(kind: Int, control: String): Int {
        val idx = controlsFor(kind).indexOf(control).coerceAtLeast(0)
        return kind * 100 + idx
    }

    /** Provider class simple name for a kind. */
    fun providerFor(kind: Int): String = when (kind) {
        NOW_PLAYING -> "NowPlayingWidgetProvider"
        PREMIUM -> "PremiumPlayerWidgetProvider"
        MINI -> "MiniPlayerWidgetProvider"
        QUICK -> "QuickPlayWidgetProvider"
        else -> "NowPlayingWidgetProvider"
    }

    fun infoXml(kind: Int): String = when (kind) {
        NOW_PLAYING -> "widget_info_now_playing"
        PREMIUM -> "widget_info_premium"
        MINI -> "widget_info_mini"
        QUICK -> "widget_info_quick_play"
        else -> "widget_info_now_playing"
    }

    /** Boolean control states encoded for the wire between renderer and RemoteViews. */
    fun shuffleAction(shuffleOn: Boolean): String = if (shuffleOn) "shuffle" else "shuffle"
    fun likeControl(control: String, liked: Boolean): String = if (liked) "like_on" else control

    object Actions {
        const val PREFIX = "com.masud.musicplayer.WIDGET_"
        const val PLAY_PAUSE = PREFIX + "PLAY_PAUSE"
        const val NEXT = PREFIX + "NEXT"
        const val PREV = PREFIX + "PREV"
        const val SHUFFLE = PREFIX + "SHUFFLE"
        const val LIKE = PREFIX + "LIKE"
        const val QUICK_FAVORITE = PREFIX + "QUICK_FAVORITE"
        const val QUICK_RECENT = PREFIX + "QUICK_RECENT"
        const val QUICK_PLAYLIST = PREFIX + "QUICK_PLAYLIST"
        const val SEEK_FORWARD = PREFIX + "SEEK_FORWARD"
        const val SEQ_FORWARD = PREFIX + "SEEK_FORWARD"
        const val SEQ_BACK = PREFIX + "SEEK_BACK"
        const val OPEN = PREFIX + "OPEN"
    }
}

/** Widget labels, descriptions and Settings text in English and Bangla. */
object WidgetTexts {
    const val NOW_PLAYING_LABEL = "Now Playing"
    const val PREMIUM_LABEL = "Premium Player"
    const val MINI_LABEL = "Mini Player"
    const val QUICK_LABEL = "Quick Play"

    const val NOW_PLAYING_DESC = "Album art, title, progress and controls"
    const val PREMIUM_DESC = "Large art with bloom, seek bar, full controls and up next"
    const val MINI_DESC = "Tiny glass bar with art, title and play pause"
    const val QUICK_DESC = "Play Favorites, Recent or Playlists in one tap"

    const val SETTINGS_TITLE = "Home screen widgets"
    const val SETTINGS_STATE = "Now Playing, Premium Player, Mini Player and Quick Play"
    const val STEPS_TITLE = "Add a widget to your home screen"
    const val STEPS_MESSAGE = "1. Long press an empty spot on the home screen.\n2. Tap Widgets.\n3. Find MUSIC PLAYER.\n4. Press and hold a widget and place it on the home screen.\n\nNow Playing: 4x2 with art, progress and controls.\nPremium Player: 4x4 with bloom, seek bar, full controls and up next.\nMini Player: 2x1 with art, title and play pause.\nQuick Play: 4x2 with Favorites, Recent and Playlists shortcuts.\n\nIf your launcher hides widgets, the app still works normally."
    const val ADD_NOW_PLAYING = "Add Now Playing widget"
    const val DONE = "Done"

    const val NOTHING_PLAYING = "Nothing playing"
    const val PICK_A_SONG = "Pick a song in Music Player"
    const val SHORTCUT_FAVORITE = "Favorites"
    const val SHORTCUT_RECENT = "Recent"
    const val SHORTCUT_PLAYLIST = "Playlists"
    const val PLAYING_LABEL = "Now playing"
    const val SHUFFLE_ON = "Shuffle on"
    const val SHUFFLE_OFF = "Shuffle off"
    const val LIKE_ON = "Liked"
    const val LIKE_OFF = "Like"

    /** English to Bangla table for widget labels and sentences. */
    val bn: Map<String, String> = mapOf(
        NOW_PLAYING_LABEL to "এখন চলছে",
        PREMIUM_LABEL to "প্রিমিয়াম প্লেয়ার",
        MINI_LABEL to "মিনি প্লেয়ার",
        QUICK_LABEL to "কুইক প্লে",
        NOW_PLAYING_DESC to "অ্যালবাম আর্ট, শিরোনাম, প্রগ্রেস আর কন্ট্রোল",
        PREMIUM_DESC to "বড় আর্ট আর ব্লুম, সিক বার, সব কন্ট্রোল আর পরের গান",
        MINI_DESC to "ছোট গ্লাস বার, আর্ট শিরোনাম আর প্লে পজ",
        QUICK_DESC to "এক ট্যাপে প্রিয়, সাম্প্রতিক বা প্লেলিস্ট চালান",
        SETTINGS_TITLE to "হোম স্ক্রিন widget",
        SETTINGS_STATE to "এখন চলছে, প্রিমিয়াম প্লেয়ার, মিনি প্লেয়ার আর কুইক প্লে",
        STEPS_TITLE to "হোম স্ক্রিনে widget যোগ করুন",
        STEPS_MESSAGE to "১. হোম স্ক্রিনের খালি জায়গায় চেপে ধরে রাখুন।\n২. Widgets-এ ট্যাপ করুন।\n৩. MUSIC PLAYER খুঁজুন।\n৪. একটি widget চেপে ধরে হোম স্ক্রিনে রাখুন।\n\nএখন চলছে: 4x2, আর্ট, প্রগ্রেস আর কন্ট্রোলসহ।\nপ্রিমিয়াম প্লেয়ার: 4x4, ব্লুম, সিক বার, সব কন্ট্রোল আর পরের গানসহ।\nমিনি প্লেয়ার: 2x1, আর্ট, শিরোনাম আর প্লে পজসহ।\nকুইক প্লে: 4x2, প্রিয়, সাম্প্রতিক আর প্লেলিস্ট শর্টকাটসহ।\n\nলঞ্চার widget লুকিয়ে রাখলে অ্যাপ আগের মতোই কাজ করবে।",
        ADD_NOW_PLAYING to "এখন চলছে widget যোগ করুন",
        DONE to "ঠিক আছে",
        NOTHING_PLAYING to "কিছু চলছে না",
        PICK_A_SONG to "Music Player-এ একটি গান বাছুন",
        SHORTCUT_FAVORITE to "প্রিয় গান",
        SHORTCUT_RECENT to "সাম্প্রতিক",
        SHORTCUT_PLAYLIST to "প্লেলিস্ট",
        PLAYING_LABEL to "এখন চলছে",
        SHUFFLE_ON to "শাফল চালু",
        SHUFFLE_OFF to "শাফল বন্ধ",
        LIKE_ON to "প্রিয়",
        LIKE_OFF to "প্রিয় করুন",
        "Up next: nothing queued" to "পরের গান নেই",
        "Up next: " to "পরের গান: ",
        "Add widget" to "widget যোগ করুন",
    )

    fun t(en: String, bangla: Boolean): String = if (!bangla) en else bn[en] ?: LegacyBn.tr(en, true)

    fun label(kind: Int, bangla: Boolean): String = t(
        when (kind) {
            WidgetMath.PREMIUM -> PREMIUM_LABEL
            WidgetMath.MINI -> MINI_LABEL
            WidgetMath.QUICK -> QUICK_LABEL
            else -> NOW_PLAYING_LABEL
        }, bangla
    )

    fun description(kind: Int, bangla: Boolean): String = t(
        when (kind) {
            WidgetMath.PREMIUM -> PREMIUM_DESC
            WidgetMath.MINI -> MINI_DESC
            WidgetMath.QUICK -> QUICK_DESC
            else -> NOW_PLAYING_DESC
        }, bangla
    )
}

/** v7.3.0 What's new card text (English, 12 points, no em dash). */
object WhatsNew73 {
    const val VERSION = AppVersion10.VERSION_NAME
    val points: List<String> = listOf(
        "Now Playing widget (4x2, resizable): rounded album art, title, artist, a moving progress bar with elapsed and total time, Prev, Play-Pause and Next, and a tap that opens Now Playing.",
        "Premium Player widget (4x4, resizable): large art with a per-track bloom glow, big title and artist, seek bar, shuffle, prev, play-pause, next and like, plus an Up next line.",
        "Mini Player widget (2x1): a tiny glass bar with album art, title and Play-Pause.",
        "Quick Play widget (4x2): one-tap shortcuts for Favorites, Recent and Playlists that start playback directly, plus a now playing strip with Play-Pause.",
        "Live updates: widgets refresh when the track or play state changes, and their progress bar and time move about every second while music plays. Paused widgets stop the tick, and Low power slows it to 5 seconds.",
        "Widget buttons use framework PendingIntent broadcasts that call the real player actions. A control tap does not open the app; only the art, title or open area opens Now Playing.",
        "Widgets follow the current theme colours and the light or dark mode, all 12 presets. Art is scaled and cached for the Binder limit, and a backup update runs every 30 minutes.",
        "Widgets update after reboot, after the app updates and when the widget is first added. No new sensitive permission was added.",
        "Settings has a new Home screen widgets row with add steps in English and Bangla and a button that asks the launcher to place the Now Playing widget.",
        "Aurora Glass polish: the mini player bar keeps its glass surface and progress hairline, Now Playing keeps the 3D side-look balls and the karaoke lyric centre, and settings stays in grouped glass cards.",
        "One WidgetsCore.kt holds every widget rule (size to layout, resize, percent and time text, Up next, cache keys, update interval, control to action mapping) with one renderer for all four widgets.",
        "Version 7.3.0 (versionCode 30). Same package com.masud.musicplayer, same fixed key, framework-only Kotlin with empty dependencies, build.sh unchanged. Test100 adds widget checks and all earlier tests stay green."
    )
    val pointsBn: List<String> = listOf(
        "এখন চলছে widget (4x2, রিসাইজ করা যায়): গোলাকার অ্যালবাম আর্ট, শিরোনাম, শিল্পী, চলমান প্রগ্রেস বার আর বাজানো-মোট সময়, Prev, Play-Pause আর Next, আর আর্ট বা শিরোনামে ট্যাপ করলে এখন চলছে স্ক্রিন খোলে।",
        "প্রিমিয়াম প্লেয়ার widget (4x4, রিসাইজ করা যায়): ব্লুম ঝলকসহ বড় আর্ট, বড় শিরোনাম আর শিল্পী, সিক বার, শাফল, prev, play-pause, next আর প্রিয় বাটন, সঙ্গে পরের গানের লাইন।",
        "মিনি প্লেয়ার widget (2x1): ছোট গ্লাস বারে অ্যালবাম আর্ট, শিরোনাম আর Play-Pause।",
        "কুইক প্লে widget (4x2): প্রিয় গান, সাম্প্রতিক আর প্লেলিস্টের এক-ট্যাপ শর্টকাট, ট্যাপ করলেই গান চালু হয়, সঙ্গে এখন চলছে স্ট্রিপ আর Play-Pause।",
        "লাইভ আপডেট: গান বা প্লে অবস্থা বদলালে widget বদলায়, আর গান চলাকালে প্রগ্রেস বার ও সময় প্রতি সেকেন্ডে সরে। থেমে থাকলে টিক বন্ধ, লো পাওয়ারে ৫ সেকেন্ডে ধীর।",
        "widget বাটন framework PendingIntent ব্রডকাস্ট দিয়ে আসল প্লেয়ার অ্যাকশন চালায়। কন্ট্রোলে ট্যাপ করলে অ্যাপ খোলে না; শুধু আর্ট, শিরোনাম বা খোলার জায়গায় ট্যাপে এখন চলছে খোলে।",
        "widget এখনকার থিমের রঙ আর লাইট বা ডার্ক মোড মানে, ১২টি প্রিসেটেই। আর্ট ছোট করে ক্যাশে রাখা হয়, আর ৩০ মিনিটে ব্যাকআপ আপডেট চলে।",
        "রিবুটের পরে, অ্যাপ আপডেটের পরে আর widget প্রথম যোগ করার সময় widget আপডেট হয়। নতুন কোনো সংবেদনশীল অনুমতি যোগ হয়নি।",
        "সেটিংসে নতুন হোম স্ক্রিন widget সারি আছে, English ও বাংলায় যোগ করার ধাপ আর একটি বাটন যা লঞ্চারকে এখন চলছে widget বসাতে বলে।",
        "Aurora Glass পলিশ: মিনি প্লেয়ার বারে গ্লাস আর প্রগ্রেস হেয়ারলাইন, এখন চলছে স্ক্রিনে ৩D সাইড-লুক বল আর কারাওকে লিরিক সেন্টার, আর সেটিংসে গ্রুপ করা গ্লাস কার্ড আগের মতোই।",
        "একটি WidgetsCore.kt-এ সব widget নিয়ম (সাইজ থেকে লেআউট, রিসাইজ, শতাংশ ও সময়, পরের গান, ক্যাশ কী, আপডেট বিরতি, কন্ট্রোল থেকে অ্যাকশন) আর চারটি widget-এর এক রেন্ডারার।",
        "সংস্করণ 7.3.0 (versionCode 30)। একই প্যাকেজ com.masud.musicplayer, একই ফিক্সড কী, খালি dependencies-সহ framework-only Kotlin, build.sh অপরিবর্তিত। Test100 widget পরীক্ষা যোগ করে, আগের সব পরীক্ষা পাস থাকে।"
    )

    fun numberedText(): String = points.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
    fun numberedTextBn(): String = pointsBn.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
}
