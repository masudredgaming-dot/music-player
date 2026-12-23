package com.masud.musicplayer

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** A row in Albums / Artists / Folders / Playlists lists. */
data class Group(
    val key: String,
    val title: String,
    val subtitle: String,
    val songIds: List<Long>,
    val artwork: Uri?,
    val playlistId: String? = null
)

data class DuplicateGroup(val title: String, val artist: String, val songs: List<Song>)

/**
 * In-memory music library.
 *
 *  - the MediaStore scan always runs on one background worker, never on the UI thread;
 *  - hidden folders and tag edits are applied right after the scan;
 *  - grouped lists are cached until the library changes;
 *  - a MediaStore observer rescans with a short debounce when new files appear.
 */
object LibraryRepository {

    private const val STALE_AFTER_MS = 90_000L

    @Volatile
    var songs: List<Song> = emptyList()
        private set

    @Volatile
    var isLoading: Boolean = false
        private set

    @Volatile
    var version: Int = 0
        private set

    @Volatile
    private var byId: Map<Long, Song> = emptyMap()

    @Volatile
    private var lastScanAt: Long = 0L

    private var cachedAlbumGroups: List<Group>? = null
    private var cachedArtistGroups: List<Group>? = null
    private var cachedFolderGroups: List<Group>? = null

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    private var watcherRegistered = false
    private var observer: ContentObserver? = null
    private val rescanRunnable = Runnable {
        appContextRef?.let { refresh(it) }
    }
    private var appContextRef: Context? = null

