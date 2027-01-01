package com.masud.musicplayer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import android.widget.RemoteViews

/**
 * v7.3.0 home screen widgets: Now Playing (4x2), Premium Player (4x4), Mini Player (2x1)
 * and Quick Play (4x2). All four use framework RemoteViews and PendingIntent broadcast
 * actions that call the real player actions. One renderer builds the views from the player
 * state and the current theme; [WidgetUpdateManager] pushes live updates.
 */
open class BaseWidgetProvider : AppWidgetProvider() {

    open fun kind(): Int = WidgetMath.NOW_PLAYING

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        try {
            WidgetUpdateManager.updateKind(context, kind())
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "widget update")
        }
    }

    override fun onEnabled(context: Context) {
        try {
            WidgetUpdateManager.ensureStarted(context)
            WidgetUpdateManager.updateKind(context, kind())
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "widget enabled")
        }
    }

    override fun onDisabled(context: Context) {
        try {
            WidgetUpdateManager.updateAll(context)
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "widget disabled")
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle?) {
        try {
            WidgetUpdateManager.updateWidget(context, appWidgetManager, appWidgetId, kind())
            WidgetUpdateManager.ensureStarted(context)
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "widget resize")
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != null && action.startsWith(WidgetMath.Actions.PREFIX)) {
            try {
                WidgetUpdateManager.handleAction(context, action)
            } catch (t: Throwable) {
                CrashLog.handled(context, t, "widget action")
            }
            return
        }
        try {
            super.onReceive(context, intent)
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "widget receive")
        }
    }

    companion object {
        /** Called by [PlaybackService] on state changes; delegates to the update manager. */
        @JvmStatic
        fun updateAll(context: Context) {
            WidgetUpdateManager.updateAll(context)
        }
    }
}

class NowPlayingWidgetProvider : BaseWidgetProvider() {
    override fun kind(): Int = WidgetMath.NOW_PLAYING
}

class PremiumPlayerWidgetProvider : BaseWidgetProvider() {
    override fun kind(): Int = WidgetMath.PREMIUM
}

class MiniPlayerWidgetProvider : BaseWidgetProvider() {
    override fun kind(): Int = WidgetMath.MINI
}

class QuickPlayWidgetProvider : BaseWidgetProvider() {
    override fun kind(): Int = WidgetMath.QUICK
}

/** Rebuilds every widget after reboot and after the app is updated. No new permission beyond the normal boot one. */
class WidgetBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            try {
                Player.init(context)
                WidgetUpdateManager.updateAll(context)
            } catch (t: Throwable) {
                CrashLog.handled(context, t, "widget boot")
            }
        }
    }
}

/** Live update engine: player listener, per-second tick while playing, screen off pause. */
object WidgetUpdateManager {
    private val main = Handler(Looper.getMainLooper())
    private var started = false
    private var screenOn = true
    private var tickScheduled = false

