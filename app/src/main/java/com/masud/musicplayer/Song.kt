package com.masud.musicplayer

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

val ALBUM_ART_BASE: Uri = Uri.parse("content://media/external/audio/albumart")

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val path: String?,
    val dateAdded: Long,
    val coverOverride: String? = null
) {
    val uri: Uri
        get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

    val artworkUri: Uri
        get() = coverOverride?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            ?: ContentUris.withAppendedId(ALBUM_ART_BASE, albumId)

    val folderPath: String
        get() = path?.substringBeforeLast('/', "")?.ifEmpty { "/" } ?: "/"

    val folderName: String
        get() = folderPath.substringAfterLast('/').ifEmpty { "/" }

    // Display text is cleaned again at read time, so old tags can never show underscores
    // or "Unknown artist" in the mini player, Home, Now Playing, queue or notification.
    private val cleanText: Pair<String, String> by lazy {
        try {
            FormatPicker.cleanTitle(title, artist)
        } catch (_: Throwable) {
            title to artist
        }
    }

    val uiTitle: String
        get() = cleanText.first.ifBlank { "Audio" }

    val uiArtist: String
        get() = cleanText.second

    val uiAlbum: String
        get() = try {
            FormatPicker.tidyText(album).let { if (it.isBlank() || it.equals("<unknown>", true)) "Music+" else it }
        } catch (_: Throwable) {
            album
        }
}
