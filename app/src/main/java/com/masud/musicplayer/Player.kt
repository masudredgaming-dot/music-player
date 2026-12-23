package com.masud.musicplayer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * Playback engine built on the framework MediaPlayer. It lives in the app process.
 * PlaybackService keeps it running in the foreground and shows the notification.
 *
 * v1.8 rules:
 *  - Unfav (blocked) songs never start automatically. Only playManual() can start one,
 *    and after it ends playback moves to the next allowed song.
 *  - Effects attach only after a prepared player exists, and every media call is guarded.
 *  - Fade in on play, fade out on pause and stop, optional crossfade or gapless between
 *    tracks, sleep timer that fades out, per-song speed/pitch memory and ReplayGain.
 */
object Player {

    const val REPEAT_OFF = 0
    const val REPEAT_ALL = 1
    const val REPEAT_ONE = 2

    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val gainWorker = Executors.newSingleThreadExecutor()

    private var sleepDeadlineMs: Long = 0L
    private var sleepStopRunnable: Runnable? = null
    private var sleepFadeRunnable: Runnable? = null
    private var sleepMode: Int = SleepTimerMath.MODE_OFF
    private var abRange: AbRepeatMath.Range = AbRepeatMath.Range()
    private var lastTickAt: Long = 0L
    private var listenAccumMs: Long = 0L
    private var tickCounter: Int = 0

    private var appContext: Context? = null
    private var audio: AudioManager? = null
    private var media: MediaPlayer? = null
    private var mediaReady = false
    private var ended = false
    private var resumeAfterDuck = false
    private var duckFactor = 1f
    private var fadeFactor = 1f
    private var fadeAnim: ValueAnimator? = null

    // Crossfade (two players, short overlap).
    private var outgoing: MediaPlayer? = null
    private var outgoingFactor = 0f
    private var crossfadePlayer: MediaPlayer? = null
    private var crossfading = false
    private var crossfadeAnim: ValueAnimator? = null
    private val crossfadeTicker = object : Runnable {
        override fun run() {
            if (!wantsPlay || !mediaReady || ended) return
            if (!crossfadeOn() || crossfading) return
            val remaining = duration - position
            if (remaining in 1..1400 && current != null) {
                val nextPos = nextAutoPos(orderPos)
                if (nextPos >= 0) startCrossfade(nextPos)
            }
            mainHandler.postDelayed(this, 220L)
        }
    }

    // Gapless (MediaPlayer.setNextMediaPlayer).
    private var nextPlayer: MediaPlayer? = null
    private var nextPlayerReady = false
    private var gaplessNextPos = -1

    // Live adjustments remembered across songs and applied to every new MediaPlayer.
    private var speed = 1f
    private var pitch = 1f
    private var balance = 0f
    private var lastSoundSongId = -1L

    /** v5.0.0: one lock owns queue and order. UI and service read immutable snapshots. */
    private val queueLock = Any()
    private var queue: MutableList<Song> = mutableListOf()
    private var order: MutableList<Int> = mutableListOf()   // queue indexes in play order
    private var orderPos = -1
    private var errorSkips = 0

