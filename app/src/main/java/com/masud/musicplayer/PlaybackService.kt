package com.masud.musicplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.service.media.MediaBrowserService
import android.view.KeyEvent
import java.util.concurrent.Executors

/**
 * Foreground playback service and media browser.
 *
 *  - keeps playback alive with the screen locked and shows the media notification;
 *  - exposes a MediaSession with large artwork, seek support, Bluetooth and lock screen
 *    controls, and headset multi-click (1 = play/pause, 2 = next, 3 = previous);
 *  - extends the framework MediaBrowserService so Android Auto can browse songs, albums,
 *    artists and playlists with no extra library;
 *  - handles Android 14/15 foreground service rules and logs unexpected errors safely.
 */
class PlaybackService : MediaBrowserService() {

    companion object {
        const val ACTION_PLAY_PAUSE = "com.masud.musicplayer.PLAY_PAUSE"
        const val ACTION_NEXT = "com.masud.musicplayer.NEXT"
        const val ACTION_PREV = "com.masud.musicplayer.PREV"
        const val ACTION_STOP = "com.masud.musicplayer.STOP"
        // v4.0.0: favorite / unfavorite the playing song from the notification.
        const val ACTION_LIKE = "com.masud.musicplayer.LIKE"
        private const val CHANNEL_ID = "playback"
        private const val NOTIF_ID = 1
        private const val ROOT_ID = "root"
    }

    private lateinit var session: MediaSession
    private lateinit var notifier: NotificationManager
    private val handler = Handler(Looper.getMainLooper())
    private val mainHandler = handler
    private val artWorker = Executors.newSingleThreadExecutor()

    private var artSongId: Long = -1L
    private var artBitmap: Bitmap? = null

