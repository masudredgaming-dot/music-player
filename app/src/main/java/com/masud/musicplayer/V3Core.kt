package com.masud.musicplayer

/**
 * Pure logic for the v3.0.0 features. No Android imports, so every rule here is covered
 * by the JVM self-tests (work23/jvm/Test30.kt).
 */
object ResumeMath {
    /** Tracks at or above this length (10 minutes) keep a resume point. */
    const val LONG_TRACK_MS = 10 * 60 * 1000L
    const val MIN_RESUME_MS = 15_000L
    const val END_MARGIN_MS = 20_000L

    fun isLongTrack(durationMs: Long): Boolean = durationMs >= LONG_TRACK_MS

    /** True when the saved position is worth resuming. */
    fun shouldResume(durationMs: Long, positionMs: Long): Boolean =
        isLongTrack(durationMs) && positionMs >= MIN_RESUME_MS && positionMs <= durationMs - END_MARGIN_MS

    /** Position to seek to on load: the saved spot when valid, otherwise 0. */
    fun resumePosition(durationMs: Long, savedMs: Long): Long =
        if (shouldResume(durationMs, savedMs)) savedMs.coerceIn(0L, durationMs) else 0L

    /** Position to remember. Near the start or end nothing is stored. */
    fun positionToSave(durationMs: Long, positionMs: Long): Long =
        if (shouldResume(durationMs, positionMs)) positionMs else -1L
}

object AbRepeatMath {
    data class Range(val aMs: Long = -1L, val bMs: Long = -1L) {
        val hasA: Boolean get() = aMs >= 0L
        val isActive: Boolean get() = aMs >= 0L && bMs > aMs
        val label: String
            get() = when {
                isActive -> "A-B ${clock(aMs)} – ${clock(bMs)}"
                hasA -> "A set • tap again for B"
                else -> "A-B off"
            }
    }

    const val MIN_GAP_MS = 1000L

    fun clock(ms: Long): String {
        val total = (ms / 1000L).coerceAtLeast(0L)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "$h:${pad(m)}:${pad(s)}" else "${m}:${pad(s)}"
    }

    private fun pad(v: Long): String = if (v < 10) "0$v" else "$v"

    /** Sets point A at [positionMs]. Returns the same range when the point is not usable. */
    fun setA(current: Range, positionMs: Long, durationMs: Long): Range {
        if (durationMs <= MIN_GAP_MS) return current
        val pos = positionMs.coerceIn(0L, durationMs - MIN_GAP_MS)
        return Range(pos, -1L)
    }

    /** Sets point B. B must be at least one second after A and inside the track. */
    fun setB(current: Range, positionMs: Long, durationMs: Long): Range {
        if (!current.hasA || durationMs <= MIN_GAP_MS) return current
        val pos = positionMs.coerceIn(0L, durationMs)
        if (pos < current.aMs + MIN_GAP_MS) return current
        return Range(current.aMs, pos)
    }

    /** One tap cycle: off -> A -> B (active) -> off. Returns the new range and a message. */
    fun cycle(current: Range, positionMs: Long, durationMs: Long): Pair<Range, String> = when {
        current.isActive -> Range() to "A-B repeat cleared"
        current.hasA -> {
            val next = setB(current, positionMs, durationMs)
            if (next.isActive) next to "A-B repeat: looping ${clock(next.aMs)} to ${clock(next.bMs)}"
            else current to "Move past A (by at least 1 second) to set B"
        }
        else -> {
            val next = setA(current, positionMs, durationMs)
            if (next.hasA) next to "A set at ${clock(next.aMs)} • tap A-B again for B"
            else current to "Track is too short for A-B repeat"
        }
    }

    /** True when playback passed B and must jump back to A. */
    fun shouldLoop(range: Range, positionMs: Long): Boolean =
        range.isActive && positionMs >= range.bMs

    /** A and B as a 0..1 fraction of the track, for the progress bar markers. */
    fun fractions(range: Range, durationMs: Long): Pair<Float, Float>? {
        if (!range.isActive || durationMs <= 0L) return null
        val a = (range.aMs.toFloat() / durationMs).coerceIn(0f, 1f)
        val b = (range.bMs.toFloat() / durationMs).coerceIn(0f, 1f)
        return a to b
    }
}

object SleepTimerMath {
    const val MODE_OFF = 0
    const val MODE_TIME = 1
    const val MODE_END_OF_SONG = 2
    const val MODE_END_OF_QUEUE = 3

