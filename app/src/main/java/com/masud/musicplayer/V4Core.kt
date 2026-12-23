package com.masud.musicplayer

/**
 * Pure v4.0.0 logic. This file has no Android imports, so every rule here is covered by
 * the JVM tests in jvm-tests/Test40.kt.
 */
object AutoDjMath {

    const val DEFAULT_BATCH = 6

    /** Minimal view of a song that Auto DJ needs. */
    data class Track(
        val id: Long,
        val artist: String,
        val album: String,
        val blocked: Boolean = false
    )

    fun normalize(text: String): String =
        text.trim().lowercase().replace(Regex("\\s+"), " ")

    /**
     * Picks the next songs when the queue ends (Auto DJ / "Play similar"):
     *  1. more songs by the same artist,
     *  2. songs from the same album,
     *  3. favorites that are not queued yet,
     *  4. any other song.
     * Blocked (Unfav) songs are never picked. A song already in [avoid] (the queue or the
     * current song) or already picked is never picked twice.
     */
    fun nextBatch(
        current: Track?,
        all: List<Track>,
        avoid: Set<Long>,
        favoriteIds: Set<Long> = emptySet(),
        limit: Int = DEFAULT_BATCH
    ): List<Long> {
        if (limit <= 0 || all.isEmpty()) return emptyList()
        val out = ArrayList<Long>()
        fun add(candidates: List<Track>) {
            for (t in candidates) {
                if (out.size >= limit) return
                if (t.blocked || t.id in avoid || t.id in out) continue
                out.add(t.id)
            }
        }
        if (current != null) {
            val artist = normalize(current.artist)
            val album = normalize(current.album)
            if (artist.isNotEmpty()) add(all.filter { normalize(it.artist) == artist })
            if (album.isNotEmpty()) add(all.filter { normalize(it.album) == album })
        }
        add(all.filter { it.id in favoriteIds })
        add(all)
        return out
    }

    /** True when playback should keep going with Auto DJ instead of stopping. */
    fun shouldExtend(autoDjOn: Boolean, repeatOne: Boolean, hasCurrent: Boolean): Boolean =
        autoDjOn && !repeatOne && hasCurrent
}

/** Recent-play history for the v4.0.0 "Recent plays" list in Listening Stats. */
object HistoryMath {

    const val MAX = 60

    data class Entry(val songId: Long, val atMs: Long)

    /** Adds a new play at the top and keeps at most [max] entries. */
    fun add(existing: List<Entry>, songId: Long, atMs: Long, max: Int = MAX): List<Entry> {
        if (max <= 0) return emptyList()
        val out = ArrayList<Entry>(minOf(existing.size + 1, max))
        out.add(Entry(songId, atMs))
        for (e in existing) {
            if (out.size >= max) break
            out.add(e)
        }
        return out
    }

    /** "just now", "12 min ago", "3 hr ago", "2 days ago". Never negative. */
    fun relativeLabel(atMs: Long, nowMs: Long): String {
        val diff = (nowMs - atMs).coerceAtLeast(0L)
        val min = diff / 60_000L
        return when {
            min < 1L -> "just now"
            min < 60L -> "$min min ago"
            min < 1440L -> "${min / 60L} hr ago"
            min < 2880L -> "yesterday"
            else -> "${min / 1440L} days ago"
        }
    }

    /** Newest time first, capped at [limit] entries, for display. */
    fun latest(entries: List<Entry>, limit: Int = 15): List<Entry> =
        entries.sortedByDescending { it.atMs }.take(limit.coerceAtLeast(0))
}

/** Small pure helpers for the storage / cache row. */
object StorageMath {

    fun formatBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L)
        if (b < 1024L) return "$b B"
        val kb = b / 1024.0
        if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(java.util.Locale.US, "%.1f MB", mb)
        return String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
    }
}

/** The v4.0.0 notes shown on the one-time "What's new" card on Home. */
object WhatsNew40 {
    const val VERSION = "4.0.0"

    val points: List<String> = listOf(
        "Guide crash fixed: the Feature Guide now opens normally on every phone. Earlier it closed the app as soon as you tapped it.",
        "Auto DJ: when the queue ends, the app now adds more songs by the same artist, then the same album, then your favorites. Turn it on in Settings. \"Play similar (Auto DJ)\" is in every song menu.",
        "Recent plays: Listening Stats now lists your last plays with the time (just now, 12 min ago, and so on).",
        "Notification action: favorite or unfavorite the playing song from the notification, without opening the app.",
        "New Home search bar: one tap opens Global Search. Home also greets you for the time of day (morning, afternoon, evening, night).",
        "New Cache row in Settings: see the cache size and clear artwork previews and temp files in one tap. Your songs, downloads and favorites are not touched.",
        "4 new theme presets (12 in total): Royal Crimson, Rose Gold, Cyber Lime and Electric Cobalt, each with its own dark and light colours.",
        "New premium backdrop: soft glowing stars and a slow light sheen over the aurora ribbons. Everything stays still when Animations or Low power is off.",
        "More motion: the Listening Stats chart grows in, cards rise in, and Now Playing has a new gesture. Swipe up on the record to open the queue.",
        "Settings \"নতুন (v4.0.0)\" section: Auto DJ switch and Cache cleaner.",
        "Version 4.0.0 (versionCode 24). All v3.0.0 and older features still work, and the APK is signed with the same fixed debug key as before."
    )

    fun numberedText(): String = points.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
}