    private var clickCount = 0
    private val clickRun = Runnable {
        val c = clickCount
        clickCount = 0
        try {
            when {
                c <= 1 -> Player.toggle()
                c == 2 -> Player.next()
                else -> Player.previous()
            }
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "headset click")
        }
    }

    private val listener: () -> Unit = { refresh() }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) Player.pause()
        }
    }

    override fun onCreate() {
        super.onCreate()
        try {
            Player.init(this)
            AudioFx.init(this)
            notifier = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                notifier.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Playback", NotificationManager.IMPORTANCE_LOW)
                )
            }

            session = MediaSession(this, "MusicPlayer")
            session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            session.setCallback(object : MediaSession.Callback() {
                override fun onPlay() = Player.play()
                override fun onPause() = Player.pause()
                override fun onStop() = Player.pause()
                override fun onSkipToNext() = Player.next()
                override fun onSkipToPrevious() = Player.previous()
                override fun onSeekTo(pos: Long) = Player.seekTo(pos.toInt())
                override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
                    playFromMediaId(mediaId)
                }

                override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                    val event = try {
                        @Suppress("DEPRECATION")
                        mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                    } catch (_: Throwable) {
                        null
                    }
                    if (event != null && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        when (event.keyCode) {
                            KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_BUTTON_1 -> {
                                clickCount++
                                handler.removeCallbacks(clickRun)
                                handler.postDelayed(clickRun, 380L)
                                return true
                            }
                            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                Player.toggle()
                                return true
                            }
                            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                                Player.next()
                                return true
                            }
                            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                                Player.previous()
                                return true
                            }
                        }
                    }
                    return super.onMediaButtonEvent(mediaButtonIntent)
                }
            })
            session.setSessionActivity(
                PendingIntent.getActivity(
                    this, 0,
                    Intent(this, NowPlayingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            session.isActive = true
            setSessionToken(session.sessionToken)

            val noisyFilter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(noisyReceiver, noisyFilter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(noisyReceiver, noisyFilter)
            }
            Player.addListener(listener)
        } catch (t: Throwable) {
            CrashLog.write(applicationContext, Thread.currentThread(), t, "PLAYBACK SERVICE")
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            // Must be foreground quickly after startForegroundService().
            startForegroundCompat(buildNotification(Player.current))
            when (intent?.action) {
                ACTION_PLAY_PAUSE -> Player.toggle()
                ACTION_NEXT -> Player.next()
                ACTION_PREV -> Player.previous()
                ACTION_STOP -> Player.pause()
                ACTION_LIKE -> {
                    val song = Player.current
                    if (song != null) {
                        val nowFav = try {
                            UserData.toggleFavorite(this, song.id)
                        } catch (_: Throwable) {
                            false
                        }
                        lastNotifiedSongId = -1L
                        try {
                            android.widget.Toast.makeText(
                                this,
                                if (nowFav) "Added to favorites" else "Removed from favorites",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                    }
                }
            }
            refresh()
        } catch (t: Throwable) {
            CrashLog.write(applicationContext, Thread.currentThread(), t, "PLAYBACK SERVICE")
            try {
                stopForegroundCompat()
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private var lastNotifiedSongId: Long = -1L
    private var lastNotifiedPlaying: Boolean? = null

    /** v3.0.0: keeps the lock-screen and Bluetooth progress bar in step with the song. */
    private val stateTicker = object : Runnable {
        override fun run() {
            try {
                val song = Player.current
                if (song != null && Player.wantsPlay) {
                    pushPlaybackState()
                    handler.postDelayed(this, 1000L)
                }
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
    }

    private fun pushPlaybackState() {
        try {
            val state = if (Player.wantsPlay) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            session.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(
                        PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
                            PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO or
                            PlaybackState.ACTION_STOP
                    )
                    .setState(state, Player.position.toLong(), if (Player.wantsPlay) 1f else 0f)
                    .build()
            )
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun refresh() {
        try {
            val song = Player.current
            if (song == null) {
                stopForegroundCompat()
                stopSelf()
                return
            }
            if (artSongId != song.id) {
                artSongId = song.id
                artBitmap = null
                val uri = song.artworkUri
                val id = song.id
                artWorker.execute {
                    val bmp = try {
                        Artwork.decode(this, uri, 320)
                    } catch (_: Throwable) {
                        null
                    }
                    mainHandler.post {
                        if (Player.current?.id == id) {
                            artBitmap = bmp
                            lastNotifiedSongId = -1L
                            refresh()
                        }
                    }
                }
            }
            pushSession(song)
            val playing = Player.wantsPlay
            // v3.0.0: progress ticker for the lock screen (only while music plays).
            handler.removeCallbacks(stateTicker)
            if (playing) handler.postDelayed(stateTicker, 1000L)
            // Notification updates are also binder calls: only re-post when something changed.
            if (lastNotifiedSongId == song.id && lastNotifiedPlaying == playing) return
            lastNotifiedSongId = song.id
            lastNotifiedPlaying = playing
            try {
                notifier.notify(NOTIF_ID, buildNotification(song))
            } catch (_: SecurityException) {
                // Android 13+ without the notification permission: playback still works.
            }
            BaseWidgetProvider.updateAll(this)
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "service refresh")
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun pushSession(song: Song) {
        val meta = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, song.uiTitle)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, song.uiArtist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, song.uiAlbum)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, song.durationMs)
        val bmp = artBitmap
        if (bmp != null && artSongId == song.id) {
            meta.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bmp)
            meta.putBitmap(MediaMetadata.METADATA_KEY_ART, bmp)
        }
        session.setMetadata(meta.build())
        val state = if (Player.wantsPlay) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
                        PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO or
                        PlaybackState.ACTION_STOP
                )
                .setState(state, Player.position.toLong(), if (Player.wantsPlay) 1f else 0f)
                .build()
        )
    }

    private fun buildNotification(song: Song?): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, NowPlayingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val playing = Player.wantsPlay
        builder
            .setSmallIcon(R.drawable.ic_music)
            .setContentTitle(song?.uiTitle ?: "MUSIC PLAYER")
            .setContentText(song?.uiArtist?.takeIf { it.isNotBlank() } ?: "Pick a song from your library")
            .setContentIntent(open)
            .setOngoing(playing)
            .setColor(ThemeManager.notificationAccent(this))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(R.drawable.ic_prev, "Previous", actionIntent(ACTION_PREV, 1))
            .addAction(
                if (playing) R.drawable.ic_pause else R.drawable.ic_play,
                if (playing) "Pause" else "Play",
                actionIntent(ACTION_PLAY_PAUSE, 2)
            )
            .addAction(R.drawable.ic_next, "Next", actionIntent(ACTION_NEXT, 3))
            .addAction(
                R.drawable.ic_heart,
                if (song != null && isFavoriteSong(song)) "Unfavorite" else "Favorite",
                actionIntent(ACTION_LIKE, 4)
            )
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        val bmp = artBitmap
        if (bmp != null && song != null && artSongId == song.id) {
            builder.setLargeIcon(bmp)
        }
        return builder.build()
    }

    private fun isFavoriteSong(song: Song): Boolean = try {
        UserData.isFavorite(this, song.id)
    } catch (_: Throwable) {
        false
    }

    private fun actionIntent(action: String, code: Int): PendingIntent {
        val intent = Intent(this, PlaybackService::class.java).setAction(action)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        // v3.0.0: on Android 8+ a notification action must start the service through
        // getForegroundService, otherwise tapping Play on a stopped app can be refused.
        return if (Build.VERSION.SDK_INT >= 26) PendingIntent.getForegroundService(this, code, intent, flags)
        else PendingIntent.getService(this, code, intent, flags)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing after the app is swiped away; stop only when idle.
        if (!Player.wantsPlay) stopSelf()
    }

    // ---- MediaBrowserService (Android Auto basic browsing without extra libraries) ----

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot {
        return BrowserRoot(ROOT_ID, null)
    }

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        try {
            result.detach()
            result.sendResult(buildChildren(parentId))
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "browser children")
            try {
                result.sendResult(mutableListOf())
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
    }

    private fun buildChildren(parentId: String): MutableList<MediaBrowser.MediaItem> {
        val out = ArrayList<MediaBrowser.MediaItem>()
        when {
            parentId == ROOT_ID -> {
                out.add(browserItem("songs", "Songs", "All songs"))
                out.add(browserItem("albums", "Albums", "Browse by album"))
                out.add(browserItem("artists", "Artists", "Browse by artist"))
                out.add(browserItem("playlists", "Playlists", "Favorites and playlists"))
            }
            parentId == "songs" -> {
                LibraryRepository.songs.take(500).forEach { out.add(songItem(it)) }
            }
            parentId == "albums" -> {
                LibraryRepository.albumGroups().forEach { g ->
                    out.add(browserItem("album:" + g.key, g.title, g.subtitle))
                }
            }
            parentId == "artists" -> {
                LibraryRepository.artistGroups().forEach { g ->
                    out.add(browserItem("artist:" + g.key, g.title, g.subtitle))
                }
            }
            parentId == "playlists" -> {
                out.add(browserItem("plist:favorites", "Favorites", "${UserData.favorites(this).size} songs"))
                UserData.playlists(this).forEach { p ->
                    out.add(browserItem("plist:" + p.id, p.name, "${p.songIds.size} songs"))
                }
            }
            parentId.startsWith("album:") -> {
                val key = parentId.removePrefix("album:")
                LibraryRepository.albumGroups().firstOrNull { it.key == key }?.let { g ->
                    LibraryRepository.songsFor(g.songIds).forEach { out.add(songItem(it)) }
                }
            }
            parentId.startsWith("artist:") -> {
                val key = parentId.removePrefix("artist:")
                LibraryRepository.artistGroups().firstOrNull { it.key == key }?.let { g ->
                    LibraryRepository.songsFor(g.songIds).forEach { out.add(songItem(it)) }
                }
            }
            parentId.startsWith("plist:") -> {
                val id = parentId.removePrefix("plist:")
                val ids = if (id == "favorites") UserData.favorites(this)
                else UserData.playlists(this).firstOrNull { it.id == id }?.songIds ?: emptyList()
                LibraryRepository.songsFor(ids).forEach { out.add(songItem(it)) }
            }
        }
        return out
    }

    private fun songItem(song: Song): MediaBrowser.MediaItem {
        val desc = android.media.MediaDescription.Builder()
            .setMediaId("song:" + song.id)
            .setTitle(song.uiTitle)
            .setSubtitle(song.uiArtist)
            .build()
        return MediaBrowser.MediaItem(desc, MediaBrowser.MediaItem.FLAG_PLAYABLE)
    }

    private fun browserItem(id: String, title: String, subtitle: String): MediaBrowser.MediaItem {
        val desc = android.media.MediaDescription.Builder()
            .setMediaId(id)
            .setTitle(title)
            .setSubtitle(subtitle)
            .build()
        return MediaBrowser.MediaItem(desc, MediaBrowser.MediaItem.FLAG_BROWSABLE)
    }

    private fun playFromMediaId(mediaId: String?) {
        try {
            val id = mediaId ?: return
            if (!id.startsWith("song:")) return
            val songId = id.removePrefix("song:").toLongOrNull() ?: return
            val song = LibraryRepository.songById(songId)
            if (song == null) {
                LibraryRepository.refresh(this)
                return
            }
            Player.init(this)
            Player.playManual(this, song, LibraryRepository.songs)
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "play from media id")
        }
    }

    override fun onBind(intent: Intent): IBinder? {
        // MediaBrowserService's binder serves both startService and browser clients.
        return try {
            super.onBind(intent)
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "service onBind")
            null
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(clickRun)
        handler.removeCallbacks(stateTicker)
        Player.removeListener(listener)
        // Release every AudioEffect with the service so no effect instance leaks.
        try {
            AudioFx.detach()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try {
            unregisterReceiver(noisyReceiver)
        } catch (e: IllegalArgumentException) {
            // harmless: optional call, failure is safe to ignore
        }
        try {
            session.isActive = false
            session.release()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        super.onDestroy()
    }
}
