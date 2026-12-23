package com.masud.musicplayer

import android.content.Context
import android.net.Uri
import org.json.JSONObject

/**
 * Backup and restore of settings, playlists, Unfav, equalizer presets and design values
 * into a single JSON file chosen with the system file picker (no storage permission needed).
 */
object BackupManager {

    private val PREFS = listOf(
        "music_player_user_data",
        "appearance",
        "design_studio_v17",
        "audio_fx_v17",
        "player_opts_v18",
        "music_plus_storage"
    )

    fun export(context: Context, uri: Uri): Boolean {
        return try {
            val root = JSONObject()
            root.put("app", "MUSIC PLAYER")
            root.put("backupVersion", 1)
            val prefsObj = JSONObject()
            PREFS.forEach { name ->
                val sp = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                val entry = JSONObject()
                sp.all.forEach { (k, v) ->
                    when (v) {
                        is Boolean -> entry.put(k, JSONObject().put("t", "b").put("v", v))
                        is Int -> entry.put(k, JSONObject().put("t", "i").put("v", v))
                        is Long -> entry.put(k, JSONObject().put("t", "l").put("v", v))
                        is Float -> entry.put(k, JSONObject().put("t", "f").put("v", v.toDouble()))
                        is String -> entry.put(k, JSONObject().put("t", "s").put("v", v))
                    }
                }
                prefsObj.put(name, entry)
            }
            root.put("prefs", prefsObj)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } ?: return false
            true
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "backup export")
            false
        }
    }

    fun import(context: Context, uri: Uri): Boolean {
        return try {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: return false
            val root = JSONObject(text)
            val prefsObj = root.optJSONObject("prefs") ?: return false
            for (name in PREFS) {
                val entry = prefsObj.optJSONObject(name) ?: continue
                val sp = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                val editor = sp.edit()
                editor.clear()
                val keys = entry.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val o = entry.optJSONObject(k) ?: continue
                    when (o.optString("t")) {
                        "b" -> editor.putBoolean(k, o.optBoolean("v"))
                        "i" -> editor.putInt(k, o.optInt("v"))
                        "l" -> editor.putLong(k, o.optLong("v"))
                        "f" -> editor.putFloat(k, o.optDouble("v").toFloat())
                        "s" -> editor.putString(k, o.optString("v"))
                    }
                }
                editor.apply()
            }
            // Reload caches that were already in memory.
            try {
                AudioFx.reloadFromPrefs()
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            LibraryRepository.refresh(context)
            true
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "backup import")
            false
        }
    }
}
