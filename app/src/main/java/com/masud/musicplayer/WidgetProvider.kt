package com.masud.musicplayer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * Home screen widgets (small 4x1 and large 4x2) with real play, pause, next and previous
 * buttons wired to the playback service through [Player].
 */
open class BaseWidgetProvider : AppWidgetProvider() {

    open fun layoutId(): Int = R.layout.widget_player_small

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        try {
            Player.init(context)
            val views = buildViews(context, this::class.java, layoutId())
            appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, views) }
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "widget update")
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        try {
            super.onReceive(context, intent)
            when (intent.action) {
                ACTION_PLAY_PAUSE -> {
                    Player.init(context)
                    Player.toggle()
                }
                ACTION_NEXT -> {
                    Player.init(context)
                    Player.next()
                }
                ACTION_PREV -> {
                    Player.init(context)
                    Player.previous()
                }
            }
            updateAll(context)
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "widget action")
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.masud.musicplayer.WIDGET_PLAY_PAUSE"
        const val ACTION_NEXT = "com.masud.musicplayer.WIDGET_NEXT"
        const val ACTION_PREV = "com.masud.musicplayer.WIDGET_PREV"

        fun buildViews(context: Context, cls: Class<*>, layout: Int): RemoteViews {
            val views = RemoteViews(context.packageName, layout)
            val song = try {
                Player.current
            } catch (_: Throwable) {
                null
            }
            views.setTextViewText(R.id.widget_title, song?.uiTitle ?: "MUSIC PLAYER")
            views.setTextViewText(R.id.widget_artist, song?.uiArtist?.takeIf { it.isNotBlank() } ?: "Pick a song from your library")
            // v2.4 widget polish: title takes the live theme accent, artist stays soft.
            try {
                val p = ThemeManager.palette(context)
                views.setTextColor(R.id.widget_title, ThemeManager.lighten(p.accent, 0.45f))
                views.setTextColor(R.id.widget_artist, p.textSecondary)
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            val playing = try {
                Player.wantsPlay
            } catch (_: Throwable) {
                false
            }
            views.setImageViewResource(R.id.widget_play, if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            views.setOnClickPendingIntent(R.id.widget_play, action(context, cls, ACTION_PLAY_PAUSE, 1))
            views.setOnClickPendingIntent(R.id.widget_prev, action(context, cls, ACTION_PREV, 2))
            views.setOnClickPendingIntent(R.id.widget_next, action(context, cls, ACTION_NEXT, 3))
            return views
        }

        private fun action(context: Context, cls: Class<*>, action: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context, code,
                Intent(context, cls).setAction(action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

        /** Refreshes both widget sizes; called by the playback service on state changes. */
        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context) ?: return
                updateOne(context, manager, PlayerWidgetSmall::class.java, R.layout.widget_player_small)
                updateOne(context, manager, PlayerWidgetLarge::class.java, R.layout.widget_player_large)
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, cls: Class<*>, layout: Int) {
            val ids = manager.getAppWidgetIds(ComponentName(context, cls))
            if (ids == null || ids.isEmpty()) return
            val views = buildViews(context, cls, layout)
            ids.forEach { id -> manager.updateAppWidget(id, views) }
        }
    }
}

class PlayerWidgetSmall : BaseWidgetProvider() {
    override fun layoutId(): Int = R.layout.widget_player_small
}

class PlayerWidgetLarge : BaseWidgetProvider() {
    override fun layoutId(): Int = R.layout.widget_player_large
}
