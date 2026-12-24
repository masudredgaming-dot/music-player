package com.masud.musicplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One download job shown in the download screen and kept in history. */
data class DlTask(
    val id: String,
    val url: String,
    val quality: AudioQuality,
    val site: Site,
    var title: String,
    var artist: String = "",
    var status: String = QUEUED,
    var bytes: Long = 0L,
    var total: Long = 0L,
    var speedBps: Long = 0L,
    var error: String? = null,
    var stage: String = "",
    var filePath: String? = null,
    var songId: Long = -1L,
    var mime: String = "",
    var ext: String = "",
    var note: String = "",
    var createdAt: Long = System.currentTimeMillis(),
    var finishedAt: Long = 0L
) {
    val isActive: Boolean get() = status == QUEUED || status == RESOLVING || status == DOWNLOADING
    val percent: Int
        get() = when {
            status == DONE -> 100
            total > 0 -> ((bytes * 100L) / total).toInt().coerceIn(0, 100)
            else -> 0
        }

    companion object {
        const val QUEUED = "QUEUED"
        const val RESOLVING = "RESOLVING"
        const val DOWNLOADING = "DOWNLOADING"
        const val DONE = "DONE"
        const val FAILED = "FAILED"
        const val CANCELED = "CANCELED"
        const val PAUSED = "PAUSED"
    }
}

/** Persists the download history as JSON in private preferences (no permission needed). */
object DownloadStore {
    private const val PREFS = "download_history_v19"
    private const val KEY = "tasks"
    private const val MAX_ENTRIES = 80

    fun load(context: Context): List<DlTask> {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<DlTask>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val q = try {
                    AudioQuality.valueOf(o.optString("quality", AudioQuality.BEST.name))
                } catch (_: Exception) {
                    AudioQuality.BEST
                }
                val site = try {
                    Site.valueOf(o.optString("site", Site.UNKNOWN.name))
                } catch (_: Exception) {
                    Site.UNKNOWN
                }
                out.add(
                    DlTask(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                        url = o.optString("url"),
                        quality = q,
                        site = site,
                        title = o.optString("title").ifBlank { "Audio download" },
                        artist = o.optString("artist"),
                        status = o.optString("status", DlTask.FAILED),
                        bytes = o.optLong("bytes"),
                        total = o.optLong("total"),
                        error = if (o.has("error") && !o.isNull("error")) o.optString("error") else null,
                        stage = o.optString("stage"),
                        filePath = if (o.has("filePath") && !o.isNull("filePath")) o.optString("filePath") else null,
                        songId = o.optLong("songId", -1L),
                        mime = o.optString("mime"),
                        ext = o.optString("ext"),
                        note = o.optString("note"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        finishedAt = o.optLong("finishedAt")
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, tasks: List<DlTask>) {
        try {
            val arr = JSONArray()
            tasks.take(MAX_ENTRIES).forEach { t ->
                val o = JSONObject()
                    .put("id", t.id)
                    .put("url", t.url)
                    .put("quality", t.quality.name)
                    .put("site", t.site.name)
                    .put("title", t.title)
                    .put("artist", t.artist)
                    .put("status", t.status)
                    .put("bytes", t.bytes)
                    .put("total", t.total)
                    .put("stage", t.stage)
                    .put("songId", t.songId)
                    .put("mime", t.mime)
                    .put("ext", t.ext)
                    .put("note", t.note)
                    .put("createdAt", t.createdAt)
                    .put("finishedAt", t.finishedAt)
                if (t.error != null) o.put("error", t.error)
                if (t.filePath != null) o.put("filePath", t.filePath)
                arr.put(o)
            }
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, arr.toString()).apply()
        } catch (_: Exception) {
            // harmless: optional call, failure is safe to ignore
        }
    }
}