    val presets: IntArray = intArrayOf(10, 15, 30, 45, 60, 90)

    /** Fade time before the timer stops music. No fade when the option is off. */
    fun fadeMs(totalMs: Long, fadeOn: Boolean, capMs: Long = 8000L, minDivisorMs: Long = 3000L): Long {
        if (!fadeOn || totalMs <= 0L) return 0L
        return minOf(capMs, totalMs, totalMs / 3 + minDivisorMs / 3).coerceAtLeast(0L).let {
            if (totalMs < minDivisorMs) totalMs / 3 else minOf(capMs, totalMs / 3 + 1000L).coerceAtLeast(1000L).coerceAtMost(totalMs)
        }
    }

    fun delayBeforeFade(totalMs: Long, fadeMs: Long): Long = (totalMs - fadeMs).coerceAtLeast(0L)

    fun shouldStopAtSongEnd(mode: Int): Boolean = mode == MODE_END_OF_SONG

    /** At the end of the queue: true when there is no next song in the play order. */
    fun shouldStopAtQueueEnd(mode: Int, hasNextSong: Boolean): Boolean =
        mode == MODE_END_OF_QUEUE && !hasNextSong

    fun formatRemaining(ms: Long): String {
        val sec = ((ms.coerceAtLeast(0L)) + 999L) / 1000L
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun label(mode: Int, remainingMs: Long): String = when (mode) {
        MODE_TIME -> "Sleep in ${formatRemaining(remainingMs)}"
        MODE_END_OF_SONG -> "Sleep: end of this song"
        MODE_END_OF_QUEUE -> "Sleep: end of queue"
        else -> ""
    }

    fun modeForMinutes(minutes: Int): Int = if (minutes > 0) MODE_TIME else MODE_OFF
}

object QueueMath {
    /** Total length of the songs still to play (not counting the current song's first part). */
    fun remainingMs(durations: List<Long>, currentIndex: Int, playOrderRemainingMs: Long = 0L): Long {
        if (durations.isEmpty()) return 0L
        val from = (currentIndex + 1).coerceIn(0, durations.size)
        var out = playOrderRemainingMs.coerceAtLeast(0L)
        for (i in from until durations.size) out += durations[i].coerceAtLeast(0L)
        return out
    }

    /** Queue indexes that come after the current song (the upcoming list). */
    fun upcomingIndices(size: Int, currentIndex: Int): List<Int> {
        if (size <= 0) return emptyList()
        val cur = currentIndex.coerceIn(-1, size - 1)
        return (0 until size).filter { it != cur }
    }

    /** Splits pasted text into unique http(s) links, one per line or space. */
    fun parseBatchLinks(text: String): List<String> {
        val out = LinkedHashSet<String>()
        val tokens = text.split(Regex("[\\s,;]+"))
        for (raw in tokens) {
            val t = raw.trim().trim('"', '\'', '<', '>', ')', ']', '.')
            if (t.length < 8) continue
            if (!t.startsWith("http://", true) && !t.startsWith("https://", true)) continue
            out.add(t)
        }
        return out.toList()
    }
}

object StatsMath {
    const val DAY_MS = 86_400_000L
    const val KEEP_DAYS = 45

    data class Snapshot(
        val totalMs: Long = 0L,
        val plays: Int = 0,
        val days: Map<Long, Long> = emptyMap(),
        val songPlays: Map<Long, Int> = emptyMap()
    )

    fun dayKey(epochMs: Long): Long = Math.floorDiv(epochMs, DAY_MS)

    fun addListening(snap: Snapshot, epochMs: Long, deltaMs: Long): Snapshot {
        if (deltaMs <= 0L) return snap
        val today = dayKey(epochMs)
        val days = LinkedHashMap<Long, Long>()
        days.putAll(snap.days)
        days[today] = (days[today] ?: 0L) + deltaMs
        val cutoff = today - KEEP_DAYS
        val trimmed = LinkedHashMap<Long, Long>()
        days.forEach { (k, v) -> if (k >= cutoff) trimmed[k] = v }
        return snap.copy(totalMs = snap.totalMs + deltaMs, days = trimmed)
    }

