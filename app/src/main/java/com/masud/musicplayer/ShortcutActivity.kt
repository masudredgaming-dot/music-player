package com.masud.musicplayer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle

/**
 * Launcher app shortcuts (v3.0.0).
 *
 * Long-press the app icon for: Play All, Shuffle All, Favorites, Downloads and Search.
 * [register] adds real dynamic shortcuts with the framework ShortcutManager (API 25+).
 * The static list in res/xml/shortcuts.xml points to this same small router so the
 * shortcuts also exist before the app has ever been opened.
 */
object V3Shortcuts {
    const val EXTRA_CMD = "shortcut_cmd"
    const val CMD_PLAY_ALL = "play_all"
    const val CMD_SHUFFLE_ALL = "shuffle_all"
    const val CMD_FAVORITES = "favorites"
    const val CMD_DOWNLOADS = "downloads"
    const val CMD_SEARCH = "search"

    fun register(context: Context) {
        if (Build.VERSION.SDK_INT < 25) return
        try {
            val sm = context.getSystemService(ShortcutManager::class.java) ?: return
            fun shortcut(id: String, label: String, iconRes: Int): ShortcutInfo {
                val intent = Intent(context, ShortcutActivity::class.java)
                    .setAction("android.intent.action.VIEW")
                    .setData(Uri.parse("musicplayer://shortcut/$id"))
                    .putExtra(EXTRA_CMD, id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                return ShortcutInfo.Builder(context, id)
                    .setShortLabel(label)
                    .setLongLabel(label)
                    .setIcon(Icon.createWithResource(context, iconRes))
                    .setIntent(intent)
                    .build()
            }
            sm.dynamicShortcuts = listOf(
                shortcut(CMD_PLAY_ALL, "Play All", R.drawable.ic_play),
                shortcut(CMD_SHUFFLE_ALL, "Shuffle All", R.drawable.ic_shuffle),
                shortcut(CMD_FAVORITES, "Favorites", R.drawable.ic_heart),
                shortcut(CMD_DOWNLOADS, "Downloads", R.drawable.ic_download),
                shortcut(CMD_SEARCH, "Search", R.drawable.ic_search)
            )
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "register shortcuts")
        }
    }

    /** Command from a dynamic shortcut extra or a static shortcut data URI. */
    fun commandOf(intent: Intent?): String {
        val extra = intent?.getStringExtra(EXTRA_CMD)
        if (!extra.isNullOrBlank()) return extra
        val data = intent?.data
        if (data != null && data.scheme == "musicplayer") return data.lastPathSegment.orEmpty()
        return ""
    }
}

/** Tiny exported router that sends every shortcut to the right screen. */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        val cmd = V3Shortcuts.commandOf(intent)
        try {
            when (cmd) {
                V3Shortcuts.CMD_DOWNLOADS -> DownloadActivity.open(this)
                V3Shortcuts.CMD_SEARCH -> SearchActivity.open(this)
                else -> startActivity(
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(MainActivity.EXTRA_SHORTCUT, cmd)
                )
            }
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "shortcut route")
        }
        finish()
    }
}
