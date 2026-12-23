package com.masud.musicplayer

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.EditText
import android.widget.Toast
import java.io.File
import java.util.Locale

fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

fun hasAudioPermission(context: Context): Boolean =
    context.checkSelfPermission(audioPermission()) == PackageManager.PERMISSION_GRANTED

fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

fun Context.toast(message: String) {
    ClaySnack.show(this, message)
}

/** Long-press menu for a song. [extras] are added after the standard items. */
fun showSongMenu(context: Context, song: Song, extras: List<Pair<String, () -> Unit>> = emptyList()) {
    val fav = UserData.isFavorite(context, song.id)
    val blocked = UserData.isUnfav(context, song.id)
    val actions = mutableListOf<Pair<String, () -> Unit>>(
        (if (fav) "Remove from favorites" else "Add to favorites") to {
            val nowFav = UserData.toggleFavorite(context, song.id)
            context.toast(if (nowFav) "Added to favorites" else "Removed from favorites")
        },
        (if (blocked) "Remove from Unfav (allow autoplay)" else "Unfav (block from autoplay)") to {
            val nowBlocked = UserData.toggleUnfav(context, song.id)
            Player.onUnfavChanged()
            context.toast(
                if (nowBlocked) "Added to Unfav. It will only play when you tap it."
                else "Removed from Unfav"
            )
        },
        "Play next" to {
            Player.enqueueNext(context, song)
            context.toast("\"${song.uiTitle}\" plays next")
        },
        "Add to queue" to {
            Player.enqueueLast(context, song)
            if (Player.current != null) context.toast("\"${song.uiTitle}\" added to queue")
        },
        // v4.0.0 Auto DJ: start from this song and queue similar songs.
        "Play similar (Auto DJ)" to { Player.playRadio(context, song) },
        "Add to playlist" to { showAddToPlaylistDialog(context, song.id) },
        "Lyrics" to { LyricsActivity.start(context, song) },
        "Start from beginning" to {
            Player.startFromBeginning()
            context.toast("Started from the beginning")
        },
        "Edit tags" to { TagEditActivity.start(context, song.id) }
    )
    actions.addAll(extras)
    AlertDialog.Builder(context)
        .setTitle(song.uiTitle)
        .setItems(actions.map { it.first }.toTypedArray()) { _, which -> actions[which].second() }
        .show()
}

/** Total size of the files inside a cache folder. Never throws. */
fun dirSize(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    return try {
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    } catch (_: Throwable) {
        0L
    }
}

/** Deletes the contents of a cache folder but keeps the folder itself. Never throws. */
fun clearDirContents(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var freed = 0L
    try {
        val children = dir.listFiles() ?: return 0L
        for (child in children) {
            try {
                freed += if (child.isDirectory) dirSize(child) else child.length()
                child.deleteRecursively()
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
    } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    return freed
}

fun showAddToPlaylistDialog(context: Context, songId: Long) {
    val lists = UserData.playlists(context)
    val names = mutableListOf("+ New playlist")
    names.addAll(lists.map { it.name })
    AlertDialog.Builder(context)
        .setTitle("Add to playlist")
        .setItems(names.toTypedArray()) { _, which ->
            if (which == 0) {
                showNewPlaylistDialog(context) { playlist ->
                    UserData.addToPlaylist(context, playlist.id, songId)
                    context.toast("Added to ${playlist.name}")
                }
            } else {
                val playlist = lists[which - 1]
                val added = UserData.addToPlaylist(context, playlist.id, songId)
                context.toast(if (added) "Added to ${playlist.name}" else "Already in ${playlist.name}")
            }
        }
        .show()
}

fun showNewPlaylistDialog(context: Context, onCreated: ((Playlist) -> Unit)? = null) {
    val input = EditText(context).apply {
        hint = "Playlist name"
        setSingleLine()
    }
    val pad = (16 * context.resources.displayMetrics.density).toInt()
    input.setPadding(pad, pad, pad, pad)
    AlertDialog.Builder(context)
        .setTitle("New playlist")
        .setView(input)
        .setPositiveButton("Create") { _, _ ->
            val name = input.text.toString().trim()
            if (name.isEmpty()) {
                context.toast("Enter a name")
            } else {
                onCreated?.invoke(UserData.createPlaylist(context, name))
            }
        }
        .setNegativeButton("Cancel", null)
        .show()
}
