package com.masud.musicplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Playlist(
    val id: String,
    var name: String,
    val songIds: MutableList<Long>
)

data class TagOverride(
    val title: String?,
    val artist: String?,
    val album: String?,
    val coverPath: String?
)

/** Favorites, unfav (blocked from autoplay), recent, playlists, stats and settings. */
object UserData {
    private const val PREFS = "music_player_user_data"
    private const val PREFS_OPS = "player_opts_v18"
    private const val KEY_FAVORITES = "favorites"
    private const val KEY_UNFAV = "unfav"
    private const val KEY_RECENT = "recent"
    private const val KEY_PLAYLISTS = "playlists"
    private const val KEY_PLAY_COUNTS = "play_counts"
    private const val KEY_HIDDEN_FOLDERS = "hidden_folders"
    private const val KEY_TAG_OVERRIDES = "tag_overrides"
    private const val KEY_SORT = "sort_mode"
    private const val RECENT_LIMIT = 100

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun opsPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_OPS, Context.MODE_PRIVATE)

    private fun parseIds(raw: String?): MutableList<Long> =
        raw.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }.toMutableList()

    private fun joinIds(ids: List<Long>): String = ids.joinToString(",")

    // ---- Favorites ----
    fun favorites(context: Context): List<Long> =
        parseIds(prefs(context).getString(KEY_FAVORITES, null))

    fun isFavorite(context: Context, songId: Long): Boolean = favorites(context).contains(songId)

    fun toggleFavorite(context: Context, songId: Long): Boolean {
        val list = parseIds(prefs(context).getString(KEY_FAVORITES, null))
        val nowFavorite = if (list.contains(songId)) {
            list.remove(songId)
            false
        } else {
            list.add(0, songId)
            true
        }
        prefs(context).edit().putString(KEY_FAVORITES, joinIds(list)).apply()
        return nowFavorite
    }

    // ---- Unfav (blocked from autoplay) ----
    fun unfavIds(context: Context): List<Long> =
        parseIds(prefs(context).getString(KEY_UNFAV, null))

    fun isUnfav(context: Context, songId: Long): Boolean =
        parseIds(prefs(context).getString(KEY_UNFAV, null)).contains(songId)

    /** Returns true when the song is now blocked. */
    fun toggleUnfav(context: Context, songId: Long): Boolean {
        val list = parseIds(prefs(context).getString(KEY_UNFAV, null))
        val nowBlocked = if (list.contains(songId)) {
            list.remove(songId)
            false
        } else {
            list.add(0, songId)
            true
        }
        prefs(context).edit().putString(KEY_UNFAV, joinIds(list)).apply()
        return nowBlocked
    }

    fun removeUnfav(context: Context, songId: Long) {
        val list = parseIds(prefs(context).getString(KEY_UNFAV, null))
        if (list.remove(songId)) {
            prefs(context).edit().putString(KEY_UNFAV, joinIds(list)).apply()
        }
    }

    // ---- Listening stats ----
    fun playCounts(context: Context): Map<Long, Int> {
        val raw = prefs(context).getString(KEY_PLAY_COUNTS, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val out = HashMap<Long, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toLongOrNull() ?: continue
                out[id] = obj.optInt(k, 0)
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun playCount(context: Context, songId: Long): Int =
        playCounts(context)[songId] ?: 0

    fun incrementPlay(context: Context, songId: Long) {
        val map = playCounts(context).toMutableMap()
        map[songId] = (map[songId] ?: 0) + 1
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k.toString(), v) }
        prefs(context).edit().putString(KEY_PLAY_COUNTS, obj.toString()).apply()
    }

    /** v3.0.0: clears all-time play counts (used by Listening Stats → Reset). */
    fun resetPlayCounts(context: Context) {
        prefs(context).edit().remove(KEY_PLAY_COUNTS).apply()
    }

    // ---- Hidden folders ----
    private fun hiddenFoldersRaw(context: Context): MutableSet<String> {
        val raw = prefs(context).getString(KEY_HIDDEN_FOLDERS, null) ?: return mutableSetOf()
        return raw.split('\n').filter { it.isNotBlank() }.toMutableSet()
    }

    fun hiddenFolders(context: Context): Set<String> = hiddenFoldersRaw(context)

    fun isFolderHidden(context: Context, path: String): Boolean =
        hiddenFoldersRaw(context).contains(path)

    fun setFolderHidden(context: Context, path: String, hidden: Boolean) {
        val set = hiddenFoldersRaw(context)
        if (hidden) set.add(path) else set.remove(path)
        prefs(context).edit().putString(KEY_HIDDEN_FOLDERS, set.joinToString("\n")).apply()
    }

    // ---- Library sort ----
    const val SORT_NAME = "name"
    const val SORT_DATE = "date"
    const val SORT_DURATION = "duration"
    const val SORT_ARTIST = "artist"

    fun sortMode(context: Context): String =
        prefs(context).getString(KEY_SORT, SORT_NAME) ?: SORT_NAME

    fun setSortMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_SORT, mode).apply()
    }

    // ---- Tag overrides (title / artist / album / cover) ----
    fun tagOverride(context: Context, songId: Long): TagOverride? {
        val raw = prefs(context).getString(KEY_TAG_OVERRIDES, null) ?: return null
        return try {
            val obj = JSONObject(raw).optJSONObject(songId.toString()) ?: return null
            TagOverride(
                title = obj.optString("title", null),
                artist = obj.optString("artist", null),
                album = obj.optString("album", null),
                coverPath = obj.optString("cover", null)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveTagOverride(context: Context, songId: Long, override: TagOverride) {
        val raw = prefs(context).getString(KEY_TAG_OVERRIDES, null)
        val root = try {
            if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
        } catch (_: Exception) {
            JSONObject()
        }
        val obj = JSONObject()
        override.title?.let { obj.put("title", it) }
        override.artist?.let { obj.put("artist", it) }
        override.album?.let { obj.put("album", it) }
        override.coverPath?.let { obj.put("cover", it) }
        root.put(songId.toString(), obj)
        prefs(context).edit().putString(KEY_TAG_OVERRIDES, root.toString()).apply()
    }

    fun clearTagOverride(context: Context, songId: Long) {
        val raw = prefs(context).getString(KEY_TAG_OVERRIDES, null) ?: return
        try {
            val root = JSONObject(raw)
            root.remove(songId.toString())
            prefs(context).edit().putString(KEY_TAG_OVERRIDES, root.toString()).apply()
        } catch (_: Exception) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    /** Cleans saved tag edits so old underscores and "Unknown artist" are removed. */
    fun cleanTagOverrides(context: Context) {
        val raw = prefs(context).getString(KEY_TAG_OVERRIDES, null) ?: return
        try {
            val root = JSONObject(raw)
            var changed = false
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val out = JSONObject()
                if (obj.has("title")) {
                    val rawTitle = obj.optString("title", "")
                    val (t, a) = FormatPicker.cleanTitle(rawTitle, obj.optString("artist", ""))
                    if (t != rawTitle) changed = true
                    out.put("title", FormatPicker.tidyText(t).ifBlank { "Audio" })
                    if (obj.has("artist") || a.isNotBlank()) out.put("artist", a)
                } else if (obj.has("artist")) {
                    val a = FormatPicker.cleanTitle("", obj.optString("artist", "")).second
                    if (a != obj.optString("artist", "")) changed = true
                    out.put("artist", a)
                }
                if (obj.has("album")) out.put("album", FormatPicker.tidyText(obj.optString("album", "")))
                if (obj.has("cover")) out.put("cover", obj.optString("cover", ""))
                if (out.toString() != obj.toString()) {
                    root.put(key, out)
                    changed = true
                }
            }
            if (changed) prefs(context).edit().putString(KEY_TAG_OVERRIDES, root.toString()).apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    // ---- Recently played ----
    fun recent(context: Context): List<Long> =
        parseIds(prefs(context).getString(KEY_RECENT, null))

    fun addRecent(context: Context, songId: Long) {
        val list = parseIds(prefs(context).getString(KEY_RECENT, null))
        list.remove(songId)
        list.add(0, songId)
        prefs(context).edit().putString(KEY_RECENT, joinIds(list.take(RECENT_LIMIT))).apply()
    }

    // ---- Playlists ----
    fun playlists(context: Context): MutableList<Playlist> {
        val raw = prefs(context).getString(KEY_PLAYLISTS, null) ?: return mutableListOf()
        return try {
            val array = JSONArray(raw)
            MutableList(array.length()) { i ->
                val obj = array.getJSONObject(i)
                val songsJson = obj.getJSONArray("songs")
                Playlist(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    songIds = MutableList(songsJson.length()) { songsJson.getLong(it) }
                )
            }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    private fun savePlaylists(context: Context, playlists: List<Playlist>) {
        val array = JSONArray()
        playlists.forEach { p ->
            array.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("songs", JSONArray(p.songIds))
            )
        }
        prefs(context).edit().putString(KEY_PLAYLISTS, array.toString()).apply()
    }

    fun createPlaylist(context: Context, name: String): Playlist {
        val all = playlists(context)
        val playlist = Playlist(UUID.randomUUID().toString(), name, mutableListOf())
        all.add(playlist)
        savePlaylists(context, all)
        return playlist
    }

    fun updatePlaylist(context: Context, playlist: Playlist) {
        val all = playlists(context)
        val index = all.indexOfFirst { it.id == playlist.id }
        if (index >= 0) {
            all[index] = playlist
            savePlaylists(context, all)
        }
    }

    fun deletePlaylist(context: Context, playlistId: String) {
        val all = playlists(context)
        all.removeAll { it.id == playlistId }
        savePlaylists(context, all)
    }

    /** Returns false when the song is already in the playlist. */
    fun addToPlaylist(context: Context, playlistId: String, songId: Long): Boolean {
        val all = playlists(context)
        val playlist = all.find { it.id == playlistId } ?: return false
        if (playlist.songIds.contains(songId)) return false
        playlist.songIds.add(songId)
        savePlaylists(context, all)
        return true
    }

    // ---- Playback option switches ----
    fun optBool(context: Context, key: String, default: Boolean): Boolean =
        try {
            opsPrefs(context).getBoolean(key, default)
        } catch (_: Exception) {
            default
        }

    fun setOptBool(context: Context, key: String, value: Boolean) {
        opsPrefs(context).edit().putBoolean(key, value).apply()
        if (key == OPT_LOW_POWER) lowPowerFlag = value
    }

    const val OPT_CROSSFADE = "crossfade"
    const val OPT_GAPLESS = "gapless"
    const val OPT_DYNAMIC_ACCENT = "dynamic_accent"
    const val OPT_SLEEP_FADE = "sleep_fade"
    const val OPT_RING_MOTION = "ring_motion"
    const val OPT_AUTO_RESET_SOUND = "auto_reset_sound"
    const val OPT_LOW_POWER = "low_power"
    const val OPT_HAPTICS = "haptics"
    const val OPT_ANIMATIONS = "animations"
    const val OPT_RESUME = "resume_long_tracks"
    const val OPT_AUTO_DJ = "auto_dj"
    const val OPT_COLOR_CYCLE = "color_cycle"
    const val OPT_CYCLE_PERIOD = "cycle_period"
    const val OPT_DL_CONSENT = "download_consent"

    /** Cached Low power flag for drawables that have no Context. */
    @Volatile var lowPowerFlag: Boolean = false

    /** Cached Animations switch for motion code that has no Context. */
    @Volatile var animationsFlag: Boolean = true

    fun lowPower(context: Context): Boolean = optBool(context, OPT_LOW_POWER, false)

    fun haptics(context: Context): Boolean = optBool(context, OPT_HAPTICS, true)

    /** v3.0.0 Animations switch. Off = everything static, still looks good. */
    fun animations(context: Context): Boolean = optBool(context, OPT_ANIMATIONS, true)

    /** True when heavy motion and glow effects must stay still (Low power or Animations off). */
    fun effectsOff(context: Context): Boolean = lowPower(context) || !animations(context)

    fun resumeLongTracks(context: Context): Boolean = optBool(context, OPT_RESUME, true)

    /** v4.0.0 Auto DJ: keep playing similar songs when the queue ends. Off until you turn it on. */
    fun autoDj(context: Context): Boolean = optBool(context, OPT_AUTO_DJ, false)

    /** v5.0.0 Colour cycle: "off", "album" or "cycle" (Cycle 360). Default Cycle 360. */
    fun colorCycleMode(context: Context): String = try {
        CycleMath.normalizeMode(opsPrefs(context).getString(OPT_COLOR_CYCLE, CycleMath.MODE_CYCLE))
    } catch (_: Exception) {
        CycleMath.MODE_CYCLE
    }

    fun setColorCycleMode(context: Context, mode: String) {
        opsPrefs(context).edit().putString(OPT_COLOR_CYCLE, CycleMath.normalizeMode(mode)).apply()
    }

    /** v5.0.0 cycle period in seconds: 30, 60 or 120. Default 60. */
    fun cyclePeriodSec(context: Context): Int = try {
        CycleMath.normalizePeriod(opsPrefs(context).getInt(OPT_CYCLE_PERIOD, CycleMath.PERIOD_DEFAULT_S))
    } catch (_: Exception) {
        CycleMath.PERIOD_DEFAULT_S
    }

    fun setCyclePeriodSec(context: Context, seconds: Int) {
        opsPrefs(context).edit().putInt(OPT_CYCLE_PERIOD, CycleMath.normalizePeriod(seconds)).apply()
    }

    /** v5.0.0 downloader first-run consent (stored as a setting). */
    fun downloadConsent(context: Context): Boolean = optBool(context, OPT_DL_CONSENT, false)

    fun setDownloadConsent(context: Context, accepted: Boolean) {
        opsPrefs(context).edit().putBoolean(OPT_DL_CONSENT, accepted).apply()
    }

    @Volatile var effectsOffFlag: Boolean = false

    /** Resyncs cached flags after a restore or app start. */
    fun refreshEffects(context: Context) {
        lowPowerFlag = lowPower(context)
        animationsFlag = animations(context)
        effectsOffFlag = lowPowerFlag || !animationsFlag
    }

    // ---- v3.0.0 resume memory for long tracks (10 minutes and up) ----
    private fun resumeMap(context: Context): MutableMap<Long, Long> {
        val out = HashMap<Long, Long>()
        try {
            val raw = opsPrefs(context).getString("resume_positions", null) ?: return out
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                k.toLongOrNull()?.let { out[it] = obj.optLong(k, 0L) }
            }
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        return out
    }

    fun resumePosition(context: Context, songId: Long): Long = resumeMap(context)[songId] ?: -1L

    fun saveResumePosition(context: Context, songId: Long, positionMs: Long) {
        try {
            val map = resumeMap(context)
            if (positionMs <= 0L) map.remove(songId) else map[songId] = positionMs
            // Keep the map small: only the 40 most recent tracks are remembered.
            val trimmed = if (map.size > 40) {
                map.entries.sortedByDescending { it.value }.take(40).associate { it.key to it.value }.toMutableMap()
            } else map
            val obj = JSONObject()
            trimmed.forEach { (k, v) -> obj.put(k.toString(), v) }
            opsPrefs(context).edit().putString("resume_positions", obj.toString()).apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    fun clearResumePosition(context: Context, songId: Long) {
        saveResumePosition(context, songId, 0L)
    }

    // ---- v3.0.0 downloads folder ----
    const val DEFAULT_DOWNLOAD_FOLDER = "Music/Music+"

    /** Folder name for new downloads, for example "Music+" or "Music/Music+". */
    fun downloadsFolder(context: Context): String {
        val raw = try {
            opsPrefs(context).getString("downloads_folder", DEFAULT_DOWNLOAD_FOLDER) ?: DEFAULT_DOWNLOAD_FOLDER
        } catch (_: Throwable) {
            DEFAULT_DOWNLOAD_FOLDER
        }
        val clean = sanitizeFolder(raw)
        // v6.0.0: a bare "Music+" at the storage root is refused by Android 10+ scoped storage.
        // Move it under Music/ so the same name works on every Android version.
        return if (clean == "Music+") "Music/Music+" else clean
    }

    /** v6.0.0: user-chosen SAF folder (tree document uri), empty when not set. */
    fun downloadsTree(context: Context): String {
        return try {
            opsPrefs(context).getString("downloads_tree", "") ?: ""
        } catch (_: Throwable) {
            ""
        }
    }

    fun setDownloadsTree(context: Context, uri: String) {
        try {
            opsPrefs(context).edit().putString("downloads_tree", uri).apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    fun setDownloadsFolder(context: Context, folder: String) {
        opsPrefs(context).edit().putString("downloads_folder", sanitizeFolder(folder)).apply()
    }

    /** Keeps a safe relative folder: no leading/trailing slash, no empty parts, no "..". */
    fun sanitizeFolder(raw: String): String {
        val parts = raw.trim().replace('\\', '/').split('/')
            .map { it.trim().replace(Regex("[\\\\:*?\"<>|\\p{Cntrl}]"), "_") }
            .filter { it.isNotEmpty() && it != "." && it != ".." && !it.startsWith("..") }
        val out = parts.joinToString("/")
        return out.ifBlank { DEFAULT_DOWNLOAD_FOLDER }.take(80)
    }

    // ---- v3.0.0 one-time What's new card on Home ----
    fun whatsNewSeen(context: Context): String =
        try {
            opsPrefs(context).getString("whats_new_seen", "") ?: ""
        } catch (_: Throwable) {
            ""
        }

    fun markWhatsNewSeen(context: Context, version: String) {
        try {
            opsPrefs(context).edit().putString("whats_new_seen", version).apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    /** Resyncs the cached Low power flag after a backup restore or app start. */
    fun refreshLowPower(context: Context) {
        refreshEffects(context)
    }

    // ---- Update banner "Skip this version" memory ----
    fun skippedUpdate(context: Context): String = try {
        opsPrefs(context).getString("update_skipped_version", "") ?: ""
    } catch (_: Exception) {
        ""
    }

    fun skipUpdate(context: Context, version: String) {
        try {
            opsPrefs(context).edit().putString("update_skipped_version", version).apply()
        } catch (_: Exception) {
            // harmless: optional call, failure is safe to ignore
        }
    }
}
