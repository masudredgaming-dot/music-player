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
}