    private val playerListener: () -> Unit = {
        main.post {
            try {
                updateAll(appCtx ?: return@post)
                syncTicker()
            } catch (_: Throwable) {
                // harmless: next update will try again
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    stopTicker()
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    syncTicker()
                    updateAll(context)
                }
            }
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            tickScheduled = false
            val ctx = appCtx ?: return
            try {
                updateAll(ctx)
            } catch (_: Throwable) {
                // harmless: retry on the next tick
            }
            syncTicker()
        }
    }

    @Volatile
    private var appCtx: Context? = null

    fun ensureStarted(context: Context) {
        val app = context.applicationContext
        appCtx = app
        if (started) return
        started = true
        Player.init(app)
        Player.addListener(playerListener)
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                app.registerReceiver(screenReceiver, filter)
            }
        } catch (_: Throwable) {
            // harmless: the ticker still runs on state changes
        }
    }

    private fun syncTicker() {
        val ctx = appCtx ?: return
        stopTicker()
        val playing = Player.current != null && Player.wantsPlay
        val interval = WidgetMath.updateIntervalMs(playing, UserData.lowPower(ctx))
        if (interval > 0L && screenOn && hasAnyWidget(ctx)) {
            tickScheduled = true
            main.postDelayed(tick, interval)
        }
    }

    private fun stopTicker() {
        main.removeCallbacks(tick)
        tickScheduled = false
    }

    private fun hasAnyWidget(ctx: Context): Boolean {
        val mgr = AppWidgetManager.getInstance(ctx) ?: return false
        for (kind in WidgetMath.ALL) {
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, providerClass(kind)))
            if (ids != null && ids.isNotEmpty()) return true
        }
        return false
    }

    private fun providerClass(kind: Int): Class<*> = when (kind) {
        WidgetMath.PREMIUM -> PremiumPlayerWidgetProvider::class.java
        WidgetMath.MINI -> MiniPlayerWidgetProvider::class.java
        WidgetMath.QUICK -> QuickPlayWidgetProvider::class.java
        else -> NowPlayingWidgetProvider::class.java
    }

    fun updateAll(context: Context) {
        ensureStarted(context)
        for (kind in WidgetMath.ALL) updateKind(context, kind)
    }

    fun updateKind(context: Context, kind: Int) {
        val mgr = AppWidgetManager.getInstance(context) ?: return
        val ids = mgr.getAppWidgetIds(ComponentName(context, providerClass(kind)))
        if (ids == null || ids.isEmpty()) return
        for (id in ids) updateWidget(context, mgr, id, kind)
    }

    fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int, kind: Int) {
        val options = try {
            mgr.getAppWidgetOptions(widgetId)
        } catch (_: Throwable) {
            null
        }
        val views = WidgetRenderer.build(context, kind, options)
        mgr.updateAppWidget(widgetId, views)
    }

    /** Runs a widget control action against the real player, then refreshes every widget. */
    fun handleAction(context: Context, action: String) {
        Player.init(context)
        when (action) {
            WidgetMath.Actions.PLAY_PAUSE -> Player.toggle()
            WidgetMath.Actions.NEXT -> Player.next()
            WidgetMath.Actions.PREV -> Player.previous()
            WidgetMath.Actions.SHUFFLE -> Player.toggleShuffle()
            WidgetMath.Actions.LIKE -> {
                val song = Player.current
                if (song != null) UserData.toggleFavorite(context, song.id)
            }
            WidgetMath.Actions.QUICK_FAVORITE -> playIds(context, UserData.favorites(context))
            WidgetMath.Actions.QUICK_RECENT -> playIds(context, UserData.recent(context))
            WidgetMath.Actions.QUICK_PLAYLIST -> {
                val pl = UserData.playlists(context).firstOrNull { it.songIds.isNotEmpty() }
                if (pl != null) playIds(context, pl.songIds) else playIds(context, LibraryRepository.songs.take(50).map { it.id })
            }
            WidgetMath.Actions.SEEK_FORWARD -> {
                if (Player.current != null) Player.seekTo(WidgetMath.seekTarget(Player.position.toLong(), Player.duration.toLong(), true))
            }
            WidgetMath.Actions.SEQ_BACK -> {
                if (Player.current != null) Player.seekTo(WidgetMath.seekTarget(Player.position.toLong(), Player.duration.toLong(), false))
            }
        }
        updateAll(context)
        syncTicker()
    }

    private fun playIds(context: Context, ids: List<Long>) {
        if (ids.isEmpty()) return
        val songs = LibraryRepository.songsFor(ids)
        if (songs.isNotEmpty()) Player.playList(context, songs, 0, false)
    }
}

/** Builds RemoteViews for a widget kind from the player state and the current theme. */
object WidgetRenderer {