    fun addPlay(snap: Snapshot, songId: Long): Snapshot {
        val plays = LinkedHashMap<Long, Int>()
        plays.putAll(snap.songPlays)
        plays[songId] = (plays[songId] ?: 0) + 1
        return snap.copy(plays = snap.plays + 1, songPlays = plays)
    }

    /** Oldest to newest, exactly [n] entries, missing days as 0. */
    fun lastNDays(days: Map<Long, Long>, todayKey: Long, n: Int): List<Pair<Long, Long>> {
        if (n <= 0) return emptyList()
        return (n - 1 downTo 0).map { back ->
            val k = todayKey - back
            k to (days[k] ?: 0L)
        }
    }

    fun sumLastDays(days: Map<Long, Long>, todayKey: Long, n: Int): Long =
        lastNDays(days, todayKey, n).sumOf { it.second }

    /** Short human duration: "2h 14m", "14m", "45s", "0m". */
    fun formatListening(ms: Long): String {
        val totalSec = ms.coerceAtLeast(0L) / 1000L
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            m > 0 -> "${m}m"
            s > 0 -> "${s}s"
            else -> "0m"
        }
    }

    /** Top [n] ids by count, highest first, ties broken by smaller id (stable). */
    fun topN(counts: Map<Long, Int>, n: Int): List<Pair<Long, Int>> =
        counts.entries.filter { it.value > 0 }
            .sortedWith(compareByDescending<Map.Entry<Long, Int>> { it.value }.thenBy { it.key })
            .take(n.coerceAtLeast(0))
            .map { it.key to it.value }

    /** Bar heights 0..1 for a list of daily values. */
    fun barFractions(values: List<Long>): List<Float> {
        val max = values.maxOrNull() ?: 0L
        if (max <= 0L) return values.map { 0f }
        return values.map { (it.toFloat() / max.toFloat()).coerceIn(0.02f, 1f) }
    }

    fun dayLetter(dayKey: Long): String =
        try {
            val d = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
            d.timeInMillis = dayKey * DAY_MS
            when (d.get(java.util.Calendar.DAY_OF_WEEK)) {
                java.util.Calendar.SUNDAY -> "S"
                java.util.Calendar.MONDAY -> "M"
                java.util.Calendar.TUESDAY -> "T"
                java.util.Calendar.WEDNESDAY -> "W"
                java.util.Calendar.THURSDAY -> "T"
                java.util.Calendar.FRIDAY -> "F"
                else -> "S"
            }
        } catch (_: Throwable) {
            "·"
        }
}

/** Numbered simple-English notes shown in the one-time "নতুন কী" (What's new) card and About. */
object WhatsNew30 {
    const val VERSION = "3.0.0"

    val notes: List<String> = listOf(
        "New modern app icon: a glowing music note inside a pink-purple-blue-gold ring on a deep dark tile. It also matches the opening splash mark.",
        "New Listening Stats screen: total listening time, songs played, top 5 artists, albums and songs, a 7-day bar chart and a 30-day total. Data stays on your phone. You can reset it.",
        "Resume memory for long tracks (10 minutes or more): a mix or podcast starts again where you stopped. Turn it off in Settings. 'Start from beginning' is in the song menu.",
        "A-B repeat: tap A-B on Now Playing to set point A, then B. The song loops between them. Tap again to clear. Normal seek and next track still work.",
        "App shortcuts on long-press of the launcher icon: Play All, Shuffle All, Favorites, Downloads and Search.",
        "Global search: one box finds songs, albums, artists, playlists and folders, with grouped results and a recent-search list.",
        "Play next and Add to queue on every song menu, plus Library multi-select queue actions. The queue now shows remaining time and can be saved as a playlist.",
        "Batch downloads: paste or share several links at once. They join the queue in order, each with its own progress, cancel and retry.",
        "Sleep timer upgrades: 10, 15, 30, 45, 60 or 90 minutes, End of current song, End of queue, fade out and a small timer chip on Now Playing.",
        "8 colourful theme presets (4 new: Galaxy Violet, Forest Mint, Candy Rose, Golden Amber) and a new Animations switch. When it is off, everything stays still and still looks good.",
        "New Downloads folder setting: keep Music+ or choose or rename another folder for new downloads.",
        "This new 'নতুন কী' card on Home shows these notes once after an update.",
        "Bug and error sweep: smoother player state, fresh lock-screen progress, safer Android 13/14 notifications, better handling of failed downloads, and many small fixes. All old features still work."
    )

    fun numberedText(): String = notes.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
}
