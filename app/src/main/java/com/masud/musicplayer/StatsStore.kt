package com.masud.musicplayer

import android.content.Context
import org.json.JSONObject

/**
 * Local listening statistics for the v3.0.0 Listening Stats screen.
 * Stored in one SharedPreferences JSON string. All maths lives in [StatsMath].
 */
object StatsStore {
    private const val PREFS = "listening_stats_v3"
    private const val KEY_SNAPSHOT = "snapshot"
    private const val KEY_HISTORY = "history"

    private var app: Context? = null
    private var historyList: ArrayList<HistoryMath.Entry>? = null
    private var snap: StatsMath.Snapshot = StatsMath.Snapshot()
    private var loaded = false
    private var bufferMs = 0L
    private var lastFlushAt = 0L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            app = context.applicationContext
            snap = try {
                val raw = prefs(context).getString(KEY_SNAPSHOT, null)
                if (raw.isNullOrBlank()) StatsMath.Snapshot() else decode(raw)
            } catch (_: Throwable) {
                StatsMath.Snapshot()
            }
            loaded = true
        }
    }

    fun snapshot(context: Context): StatsMath.Snapshot {
        init(context)
        return snap
    }

    /** Adds listening time. Writes are batched so a song does not hit storage every second. */
    fun addListening(context: Context, deltaMs: Long) {
        if (deltaMs <= 0L) return
        init(context)
        bufferMs += deltaMs
        val now = System.currentTimeMillis()
        if (bufferMs >= 5000L || now - lastFlushAt >= 6000L) flush(context)
    }

    fun flush(context: Context) {
        init(context)
        if (bufferMs <= 0L) return
        val add = bufferMs
        bufferMs = 0L
        lastFlushAt = System.currentTimeMillis()
        snap = StatsMath.addListening(snap, System.currentTimeMillis(), add)
        save(context)
    }

    fun recordPlay(context: Context, songId: Long) {
        init(context)
        snap = StatsMath.addPlay(snap, songId)
        save(context)
        // v4.0.0 recent plays: newest first, capped at HistoryMath.MAX.
        val now = System.currentTimeMillis()
        val next = HistoryMath.add(history(context), songId, now)
        historyList = ArrayList(next)
        saveHistory(context)
    }

    /** v4.0.0 recent plays, newest first. */
    fun history(context: Context): List<HistoryMath.Entry> {
        init(context)
        val cached = historyList
        if (cached != null) return cached
        val loaded = ArrayList<HistoryMath.Entry>()
        try {
            val raw = prefs(context).getString(KEY_HISTORY, null)
            if (!raw.isNullOrBlank()) {
                val arr = org.json.JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optLong("id", -1L)
                    val at = o.optLong("at", 0L)
                    if (id >= 0L && at > 0L) loaded.add(HistoryMath.Entry(id, at))
                }
            }
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        historyList = loaded
        return loaded
    }

    private fun saveHistory(context: Context) {
        try {
            val arr = org.json.JSONArray()
            historyList?.forEach { e -> arr.put(JSONObject().put("id", e.songId).put("at", e.atMs)) }
            prefs(context).edit().putString(KEY_HISTORY, arr.toString()).apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    fun reset(context: Context) {
        init(context)
        bufferMs = 0L
        snap = StatsMath.Snapshot()
        save(context)
        historyList = ArrayList()
        saveHistory(context)
    }

    private fun save(context: Context) {
        try {
            prefs(context).edit().putString(KEY_SNAPSHOT, encode(snap)).apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun encode(s: StatsMath.Snapshot): String {
        val days = JSONObject()
        s.days.forEach { (k, v) -> days.put(k.toString(), v) }
        val songs = JSONObject()
        s.songPlays.forEach { (k, v) -> songs.put(k.toString(), v) }
        return JSONObject()
            .put("totalMs", s.totalMs)
            .put("plays", s.plays)
            .put("days", days)
            .put("songs", songs)
            .toString()
    }

    private fun decode(raw: String): StatsMath.Snapshot {
        val o = JSONObject(raw)
        val days = LinkedHashMap<Long, Long>()
        o.optJSONObject("days")?.let { d ->
            val keys = d.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                k.toLongOrNull()?.let { days[it] = d.optLong(k, 0L) }
            }
        }
        val songs = LinkedHashMap<Long, Int>()
        o.optJSONObject("songs")?.let { s ->
            val keys = s.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                k.toLongOrNull()?.let { songs[it] = s.optInt(k, 0) }
            }
        }
        return StatsMath.Snapshot(
            totalMs = o.optLong("totalMs", 0L),
            plays = o.optInt("plays", 0),
            days = days,
            songPlays = songs
        )
    }
}