    fun addListener(listener: () -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    /** Starts watching MediaStore so new audio files rescan automatically. */
    fun startWatching(context: Context) {
        val app = context.applicationContext
        appContextRef = app
        if (watcherRegistered) return
        try {
            val obs = object : ContentObserver(main) {
                override fun onChange(selfChange: Boolean) {
                    onChange(selfChange, null)
                }

                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    // Debounce: many provider events arrive during a file copy.
                    main.removeCallbacks(rescanRunnable)
                    main.postDelayed(rescanRunnable, 1500L)
                }
            }
            app.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, obs
            )
            observer = obs
            watcherRegistered = true
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    /** Full scan. Safe to call repeatedly: a running scan is not started twice. */
    fun refresh(context: Context) {
        if (isLoading) return
        isLoading = true
        val app = context.applicationContext
        appContextRef = app
        worker.execute {
            val result = try {
                try { UserData.cleanTagOverrides(app) } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                val raw = queryAudio(app)
                applyOverridesAndHidden(app, raw).map { cleanSong(it) }
            } catch (_: OutOfMemoryError) {
                emptyList()
            } catch (_: Exception) {
                emptyList()
            }
            byId = result.associateBy { it.id }
            songs = result
            cachedAlbumGroups = null
            cachedArtistGroups = null
            cachedFolderGroups = null
            version++
            lastScanAt = SystemClock.elapsedRealtime()
            isLoading = false
            main.post { listeners.forEach { it() } }
        }
    }

    private fun applyOverridesAndHidden(app: Context, raw: List<Song>): List<Song> {
        val hidden = try {
            UserData.hiddenFolders(app)
        } catch (_: Throwable) {
            emptySet()
        }
        val out = ArrayList<Song>(raw.size)
        for (song in raw) {
            if (song.folderPath in hidden) continue
            val override = try {
                UserData.tagOverride(app, song.id)
            } catch (_: Throwable) {
                null
            }
            if (override == null) {
                out.add(song)
            } else {
                out.add(
                    song.copy(
                        title = override.title?.takeIf { it.isNotBlank() } ?: song.title,
                        artist = override.artist?.takeIf { it.isNotBlank() } ?: song.artist,
                        album = override.album?.takeIf { it.isNotBlank() } ?: song.album,
                        coverOverride = override.coverPath ?: song.coverOverride
                    )
                )
            }
        }
        return out
    }

    /** Cleans title and artist again when a song is read, so stored junk never reaches the UI. */
    private fun cleanSong(s: Song): Song {
        return try {
            val (t, a) = FormatPicker.cleanTitle(s.title, s.artist)
            val al = FormatPicker.tidyText(s.album).let { if (it.isBlank() || isJunkArtist(it)) "Music+" else it }
            if (t == s.title && a == s.artist && al == s.album) s
            else s.copy(title = t, artist = a, album = al)
        } catch (_: Throwable) {
            s
        }
    }

    /** Re-scans only when the data is older than [maxAgeMs]; keeps resumes cheap. */
    fun refreshIfStale(context: Context, maxAgeMs: Long = STALE_AFTER_MS) {
        val age = SystemClock.elapsedRealtime() - lastScanAt
        if (lastScanAt == 0L || age > maxAgeMs) refresh(context)
    }

    fun songById(id: Long): Song? = byId[id]

    fun songsFor(ids: List<Long>): List<Song> {
        if (ids.isEmpty()) return emptyList()
        val map = byId
        return ids.mapNotNull { map[it] }
    }

    fun recentlyAddedIds(limit: Int = 100): List<Long> =
        songs.sortedByDescending { it.dateAdded }.take(limit).map { it.id }

    fun albumGroups(): List<Group> {
        cachedAlbumGroups?.let { return it }
        val groups = songs
            .groupBy { it.albumId }
            .values
            .map { list ->
                val first = list.first()
                Group(
                    key = "album:${first.albumId}",
                    title = first.album,
                    subtitle = "${list.size} songs • ${first.artist}",
                    songIds = list.map { it.id },
                    artwork = first.artworkUri
                )
            }
            .sortedBy { it.title.lowercase() }
        cachedAlbumGroups = groups
        return groups
    }

    fun artistGroups(): List<Group> {
        cachedArtistGroups?.let { return it }
        val groups = songs
            .groupBy { it.artist }
            .map { (artist, list) ->
                Group(
                    key = "artist:$artist",
                    title = artist,
                    subtitle = "${list.size} songs",
                    songIds = list.map { it.id },
                    artwork = list.first().artworkUri
                )
            }
            .sortedBy { it.title.lowercase() }
        cachedArtistGroups = groups
        return groups
    }

    fun folderGroups(): List<Group> {
        cachedFolderGroups?.let { return it }
        val groups = songs
            .groupBy { it.folderPath }
            .map { (path, list) ->
                Group(
                    key = "folder:$path",
                    title = list.first().folderName,
                    subtitle = path,
                    songIds = list.map { it.id },
                    artwork = list.first().artworkUri
                )
            }
            .sortedBy { it.title.lowercase() }
        cachedFolderGroups = groups
        return groups
    }

    /** Sorted copy of a song list for the chosen sort mode. */
    fun applySort(list: List<Song>, mode: String): List<Song> = when (mode) {
        UserData.SORT_DATE -> list.sortedByDescending { it.dateAdded }
        UserData.SORT_DURATION -> list.sortedBy { it.durationMs }
        UserData.SORT_ARTIST -> list.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
        else -> list.sortedBy { it.title.lowercase() }
    }

    /** Groups of likely duplicate files: same title and nearly the same duration. */
    fun duplicateGroups(): List<DuplicateGroup> {
        val groups = songs.groupBy {
            it.title.trim().lowercase() + "|" + (it.durationMs / 1500L)
        }
        return groups.values
            .filter { it.size > 1 }
            .map { DuplicateGroup(it.first().title, it.first().artist, it) }
            .sortedByDescending { it.songs.size }
    }

    private fun queryAudio(context: Context): List<Song> {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED
        )
        val selection = if (Build.VERSION.SDK_INT >= 29) {
            "${MediaStore.Audio.Media.DURATION} > 0 AND ${MediaStore.Audio.Media.IS_PENDING} = 0"
        } else {
            "${MediaStore.Audio.Media.DURATION} > 0"
        }
        val sort = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        // LinkedHashMap keyed by MediaStore id, then de-duplicated by file path and by
        // title + duration so the same song never appears twice in the library.
        val out = LinkedHashMap<Long, Song>()
        val seenPaths = HashSet<String>()
        val seenTracks = HashSet<String>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, null, sort
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val iDuration = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iData = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val iAdded = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                if (out.containsKey(id)) continue
                val path = c.getString(iData)
                val duration = c.getLong(iDuration)
                val rawTitle = c.getString(iTitle).orEmpty()
                val rawArtist = c.getString(iArtist).orEmpty()
                val rawAlbum = c.getString(iAlbum).orEmpty()

                // File name without extension as a fallback source of title and artist.
                val fileName = path.orEmpty().substringAfterLast('/').substringBeforeLast('.')
                val fileTitle = FormatPicker.tidyText(fileName)

                // Read the tag first. If it is missing or junk, use the file name pattern
                // ("Artist - Title", underscores become spaces).
                val rawTitleClean = FormatPicker.tidyText(rawTitle)
                val tagIsJunk = rawTitleClean.isBlank() || rawTitleClean.equals("download", true) ||
                    rawTitleClean.equals("downloads", true) || rawTitleClean.equals("<unknown>", true)
                var (title, artist) = FormatPicker.cleanTitle(
                    if (tagIsJunk) fileTitle else rawTitleClean,
                    if (isJunkArtist(rawArtist)) "" else rawArtist
                )
                if (title.isBlank()) title = fileTitle.ifBlank { "Audio" }
                if (artist.isBlank() && fileName.isNotBlank()) {
                    artist = FormatPicker.cleanTitle(fileTitle, "").second
                }
                artist = FormatPicker.tidyText(artist).let { if (isJunkArtist(it)) "" else it }
                val album = FormatPicker.tidyText(rawAlbum).let {
                    if (it.isBlank() || isJunkArtist(it)) "Music+" else it
                }

                // Duplicate checks: same file path, or same title + almost the same length.
                val pathKey = path.orEmpty().trim().lowercase()
                val trackKey = title.lowercase() + "|" + (duration / 1500L)
                if (pathKey.isNotBlank() && !seenPaths.add(pathKey)) continue
                if (!seenTracks.add(trackKey)) continue
                out[id] = Song(
                    id = id,
                    title = title,
                    artist = artist,
                    album = album,
                    albumId = c.getLong(iAlbumId),
                    durationMs = duration,
                    path = path,
                    dateAdded = c.getLong(iAdded)
                )
            }
        }
        return out.values.toList()
    }

    private fun isJunkArtist(raw: String): Boolean {
        val a = FormatPicker.tidyText(raw)
        return a.isBlank() || a == "<unknown>" || a.equals("unknown", true) ||
            a.equals("unknown artist", true) || a.equals("unknown_artist", true) ||
            a.equals("download", true) || a.equals("downloads", true) || a.equals("artist", true)
    }
}