    fun build(ctx: Context, kind: Int, options: Bundle?): RemoteViews {
        val density = ctx.resources.displayMetrics.density
        val defW = when (kind) {
            WidgetMath.PREMIUM -> WidgetMath.cellDp(4)
            WidgetMath.MINI -> WidgetMath.cellDp(2)
            else -> WidgetMath.cellDp(4)
        }
        val defH = when (kind) {
            WidgetMath.PREMIUM -> WidgetMath.cellDp(4)
            WidgetMath.MINI -> WidgetMath.cellDp(1)
            else -> WidgetMath.cellDp(2)
        }
        val wDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, defW)?.takeIf { it > 0 } ?: defW
        val hDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, defH)?.takeIf { it > 0 } ?: defH
        val layoutName = WidgetMath.layoutFor(kind, wDp, hDp)
        val layoutRes = when (layoutName) {
            "widget_premium" -> R.layout.widget_premium
            "widget_mini" -> R.layout.widget_mini
            "widget_quick_play" -> R.layout.widget_quick_play
            else -> R.layout.widget_now_playing
        }
        val views = RemoteViews(ctx.packageName, layoutRes)
        val p = ThemeManager.palette(ctx)
        val bangla = Lang.isBangla(ctx)
        val song = try {
            Player.init(ctx)
            Player.current
        } catch (_: Throwable) {
            null
        }
        val playing = song != null && Player.wantsPlay
        val lowPower = UserData.lowPower(ctx)
        val titleColor = if (p.dark) ThemeManager.lighten(p.accent, 0.45f) else p.textPrimary
        val subColor = if (p.dark) p.textSecondary else p.textSecondary

        // Glass background: dark or light shape; accent rim comes from the current palette.
        views.setInt(R.id.widget_root, "setBackgroundResource", if (p.dark) R.drawable.widget_bg else R.drawable.widget_bg_light)

        val title = song?.uiTitle ?: WidgetTexts.t(WidgetTexts.NOTHING_PLAYING, bangla)
        val artist = song?.let { it.uiArtist.takeIf { a -> a.isNotBlank() } } ?: WidgetTexts.t(WidgetTexts.PICK_A_SONG, bangla)
        val openIntent = openPending(ctx, kind)

        when (layoutName) {
            "widget_mini" -> {
                views.setTextViewText(R.id.widget_title, title)
                views.setTextColor(R.id.widget_title, titleColor)
                bindArt(ctx, views, R.id.widget_art, song, WidgetMath.smallArtSizePx(density), p.accent, lowPower)
                bindPlay(ctx, views, R.id.widget_play, R.id.widget_play_bg, song, playing, kind, p, density)
                views.setOnClickPendingIntent(R.id.widget_open, openIntent)
                views.setContentDescription(R.id.widget_art, WidgetTexts.t(WidgetTexts.PLAYING_LABEL, bangla))
            }
            "widget_quick_play" -> {
                views.setTextViewText(R.id.widget_quick_fav_label, WidgetTexts.t(WidgetTexts.SHORTCUT_FAVORITE, bangla))
                views.setTextViewText(R.id.widget_quick_recent_label, WidgetTexts.t(WidgetTexts.SHORTCUT_RECENT, bangla))
                views.setTextViewText(R.id.widget_quick_playlist_label, WidgetTexts.t(WidgetTexts.SHORTCUT_PLAYLIST, bangla))
                for (id in intArrayOf(R.id.widget_quick_fav_label, R.id.widget_quick_recent_label, R.id.widget_quick_playlist_label)) {
                    views.setTextColor(id, p.textPrimary)
                }
                views.setOnClickPendingIntent(R.id.widget_quick_fav, actionPending(ctx, kind, "fav"))
                views.setOnClickPendingIntent(R.id.widget_quick_recent, actionPending(ctx, kind, "recent"))
                views.setOnClickPendingIntent(R.id.widget_quick_playlist, actionPending(ctx, kind, "playlist"))
                views.setImageViewResource(R.id.widget_quick_fav_icon, R.drawable.ic_heart)
                views.setImageViewResource(R.id.widget_quick_recent_icon, R.drawable.ic_clock)
                views.setImageViewResource(R.id.widget_quick_playlist_icon, R.drawable.ic_playlist)
                for (id in intArrayOf(R.id.widget_quick_fav_icon, R.id.widget_quick_recent_icon, R.id.widget_quick_playlist_icon)) {
                    views.setInt(id, "setColorFilter", p.accent)
                }
                views.setTextViewText(R.id.widget_strip_title, title)
                views.setTextViewText(R.id.widget_strip_artist, artist)
                views.setTextColor(R.id.widget_strip_title, titleColor)
                views.setTextColor(R.id.widget_strip_artist, subColor)
                bindArt(ctx, views, R.id.widget_strip_art, song, WidgetMath.smallArtSizePx(density), p.accent, lowPower)
                bindPlay(ctx, views, R.id.widget_strip_play, R.id.widget_strip_play_bg, song, playing, kind, p, density)
                views.setOnClickPendingIntent(R.id.widget_strip_open, openIntent)
            }
            "widget_premium" -> {
                val artPx = WidgetMath.artSizePx(minOf(wDp, 180), density)
                val color = bindArt(ctx, views, R.id.widget_art, song, artPx, p.accent, lowPower)
                views.setImageViewBitmap(R.id.widget_bloom, WidgetArt.bloom(ctx, color, artPx, song?.artworkUri?.toString()))
                views.setTextViewText(R.id.widget_title, title)
                views.setTextViewText(R.id.widget_artist, artist)
                views.setTextColor(R.id.widget_title, titleColor)
                views.setTextColor(R.id.widget_artist, subColor)
                val pos = if (song != null) Player.position.toLong() else 0L
                val dur = if (song != null) Player.duration.toLong() else 0L
                views.setProgressBar(R.id.widget_seek, 100, WidgetMath.percent(pos, dur), false)
                views.setTextViewText(R.id.widget_elapsed, WidgetMath.timeText(pos))
                views.setTextViewText(R.id.widget_total, WidgetMath.timeText(dur))
                views.setTextColor(R.id.widget_elapsed, subColor)
                views.setTextColor(R.id.widget_total, subColor)
                views.setOnClickPendingIntent(R.id.widget_seek, actionPending(ctx, kind, "seek"))
                views.setTextViewText(R.id.widget_up_next, WidgetMath.upNextLine(nextTitle(ctx, song), nextArtist(ctx, song), bangla))
                views.setTextColor(R.id.widget_up_next, p.textSecondary)
                bindPlay(ctx, views, R.id.widget_play, R.id.widget_play_bg, song, playing, kind, p, density)
                views.setOnClickPendingIntent(R.id.widget_prev, actionPending(ctx, kind, "prev"))
                views.setOnClickPendingIntent(R.id.widget_next, actionPending(ctx, kind, "next"))
                views.setOnClickPendingIntent(R.id.widget_shuffle, actionPending(ctx, kind, "shuffle"))
                views.setOnClickPendingIntent(R.id.widget_like, actionPending(ctx, kind, "like"))
                views.setOnClickPendingIntent(R.id.widget_open, openIntent)
                val shuffleOn = try { Player.shuffle } catch (_: Throwable) { false }
                views.setInt(R.id.widget_shuffle, "setColorFilter", if (shuffleOn) p.accent else p.textSecondary)
                val liked = song != null && UserData.isFavorite(ctx, song.id)
                views.setImageViewResource(R.id.widget_like, if (liked) R.drawable.ic_heart_on else R.drawable.ic_heart)
                views.setInt(R.id.widget_like, "setColorFilter", if (liked) p.accent else p.textSecondary)
                views.setContentDescription(R.id.widget_shuffle, WidgetTexts.t(if (shuffleOn) WidgetTexts.SHUFFLE_ON else WidgetTexts.SHUFFLE_OFF, bangla))
                views.setContentDescription(R.id.widget_like, WidgetTexts.t(if (liked) WidgetTexts.LIKE_ON else WidgetTexts.LIKE_OFF, bangla))
            }
            else -> {
                views.setTextViewText(R.id.widget_title, title)
                views.setTextViewText(R.id.widget_artist, artist)
                views.setTextColor(R.id.widget_title, titleColor)
                views.setTextColor(R.id.widget_artist, subColor)
                bindArt(ctx, views, R.id.widget_art, song, WidgetMath.artSizePx(minOf(wDp / 4, 72), density), p.accent, lowPower)
                val pos = if (song != null) Player.position.toLong() else 0L
                val dur = if (song != null) Player.duration.toLong() else 0L
                views.setProgressBar(R.id.widget_progress, 100, WidgetMath.percent(pos, dur), false)
                views.setTextViewText(R.id.widget_elapsed, WidgetMath.timeText(pos))
                views.setTextViewText(R.id.widget_total, WidgetMath.timeText(dur))
                views.setTextColor(R.id.widget_elapsed, subColor)
                views.setTextColor(R.id.widget_total, subColor)
                bindPlay(ctx, views, R.id.widget_play, R.id.widget_play_bg, song, playing, kind, p, density)
                views.setOnClickPendingIntent(R.id.widget_prev, actionPending(ctx, kind, "prev"))
                views.setOnClickPendingIntent(R.id.widget_next, actionPending(ctx, kind, "next"))
                views.setOnClickPendingIntent(R.id.widget_open, openIntent)
            }
        }
        return views
    }

    private fun nextTitle(ctx: Context, song: Song?): String? = nextSong(ctx, song)?.uiTitle

    private fun nextArtist(ctx: Context, song: Song?): String? = nextSong(ctx, song)?.uiArtist

    private fun nextSong(ctx: Context, song: Song?): Song? {
        if (song == null) return null
        return try {
            val q = Player.queueSnapshot()
            val idx = q.indexOfFirst { it.id == song.id }
            if (idx >= 0) q.drop(idx + 1).firstOrNull { !UserData.isUnfav(ctx, it.id) } else null
        } catch (_: Throwable) {
            null
        }
    }

    /** Sets widget art (cached, rounded) and returns the track colour used for the bloom. */
    private fun bindArt(ctx: Context, views: RemoteViews, viewId: Int, song: Song?, px: Int, fallback: Int, lowPower: Boolean): Int {
        if (song == null) {
            views.setImageViewResource(viewId, R.drawable.ic_music)
            views.setInt(viewId, "setColorFilter", fallback)
            return fallback
        }
        val key = WidgetMath.artCacheKey(song.id, song.artworkUri.toString(), px)
        val bm = WidgetArt.art(ctx, song, px)
        if (bm != null) {
            views.setImageViewBitmap(viewId, bm)
            views.setInt(viewId, "setColorFilter", Color.TRANSPARENT)
            return WidgetArt.trackColor(ctx, song.artworkUri.toString(), fallback)
        }
        views.setImageViewResource(viewId, R.drawable.ic_music)
        views.setInt(viewId, "setColorFilter", fallback)
        return fallback
    }

    private fun bindPlay(ctx: Context, views: RemoteViews, buttonId: Int, bgId: Int, song: Song?, playing: Boolean, kind: Int, p: ThemeManager.Palette, density: Float) {
        val px = WidgetMath.smallArtSizePx(density)
        views.setImageViewBitmap(bgId, WidgetArt.circle(ctx, p.accent, px))
        views.setImageViewResource(buttonId, if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        views.setInt(buttonId, "setColorFilter", Color.WHITE)
        views.setOnClickPendingIntent(buttonId, actionPending(ctx, kind, "play_pause"))
        views.setOnClickPendingIntent(bgId, actionPending(ctx, kind, "play_pause"))
    }

    private fun actionPending(ctx: Context, kind: Int, control: String): PendingIntent {
        val action = WidgetMath.actionFor(control) ?: WidgetMath.Actions.PLAY_PAUSE
        val cls = when (kind) {
            WidgetMath.PREMIUM -> PremiumPlayerWidgetProvider::class.java
            WidgetMath.MINI -> MiniPlayerWidgetProvider::class.java
            WidgetMath.QUICK -> QuickPlayWidgetProvider::class.java
            else -> NowPlayingWidgetProvider::class.java
        }
        val intent = Intent(ctx, cls).setAction(action)
        return PendingIntent.getBroadcast(
            ctx,
            WidgetMath.requestCode(kind, control),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun openPending(ctx: Context, kind: Int): PendingIntent {
        val intent = Intent(ctx, NowPlayingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            ctx,
            WidgetMath.requestCode(kind, "open"),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}

/** Small cached bitmaps for widgets: rounded album art, accent circles and the bloom glow. */
object WidgetArt {
    private val cache = object : LruCache<String, Bitmap>(4096) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val colors = object : LruCache<String, Int>(64) {}

    fun art(ctx: Context, song: Song, px: Int): Bitmap? {
        val size = px.coerceIn(16, WidgetMath.MAX_ART_PX)
        val key = WidgetMath.artCacheKey(song.id, song.artworkUri.toString(), size)
        cache.get(key)?.let { return it }
        val src = Artwork.decode(ctx, song.artworkUri, size) ?: return null
        val out = round(src, size)
        if (out !== src) cache.put(key, out)
        return out
    }

    fun trackColor(ctx: Context, trackKey: String?, fallback: Int): Int {
        val tk = BloomColorMath.trackKey(trackKey)
        colors.get(tk)?.let { return it }
        var found = fallback
        try {
            val bm = Artwork.decode(ctx, android.net.Uri.parse(trackKey), 32)
            if (bm != null && bm.width > 0 && bm.height > 0) {
                val w = minOf(bm.width, 12)
                val h = minOf(bm.height, 12)
                val small = Bitmap.createScaledBitmap(bm, w, h, false)
                val pix = IntArray(w * h)
                small.getPixels(pix, 0, w, 0, 0, w, h)
                if (small !== bm) small.recycle()
                val c = BloomColorMath.dominant(pix, 0)
                if (c != 0) found = c
            }
        } catch (_: Throwable) {
            // fallback colour stays
        }
        colors.put(tk, found)
        return found
    }

    fun bloom(ctx: Context, color: Int, artPx: Int, trackKey: String?): Bitmap {
        val size = (artPx.coerceIn(64, 200) * 3 / 2).coerceAtMost(288)
        val key = WidgetMath.bloomCacheKey(trackKey, color, size)
        cache.get(key)?.let { return it }
        val bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        val r = size / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = android.graphics.RadialGradient(
            r, r, r,
            intArrayOf(
                ThemeManager.withAlpha(color, 0.62f),
                ThemeManager.withAlpha(ThemeManager.shiftHue(color, 42f), 0.32f),
                ThemeManager.withAlpha(color, 0f)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            android.graphics.Shader.TileMode.CLAMP
        )
        c.drawCircle(r, r, r, paint)
        cache.put(key, bm)
        return bm
    }

    fun circle(ctx: Context, color: Int, px: Int): Bitmap {
        val size = px.coerceIn(24, 128)
        val key = "wcircle:" + Integer.toHexString(color) + ":" + size
        cache.get(key)?.let { return it }
        val bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        val d = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(ThemeManager.lighten(color, 0.35f), color, ThemeManager.blend(color, Color.BLACK, 0.35f))
        ).apply {
            shape = GradientDrawable.OVAL
            setSize(size, size)
            setStroke(maxOf(1, size / 22), ThemeManager.withAlpha(Color.WHITE, 0.85f))
        }
        d.setBounds(0, 0, size, size)
        d.draw(c)
        cache.put(key, bm)
        return bm
    }

    /** Center-crops and rounds a cover bitmap; output is opaque RGB so it stays small. */
    private fun round(src: Bitmap, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        val radius = size * 0.18f
        val path = Path()
        path.addRoundRect(rect, radius, radius, Path.Direction.CW)
        c.save()
        c.clipPath(path)
        val side = minOf(src.width, src.height)
        val sx = (src.width - side) / 2
        val sy = (src.height - side) / 2
        c.drawBitmap(src, Rect(sx, sy, sx + side, sy + side), rect, paint)
        c.restore()
        return out
    }
}