    @Volatile var shuffle = false
        private set
    @Volatile var repeat = REPEAT_OFF
        private set
    @Volatile var wantsPlay = false
        private set

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        try {
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> pause()
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    resumeAfterDuck = wantsPlay
                    pause()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    duckFactor = 0.2f
                    applyVolume()
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    duckFactor = 1f
                    applyVolume()
                    if (resumeAfterDuck) {
                        resumeAfterDuck = false
                        play()
                    }
                }
                else -> Unit
            }
        } catch (t: Throwable) {
            CrashLog.handled(appContext, t, "audio focus")
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            outputChanged()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            outputChanged()
        }
    }

    private fun outputChanged() {
        val ctx = appContext ?: return
        try {
            AudioFx.onOutputChanged(ctx)
        } catch (t: Throwable) {
            CrashLog.handled(ctx, t, "output profile")
        }
        changed()
    }

    // ---- sleep timer with fade out ----

    /** Pause playback after the requested number of minutes, fading out before it stops. */
    fun setSleepTimer(minutes: Int) {
        cancelSleepTimer()
        if (minutes <= 0) return
        val ctx = appContext ?: return
        sleepMode = SleepTimerMath.modeForMinutes(minutes)
        val totalMs = minutes * 60_000L
        sleepDeadlineMs = android.os.SystemClock.elapsedRealtime() + totalMs
        val fadeMs = SleepTimerMath.fadeMs(totalMs, UserData.optBool(ctx, UserData.OPT_SLEEP_FADE, true))
        if (fadeMs > 0) {
            val fadeTask = Runnable {
                sleepFadeRunnable = null
                fadeTo(0f, fadeMs) {
                    if (sleepMode == SleepTimerMath.MODE_TIME) pause()
                }
            }
            sleepFadeRunnable = fadeTask
            mainHandler.postDelayed(fadeTask, SleepTimerMath.delayBeforeFade(totalMs, fadeMs))
        }
        val stopTask = Runnable {
            sleepStopRunnable = null
            sleepDeadlineMs = 0L
            sleepMode = SleepTimerMath.MODE_OFF
            fadeAnim?.cancel()
            fadeFactor = 1f
            pause()
            changed()
        }
        sleepStopRunnable = stopTask
        mainHandler.postDelayed(stopTask, totalMs)
        changed()
    }

    /** v3.0.0: stop when the current song ends. */
    fun setSleepEndOfSong() {
        cancelSleepTimer()
        sleepMode = SleepTimerMath.MODE_END_OF_SONG
        changed()
    }

    /** v3.0.0: stop when the queue has no more songs. */
    fun setSleepEndOfQueue() {
        cancelSleepTimer()
        sleepMode = SleepTimerMath.MODE_END_OF_QUEUE
        changed()
    }

    fun cancelSleepTimer() {
        sleepStopRunnable?.let { mainHandler.removeCallbacks(it) }
        sleepFadeRunnable?.let { mainHandler.removeCallbacks(it) }
        sleepStopRunnable = null
        sleepFadeRunnable = null
        sleepDeadlineMs = 0L
        sleepMode = SleepTimerMath.MODE_OFF
        fadeAnim?.cancel()
        fadeAnim = null
        if (fadeFactor < 1f) {
            fadeFactor = 1f
            applyVolume()
        }
        changed()
    }

    fun sleepTimerRemainingMs(): Long =
        (sleepDeadlineMs - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)

    fun sleepMode(): Int = sleepMode

    fun hasSleepTimer(): Boolean = sleepMode != SleepTimerMath.MODE_OFF

    /** Stops at the end of the song or queue with the same fade as the minute timer. */
    private fun sleepFinishNow() {
        sleepMode = SleepTimerMath.MODE_OFF
        sleepDeadlineMs = 0L
        sleepStopRunnable?.let { mainHandler.removeCallbacks(it) }
        sleepFadeRunnable?.let { mainHandler.removeCallbacks(it) }
        sleepStopRunnable = null
        sleepFadeRunnable = null
        val ctx = appContext
        val fadeOn = ctx != null && UserData.optBool(ctx, UserData.OPT_SLEEP_FADE, true)
        if (fadeOn) fadeTo(0f, 4000L) { pause() } else pause()
        changed()
    }

    // ---- v3.0.0 A-B repeat ----

    fun abRange(): AbRepeatMath.Range = abRange

    /** One tap: off -> A -> B (loop active) -> off. Returns the message for the snackbar. */
    fun abCycle(): String {
        if (current == null || !mediaReady) return "Play a song first"
        val (next, msg) = AbRepeatMath.cycle(abRange, position.toLong(), duration.toLong())
        abRange = next
        changed()
        return msg
    }

    fun abClear() {
        if (abRange == AbRepeatMath.Range()) return
        abRange = AbRepeatMath.Range()
        changed()
    }

    // ---- v3.0.0 resume memory ----

    /** Saves the position of a long track so it can continue later. */
    fun saveResumeNow() {
        val ctx = appContext ?: return
        val song = current ?: return
        if (!UserData.resumeLongTracks(ctx)) return
        val saved = ResumeMath.positionToSave(duration.toLong(), position.toLong())
        if (saved >= 0L) UserData.saveResumePosition(ctx, song.id, saved)
    }

    /** Starts the current song from 0:00 and forgets its resume point. */
    fun startFromBeginning() {
        val ctx = appContext
        current?.let { if (ctx != null) UserData.clearResumePosition(ctx, it.id) }
        seekTo(0)
    }

    /** True when the current long track will continue from a saved spot after play. */
    fun resumePreviewMs(): Long {
        val ctx = appContext ?: return 0L
        val song = current ?: return 0L
        if (!UserData.resumeLongTracks(ctx)) return 0L
        val saved = UserData.resumePosition(ctx, song.id)
        if (saved <= 0L) return 0L
        val dur = if (duration > 0) duration.toLong() else song.durationMs
        return ResumeMath.resumePosition(dur, saved)
    }

    // ---- v3.0.0 queue helpers ----

    /** Adds a song after the last queued song. */
    fun enqueueLast(context: Context, song: Song) {
        init(context)
        if (isBlocked(song)) {
            appContext?.toast("This song is in Unfav. Remove it from Unfav to queue it.")
            return
        }
        if (queue.isEmpty()) {
            playManual(context, song, listOf(song))
            return
        }
        val cur = currentQueueIndex()
        queue.add(song)
        rebuildOrder(cur, true)
        changed()
    }

    /** Removes every queued song except the one playing. Returns the number removed. */
    fun clearUpcoming(): Int {
        var removed = 0
        try {
            while (true) {
                val cur = currentQueueIndex()
                val idx = queue.indices.firstOrNull { it != cur } ?: break
                if (!removeFromQueue(idx)) break
                removed++
            }
        } catch (t: Throwable) {
            CrashLog.handled(appContext, t, "queue clear")
        }
        changed()
        return removed
    }

    /** Time left in the current song plus every song after it in the play order. */
    fun remainingQueueMs(): Long {
        var ms = (duration - position).coerceAtLeast(0).toLong()
        for (i in orderPos + 1 until order.size) {
            val song = queue.getOrNull(order.getOrElse(i) { -1 })
            if (song != null && !isBlocked(song)) ms += song.durationMs.coerceAtLeast(0L)
        }
        return ms
    }

    // ---- v4.0.0 Auto DJ: keep the music going when the queue ends ----

    /**
     * Appends similar songs to the end of the queue: same artist first, then same album,
     * then favorites, then anything else. Blocked (Unfav) songs are skipped. The seed is
     * [seed] or the current song. Returns how many songs were added.
     */
    fun extendQueueWithSimilar(limit: Int = AutoDjMath.DEFAULT_BATCH, seed: Song? = null): Int {
        synchronized(queueLock) {
        return try {
            val ctx = appContext ?: return 0
            val cur = seed ?: current ?: return 0
            val all = LibraryRepository.songs
            if (all.isEmpty() || queue.isEmpty()) return 0
            val avoid = HashSet<Long>()
            for (s in queue) avoid.add(s.id)
            avoid.add(cur.id)
            val tracks = all.map { AutoDjMath.Track(it.id, it.artist, it.album, isBlocked(it)) }
            val seedTrack = AutoDjMath.Track(cur.id, cur.artist, cur.album, false)
            val ids = AutoDjMath.nextBatch(seedTrack, tracks, avoid, UserData.favorites(ctx).toSet(), limit)
            val addedSongs = ArrayList<Song>()
            for (id in ids) {
                val s = all.firstOrNull { it.id == id } ?: continue
                if (isBlocked(s)) continue
                if (queue.none { it.id == s.id }) addedSongs.add(s)
            }
            if (addedSongs.isEmpty()) return 0
            queue.addAll(addedSongs)
            rebuildOrder(currentQueueIndex(), true)
            changed()
            addedSongs.size
        } catch (t: Throwable) {
            CrashLog.handled(appContext, t, "auto dj")
            0
        }
    
        }}

    /** "Play similar (Auto DJ)": plays [song] and fills the queue with similar songs. */
    fun playRadio(context: Context, song: Song) {
        init(context)
        val ctx = appContext ?: return
        if (isBlocked(song)) playManual(ctx, song, listOf(song)) else playList(ctx, listOf(song), 0, false)
        val added = extendQueueWithSimilar(10, song)
        ctx.toast(if (added > 0) "Auto DJ added $added similar songs" else "No more similar songs to add")
    }

    // ---- v3.0.0 light play ticker: A-B loop, resume save, listening stats ----

    private val playTicker = object : Runnable {
        override fun run() {
            if (!wantsPlay) return
            try {
                if (abRange.isActive && mediaReady) {
                    if (AbRepeatMath.shouldLoop(abRange, position.toLong())) {
                        try {
                            media?.seekTo(abRange.aMs.toInt())
                        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                    }
                }
                val now = android.os.SystemClock.elapsedRealtime()
                val delta = if (lastTickAt > 0L) (now - lastTickAt).coerceIn(0L, 2000L) else 0L
                lastTickAt = now
                if (delta > 0L && mediaReady) {
                    val ctx = appContext
                    if (ctx != null) {
                        listenAccumMs += delta
                        if (listenAccumMs >= 5000L) {
                            StatsStore.addListening(ctx, listenAccumMs)
                            listenAccumMs = 0L
                        }
                    }
                }
                tickCounter++
                if (tickCounter % 20 == 0) saveResumeNow()
            } catch (t: Throwable) {
                CrashLog.handled(appContext, t, "play ticker")
            }
            mainHandler.postDelayed(this, 250L)
        }
    }

    private fun startPlayTicker() {
        mainHandler.removeCallbacks(playTicker)
        lastTickAt = android.os.SystemClock.elapsedRealtime()
        mainHandler.postDelayed(playTicker, 250L)
    }

    private fun stopPlayTicker(flushStats: Boolean = true) {
        mainHandler.removeCallbacks(playTicker)
        lastTickAt = 0L
        if (flushStats) {
            val ctx = appContext
            if (ctx != null && listenAccumMs > 0L) {
                StatsStore.addListening(ctx, listenAccumMs)
                StatsStore.flush(ctx)
            }
            listenAccumMs = 0L
        }
    }

    fun init(context: Context) {
        if (appContext == null) {
            synchronized(this) {
                if (appContext == null) {
                    val app = context.applicationContext
                    appContext = app
                    try {
                        audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        audio?.registerAudioDeviceCallback(deviceCallback, mainHandler)
                    } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                    AudioFx.init(app)
                    StatsStore.init(app)
                    UserData.refreshEffects(app)
                    try {
                        AudioFx.onOutputChanged(app)
                    } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                    // Restore the saved live adjustments for the next song.
                    speed = AudioFx.playbackSpeed.coerceIn(0.5f, 2f)
                    pitch = AudioFx.playbackPitch.coerceIn(0.5f, 2f)
                    balance = AudioFx.playbackBalance.coerceIn(-1f, 1f)
                }
            }
        }
    }

    fun addListener(listener: () -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun changed() {
        listeners.forEach {
            try {
                it()
            } catch (t: Throwable) {
                CrashLog.handled(appContext, t, "player listener")
            }
        }
    }

    /** Lets theme code repaint after the album accent changes. */
    fun notifyThemeChanged() = changed()

    val current: Song?
        get() = synchronized(queueLock) { queue.getOrNull(order.getOrElse(orderPos) { -1 }) }

    /** Read-only copy of the play order for UI and service code. */
    fun orderSnapshot(): List<Int> = synchronized(queueLock) { order.toList() }

    /** Audio session of the live MediaPlayer, or 0 when nothing is prepared. */
    val audioSessionId: Int
        get() = try {
            if (mediaReady) media?.audioSessionId ?: 0 else 0
        } catch (_: Throwable) {
            0
        }

    fun currentQueueIndex(): Int = synchronized(queueLock) { order.getOrElse(orderPos) { -1 } }

    fun queueSnapshot(): List<Song> = synchronized(queueLock) { queue.toList() }

    val position: Int
        get() = try {
            if (mediaReady) media?.currentPosition ?: 0 else 0
        } catch (e: Throwable) {
            0
        }

    val duration: Int
        get() = try {
            if (mediaReady) media?.duration ?: 0 else 0
        } catch (e: Throwable) {
            0
        }

    // ---- unfav helpers ----

    private fun isBlocked(song: Song?): Boolean {
        val ctx = appContext ?: return false
        if (song == null) return false
        return try {
            UserData.isUnfav(ctx, song.id)
        } catch (_: Throwable) {
            false
        }
    }

    private fun isBlockedIndex(index: Int): Boolean =
        isBlocked(queue.getOrNull(index))

    private fun isCurrent(id: Long?): Boolean = id != null && current?.id == id

    /**
     * Called after a song is added to or removed from Unfav. Blocked songs are dropped
     * from the queue; the playing song stays even when it is blocked (manual play).
     */
    fun onUnfavChanged() {
        synchronized(queueLock) {
        if (queue.isEmpty()) {
            changed()
            return
        }
        val cur = currentQueueIndex()
        val keepSong = queue.getOrNull(cur)
        val removedBefore = queue.take(if (cur in queue.indices) cur else 0).count { isBlocked(it) }
        val filtered = ArrayList<Song>(queue.size)
        queue.forEachIndexed { i, s ->
            if (i == cur || !isBlocked(s)) filtered.add(s)
        }
        if (filtered.isEmpty()) {
            changed()
            return
        }
        queue = filtered
        val newCur = (cur - removedBefore).coerceIn(0, queue.lastIndex).let { idx ->
            if (keepSong != null && queue.getOrNull(idx)?.id != keepSong.id) {
                queue.indexOfFirst { it.id == keepSong.id }.coerceAtLeast(0)
            } else idx
        }
        rebuildOrder(newCur, true)
        changed()
    
        }}

    // ---- queue setup ----

    /** Automatic play (Play all, Shuffle, album/artist/folder, playlist). Skips Unfav. */
    fun playList(context: Context, songs: List<Song>, start: Int, shuffleOn: Boolean) {
        if (songs.isEmpty()) return
        init(context)
        val ctx = appContext ?: return
        val chosen = songs.getOrNull(start.coerceIn(0, songs.lastIndex))
        val allowed = songs.filter { !isBlocked(it) }
        if (allowed.isEmpty()) {
            ctx.toast("All songs here are in Unfav. Tap one song to play it manually.")
            return
        }
        val startIndex = if (chosen != null) {
            val i = allowed.indexOfFirst { it.id == chosen.id }
            if (i >= 0) i else {
                // The tapped song was blocked: start from the next allowed song after it.
                val originalPos = songs.indexOfFirst { it.id == chosen.id }
                val nextAllowed = songs.drop(originalPos + 1).firstOrNull { !isBlocked(it) }
                if (nextAllowed != null) allowed.indexOfFirst { it.id == nextAllowed.id }.coerceAtLeast(0)
                else 0
            }
        } else 0
        startQueue(allowed, startIndex, shuffleOn)
        if (allowed.size != songs.size) ctx.toast("Unfav songs are skipped")
    }

    /** Manual tap on one exact song. A blocked song plays once, then allowed songs follow. */
    fun playManual(context: Context, song: Song, contextSongs: List<Song>) {
        init(context)
        val ctx = appContext ?: return
        val blocked = isBlocked(song)
        if (!blocked) {
            val base = if (contextSongs.any { it.id == song.id }) contextSongs else listOf(song) + contextSongs
            playList(context, base, base.indexOfFirst { it.id == song.id }.coerceAtLeast(0), false)
            return
        }
        val rest = contextSongs.filter { it.id != song.id && !isBlocked(it) }
        val list = listOf(song) + rest
        startQueue(list, 0, shuffle)
        ctx.toast("Playing this Unfav song once. Next songs skip Unfav.")
    }

    private fun startQueue(songs: List<Song>, startIndex: Int, shuffleOn: Boolean) {
        synchronized(queueLock) {
        queue = songs.toMutableList()
        shuffle = shuffleOn
        errorSkips = 0
        val idx = startIndex.coerceIn(0, queue.lastIndex)
        rebuildOrder(idx, isBlockedIndex(idx))
        loadAndPlay(true)
    
        }}

    fun enqueueNext(context: Context, song: Song) {
        synchronized(queueLock) {
        init(context)
        if (isBlocked(song)) {
            appContext?.toast("This song is in Unfav. Remove it from Unfav to queue it.")
            return
        }
        if (queue.isEmpty()) {
            playManual(context, song, listOf(song))
            return
        }
        val cur = currentQueueIndex()
        queue.add((cur + 1).coerceIn(0, queue.size), song)
        rebuildOrder(cur, true)
        changed()
    
        }}

    private fun rebuildOrder(keep: Int, allowBlockedKeep: Boolean = false) {
        synchronized(queueLock) {
        val validKeep = if (keep in queue.indices && (allowBlockedKeep || !isBlockedIndex(keep))) keep else -1
        if (shuffle) {
            val rest = queue.indices.filter { it != validKeep && !isBlockedIndex(it) }.shuffled()
            val head = if (validKeep >= 0) listOf(validKeep) else emptyList()
            order = (head + rest).toMutableList()
        } else {
            order = queue.indices.filter { it == validKeep || !isBlockedIndex(it) }.toMutableList()
        }
        orderPos = order.indexOf(validKeep)
    
        }}

    fun toggleShuffle() {
        synchronized(queueLock) {
        val cur = currentQueueIndex()
        shuffle = !shuffle
        rebuildOrder(cur, true)
        changed()
    
        }}

    fun cycleRepeat() {
        repeat = (repeat + 1) % 3
        changed()
    }

    fun jumpTo(queueIndex: Int) {
        synchronized(queueLock) {
        val pos = order.indexOf(queueIndex)
        if (pos < 0) return
        saveResumeNow()
        orderPos = pos
        loadAndPlay(true)
    
        }}

    /** The playing song cannot be removed. Returns false when refused. */
    fun removeFromQueue(queueIndex: Int): Boolean {
        synchronized(queueLock) {
        if (queueIndex !in queue.indices || queueIndex == currentQueueIndex()) return false
        val cur = currentQueueIndex()
        queue.removeAt(queueIndex)
        val newCur = if (queueIndex < cur) cur - 1 else cur
        rebuildOrder(newCur, true)
        changed()
        return true
    
        }}

    fun moveInQueue(from: Int, to: Int) {
        synchronized(queueLock) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        val cur = currentQueueIndex()
        val item = queue.removeAt(from)
        queue.add(to, item)
        val newCur = when {
            cur == from -> to
            from < cur && to >= cur -> cur - 1
            from > cur && to <= cur -> cur + 1
            else -> cur
        }
        rebuildOrder(newCur, true)
        changed()
    
        }}

    // ---- transport ----

    private fun loadAndPlay(autoPlay: Boolean) {
        val ctx = appContext ?: return
        val song = current ?: return
        releaseMedia()
        wantsPlay = autoPlay
        ended = false
        abRange = AbRepeatMath.Range()

        // Per-song auto reset (v2.3): a new song starts with normal sound unless a preset is picked.
        soundForSong(ctx, song)

        // Per-song speed and pitch memory, falling back to the saved global values.
        val override = AudioFx.songOverride(song.id)
        if (override != null) {
            speed = override[0].coerceIn(0.5f, 2f)
            pitch = override[1].coerceIn(0.5f, 2f)
        } else {
            speed = AudioFx.playbackSpeed.coerceIn(0.5f, 2f)
            pitch = AudioFx.playbackPitch.coerceIn(0.5f, 2f)
        }
        balance = AudioFx.playbackBalance.coerceIn(-1f, 1f)

        songStarted(ctx, song)

        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.setDataSource(ctx, song.uri)
            mp.setOnPreparedListener { p ->
                if (media !== p) return@setOnPreparedListener
                try {
                    mediaReady = true
                    errorSkips = 0
                    // Effects bind only now: the player is prepared and the session is real.
                    try {
                        AudioFx.attach(p.audioSessionId)
                    } catch (t: Throwable) {
                        CrashLog.handled(ctx, t, "AudioFx.attach")
                    }
                    applyPlaybackParams()
                    // v3.0.0 resume memory: long tracks continue from the saved spot.
                    try {
                        if (UserData.resumeLongTracks(ctx)) {
                            val resumeTo = ResumeMath.resumePosition(p.duration.toLong(), UserData.resumePosition(ctx, song.id))
                            if (resumeTo > 0L) p.seekTo(resumeTo.toInt())
                        }
                    } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                    if (wantsPlay) {
                        requestFocus()
                        fadeFactor = 0f
                        applyVolume()
                        try {
                            p.start()
                        } catch (t: Throwable) {
                            CrashLog.handled(ctx, t, "MediaPlayer.start")
                        }
                        fadeTo(1f, 260)
                        startPlayTicker()
                    } else {
                        fadeFactor = 1f
                        applyVolume()
                    }
                    scheduleNextPrep()
                    startCrossfadeLoop()
                    changed()
                } catch (t: Throwable) {
                    CrashLog.handled(ctx, t, "onPrepared")
                }
            }
            mp.setOnCompletionListener { p ->
                if (media !== p) return@setOnCompletionListener
                try {
                    onCompleted()
                } catch (t: Throwable) {
                    CrashLog.handled(ctx, t, "onCompletion")
                    stopAtEnd()
                }
            }
            mp.setOnErrorListener { p, what, extra ->
                if (media !== p) return@setOnErrorListener true
                try {
                    onMediaError(what, extra)
                } catch (t: Throwable) {
                    CrashLog.handled(ctx, t, "onError")
                }
                true
            }
            media = mp
            mp.prepareAsync()
        } catch (t: Throwable) {
            try { mp.reset() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            try { mp.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            if (media === mp) media = null
            mediaReady = false
            wantsPlay = false
            ctx.toast("Cannot play ${song.title}")
            CrashLog.handled(ctx, t, "loadAndPlay")
            stopAtEnd()
        }
        try {
            startService(ctx)
        } catch (_: Exception) { /* Playback UI stays usable if service start is restricted. */ }
        changed()
    }

    private fun soundForSong(ctx: Context, song: Song) {
        if (song.id == lastSoundSongId) return
        lastSoundSongId = song.id
        try {
            AudioFx.onSongStart(ctx)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun songStarted(ctx: Context, song: Song) {
        try {
            UserData.addRecent(ctx, song.id)
            UserData.incrementPlay(ctx, song.id)
            StatsStore.recordPlay(ctx, song.id)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        // ReplayGain lookup runs off the main thread.
        val id = song.id
        gainWorker.execute {
            val db = try {
                ReplayGain.readTrackGainDb(song.path)
            } catch (_: Throwable) {
                0f
            }
            if (current?.id == id) {
                try {
                    AudioFx.setReplayGain(db)
                } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            }
        }
        // Dynamic accent from the cover (when the option is on).
        try {
            DynamicAccent.apply(ctx, song)
        } catch (t: Throwable) {
            CrashLog.handled(ctx, t, "dynamic accent")
        }
    }

    private fun onMediaError(what: Int, extra: Int) {
        val ctx = appContext ?: return
        mediaReady = false
        cancelNextPrep()
        cancelCrossfade()
        if (errorSkips < 3 && queue.size > 1) {
            errorSkips++
            mainHandler.post {
                if (wantsPlay) {
                    if (!advance()) stopAtEnd()
                }
            }
        } else {
            ctx.toast("Cannot play this song")
            stopAtEnd()
        }
    }

    fun play() {
        val ctx = appContext ?: return
        if (current == null) return
        if (ended || media == null) {
            loadAndPlay(true)
            return
        }
        wantsPlay = true
        requestFocus()
        try {
            if (mediaReady && media?.isPlaying == false) {
                media?.start()
            }
        } catch (t: Throwable) {
            CrashLog.handled(ctx, t, "play")
        }
        if (mediaReady && fadeFactor < 1f) fadeTo(1f, 200)
        try {
            startService(ctx)
        } catch (_: Exception) {
            // harmless: optional call, failure is safe to ignore
        }
        scheduleNextPrep()
        startCrossfadeLoop()
        startPlayTicker()
        changed()
    }

    fun pause() {
        saveResumeNow()
        stopPlayTicker()
        wantsPlay = false
        mainHandler.removeCallbacks(crossfadeTicker)
        val mp = media
        if (mediaReady && mp != null) {
            try {
                if (mp.isPlaying) {
                    fadeTo(0f, 180) {
                        if (!wantsPlay) {
                            try {
                                if (mp.isPlaying) mp.pause()
                            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                        }
                    }
                }
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
        abandonFocus()
        changed()
    }

    fun toggle() {
        if (wantsPlay) pause() else play()
    }

    fun next() {
        if (current == null) return
        saveResumeNow()
        cancelNextPrep()
        cancelCrossfade()
        if (!advance()) stopAtEnd()
    }

    fun previous() {
        if (current == null) return
        if (position > 3000) {
            seekTo(0)
            return
        }
        saveResumeNow()
        cancelNextPrep()
        cancelCrossfade()
        var target = -1
        for (i in orderPos - 1 downTo 0) {
            if (!isBlockedIndex(order[i])) {
                target = i
                break
            }
        }
        if (target < 0 && repeat == REPEAT_ALL) {
            for (i in order.indices.reversed()) {
                if (i != orderPos && !isBlockedIndex(order[i])) {
                    target = i
                    break
                }
            }
        }
        if (target < 0) {
            seekTo(0)
            return
        }
        orderPos = target
        loadAndPlay(true)
    }

    fun seekTo(ms: Int) {
        if (!mediaReady) return
        val safe = if (duration > 0) ms.coerceIn(0, duration) else ms.coerceAtLeast(0)
        try {
            media?.seekTo(safe)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        changed()
    }

    /** Next position in the play order that is allowed and not the current song. */
    private fun nextAutoPos(fromPos: Int): Int {
        for (i in fromPos + 1 until order.size) {
            if (!isBlockedIndex(order[i])) return i
        }
        if (repeat == REPEAT_ALL) {
            for (i in order.indices) {
                if (i == fromPos) continue
                if (!isBlockedIndex(order[i])) return i
            }
        }
        return -1
    }

    private fun advance(): Boolean {
        if (queue.isEmpty()) return false
        val nextPos = nextAutoPos(orderPos)
        if (nextPos >= 0) {
            orderPos = nextPos
            loadAndPlay(true)
            return true
        }
        if (repeat == REPEAT_ALL) {
            rebuildOrder(-1)
            val first = nextAutoPos(-1)
            if (first >= 0) {
                orderPos = first
                loadAndPlay(true)
                return true
            }
        }
        return false
    }

    private     fun onCompleted() {
        val song = current
        // v3.0.0 sleep timer: stop at the end of this song or when the queue ends.
        if (SleepTimerMath.shouldStopAtSongEnd(sleepMode)) {
            sleepFinishNow()
            return
        }
        if (SleepTimerMath.shouldStopAtQueueEnd(sleepMode, nextAutoPos(orderPos) >= 0)) {
            sleepFinishNow()
            return
        }
        // The song finished: its resume point is no longer needed.
        song?.let { s -> appContext?.let { c -> UserData.clearResumePosition(c, s.id) } }
        if (repeat == REPEAT_ONE && song != null && !isBlocked(song)) {
            try {
                media?.seekTo(0)
                media?.start()
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            return
        }
        if (nextPlayerReady && promoteGapless()) return
        if (!advance()) {
            // v4.0.0 Auto DJ: when the queue ends and the switch is on, add similar songs and keep going.
            val ctx = appContext
            val autoDjOn = ctx != null && UserData.autoDj(ctx)
            if (AutoDjMath.shouldExtend(autoDjOn, repeat == REPEAT_ONE, song != null)) {
                if (extendQueueWithSimilar() > 0 && advance()) return
            }
            stopAtEnd()
        }
    }

    private fun stopAtEnd() {
        stopPlayTicker()
        wantsPlay = false
        ended = true
        mainHandler.removeCallbacks(crossfadeTicker)
        cancelNextPrep()
        val mp = media
        if (mp != null && mediaReady) {
            fadeTo(0f, 300) {
                try {
                    if (mp.isPlaying) mp.pause()
                } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            }
        }
        abandonFocus()
        changed()
    }

    private fun releaseMedia() {
        stopPlayTicker(flushStats = false)
        mainHandler.removeCallbacks(crossfadeTicker)
        cancelCrossfade()
        cancelNextPrep()
        fadeAnim?.cancel()
        fadeAnim = null
        fadeFactor = 1f
        try {
            AudioFx.detach()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try {
            media?.setOnCompletionListener(null)
            media?.setOnErrorListener(null)
            media?.setOnPreparedListener(null)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try {
            media?.release()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        media = null
        mediaReady = false
    }

    // ---- fade engine ----

    private fun fadeTo(target: Float, durationMs: Long, onEnd: (() -> Unit)? = null) {
        fadeAnim?.cancel()
        val start = fadeFactor
        if (durationMs <= 0 || start == target) {
            fadeFactor = target
            applyVolume()
            onEnd?.invoke()
            return
        }
        val anim = ValueAnimator.ofFloat(start, target)
        anim.duration = durationMs
        anim.addUpdateListener {
            fadeFactor = (it.animatedValue as Float).coerceIn(0f, 1f)
            applyVolume()
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                fadeFactor = target
                applyVolume()
                onEnd?.invoke()
            }
        })
        fadeAnim = anim
        anim.start()
    }

    // ---- gapless ----

    private fun gaplessOn(): Boolean =
        appContext?.let { UserData.optBool(it, UserData.OPT_GAPLESS, false) } ?: false

    private fun crossfadeOn(): Boolean =
        appContext?.let { UserData.optBool(it, UserData.OPT_CROSSFADE, true) } ?: true

    private fun scheduleNextPrep() {
        cancelNextPrep()
        val ctx = appContext ?: return
        if (!wantsPlay || !mediaReady || repeat == REPEAT_ONE) return
        if (crossfadeOn() || !gaplessOn()) return
        val nextPos = nextAutoPos(orderPos)
        if (nextPos < 0) return
        val nextSong = queue.getOrNull(order.getOrElse(nextPos) { -1 }) ?: return
        try {
            val np = MediaPlayer()
            np.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            np.setDataSource(ctx, nextSong.uri)
            np.setOnPreparedListener { p ->
                if (nextPlayer !== p) return@setOnPreparedListener
                try {
                    val cur = media
                    if (cur != null && mediaReady) {
                        cur.setNextMediaPlayer(p)
                        nextPlayerReady = true
                        gaplessNextPos = nextPos
                    }
                } catch (t: Throwable) {
                    CrashLog.handled(ctx, t, "gapless setNextMediaPlayer")
                    if (nextPlayer === p) cancelNextPrep()
                }
            }
            np.setOnCompletionListener { p ->
                if (media === p) {
                    try {
                        onCompleted()
                    } catch (t: Throwable) {
                        CrashLog.handled(ctx, t, "gapless completion")
                        stopAtEnd()
                    }
                }
            }
            np.setOnErrorListener { p, _, _ ->
                if (nextPlayer === p) cancelNextPrep()
                true
            }
            nextPlayer = np
            nextPlayerReady = false
            np.prepareAsync()
        } catch (t: Throwable) {
            CrashLog.handled(ctx, t, "gapless prepare")
            cancelNextPrep()
        }
    }

    private fun cancelNextPrep() {
        nextPlayerReady = false
        gaplessNextPos = -1
        val np = nextPlayer
        nextPlayer = null
        if (np != null) {
            try { np.setOnPreparedListener(null) } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            try { np.setOnErrorListener(null) } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            try { np.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
    }

    private fun promoteGapless(): Boolean {
        val ctx = appContext ?: return false
        val np = nextPlayer ?: return false
        if (!nextPlayerReady) return false
        val old = media
        val nextPos = gaplessNextPos
        nextPlayer = null
        nextPlayerReady = false
        gaplessNextPos = -1
        try {
            old?.setNextMediaPlayer(null)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try {
            old?.release()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        media = np
        mediaReady = true
        if (nextPos >= 0) orderPos = nextPos
        val song = current ?: return false
        try {
            AudioFx.attach(np.audioSessionId)
        } catch (t: Throwable) {
            CrashLog.handled(ctx, t, "AudioFx.attach gapless")
        }
        songStarted(ctx, song)
        soundForSong(ctx, song)
        applyPlaybackParams()
        fadeFactor = 1f
        applyVolume()
        try {
            if (!np.isPlaying) np.start()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        scheduleNextPrep()
        startCrossfadeLoop()
        changed()
        return true
    }

    // ---- crossfade ----

    private fun startCrossfadeLoop() {
        mainHandler.removeCallbacks(crossfadeTicker)
        if (wantsPlay && crossfadeOn()) mainHandler.postDelayed(crossfadeTicker, 300L)
    }

    private fun startCrossfade(nextPos: Int) {
        val ctx = appContext ?: return
        if (crossfading) return
        val cur = media ?: return
        if (!mediaReady) return
        val nextSong = queue.getOrNull(order.getOrElse(nextPos) { -1 }) ?: return
        crossfading = true
        try {
            val np = MediaPlayer()
            np.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            np.setDataSource(ctx, nextSong.uri)
            np.setOnPreparedListener { p ->
                if (crossfadePlayer !== p) return@setOnPreparedListener
                try {
                    crossfadePlayer = null
                    crossfading = false
                    // Old player becomes the outgoing one and fades out.
                    outgoing = media
                    outgoingFactor = 1f
                    try { outgoing?.setOnCompletionListener(null) } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                    try { outgoing?.setOnErrorListener(null) } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                    media = p
                    mediaReady = true
                    orderPos = nextPos
                    val song = current ?: return@setOnPreparedListener
                    try {
                        AudioFx.attach(p.audioSessionId)
                    } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                    songStarted(ctx, song)
                    soundForSong(ctx, song)
                    applyPlaybackParams()
                    fadeFactor = 0f
                    applyVolume()
                    try {
                        p.start()
                    } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                    runCrossfadeAnim()
                    changed()
                } catch (t: Throwable) {
                    CrashLog.handled(ctx, t, "crossfade prepared")
                    crossfading = false
                }
            }
            np.setOnCompletionListener { p ->
                if (media === p) {
                    try {
                        onCompleted()
                    } catch (t: Throwable) {
                        CrashLog.handled(ctx, t, "crossfade completion")
                        stopAtEnd()
                    }
                }
            }
            np.setOnErrorListener { p, _, _ ->
                if (crossfadePlayer === p) {
                    crossfadePlayer = null
                    crossfading = false
                    try { p.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                }
                true
            }
            crossfadePlayer = np
            np.prepareAsync()
        } catch (t: Throwable) {
            CrashLog.handled(ctx, t, "crossfade start")
            crossfading = false
            crossfadePlayer = null
        }
    }

    private fun runCrossfadeAnim() {
        crossfadeAnim?.cancel()
        val out = outgoing
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = 720L
        anim.addUpdateListener { a ->
            val t = (a.animatedValue as Float).coerceIn(0f, 1f)
            fadeFactor = t
            applyVolume()
            outgoingFactor = 1f - t
            applyOutgoingVolume(out)
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                outgoingFactor = 0f
                fadeFactor = 1f
                applyVolume()
                try { out?.stop() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                try { out?.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                if (out === outgoing) outgoing = null
                startCrossfadeLoop()
            }
        })
        crossfadeAnim = anim
        anim.start()
    }

    private fun applyOutgoingVolume(mp: MediaPlayer?) {
        if (mp == null) return
        val left = (if (balance <= 0f) 1f else 1f - balance) * duckFactor * outgoingFactor
        val right = (if (balance >= 0f) 1f else 1f + balance) * duckFactor * outgoingFactor
        try {
            mp.setVolume(left.coerceIn(0f, 1f), right.coerceIn(0f, 1f))
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun cancelCrossfade() {
        crossfadeAnim?.cancel()
        crossfadeAnim = null
        crossfading = false
        val cp = crossfadePlayer
        crossfadePlayer = null
        if (cp != null) {
            try { cp.setOnPreparedListener(null) } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            try { cp.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
        val out = outgoing
        outgoing = null
        if (out != null) {
            try { out.stop() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            try { out.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
    }

    // ---- live speed, pitch and balance ----

    val speedValue: Float get() = speed
    val pitchValue: Float get() = pitch
    val balanceValue: Float get() = balance

    fun setSpeed(value: Float) {
        speed = value.coerceIn(0.5f, 2f)
        applyPlaybackParams()
        rememberCurrentSpeed()
        changed()
    }

    fun setPitch(value: Float) {
        pitch = value.coerceIn(0.5f, 2f)
        applyPlaybackParams()
        rememberCurrentSpeed()
        changed()
    }

    private fun rememberCurrentSpeed() {
        val song = current ?: return
        try {
            AudioFx.saveSongOverride(song.id, speed, pitch)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    /** Resets live speed, pitch and balance to normal (used by the sound Reset button). */
    fun resetSound() {
        speed = 1f
        pitch = 1f
        balance = 0f
        applyPlaybackParams()
        applyVolume()
        changed()
    }

    /** -1 full left, 0 centre, +1 full right. Real MediaPlayer volume per channel. */
    fun setBalance(value: Float) {
        balance = value.coerceIn(-1f, 1f)
        applyVolume()
        changed()
    }

    private fun applyPlaybackParams() {
        val mp = media ?: return
        if (!mediaReady) return
        try {
            val wasPlaying = mp.isPlaying
            val params = mp.playbackParams ?: android.media.PlaybackParams()
            params.speed = speed.coerceIn(0.5f, 2f)
            params.pitch = pitch.coerceIn(0.5f, 2f)
            mp.playbackParams = params
            // Setting params can start a paused player on some devices; restore the state.
            if (!wasPlaying && !wantsPlay) mp.pause()
        } catch (t: Throwable) {
            CrashLog.handled(appContext, t, "playback params")
        }
    }

    private fun applyVolume() {
        val mp = media ?: return
        val left = ((if (balance <= 0f) 1f else 1f - balance) * duckFactor * fadeFactor).coerceIn(0f, 1f)
        val right = ((if (balance >= 0f) 1f else 1f + balance) * duckFactor * fadeFactor).coerceIn(0f, 1f)
        try {
            mp.setVolume(left, right)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    // ---- audio focus and service ----

    private fun requestFocus() {
        try {
            audio?.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun abandonFocus() {
        try {
            audio?.abandonAudioFocus(focusListener)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun startService(ctx: Context) {
        val intent = Intent(ctx, PlaybackService::class.java)
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(intent) else ctx.startService(intent)
    }
}
