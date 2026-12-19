package com.masud.musicplayer

import android.animation.ValueAnimator
import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Outline
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView

class NowPlayingActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private var seeking = false
    private var spinBase = 0f
    private var renderedSongId: Long? = null
    private var renderedPlaying: Boolean? = null

    private lateinit var rootView: View
    private lateinit var aurora: AuroraView
    private lateinit var stage: NowPlayingStageView
    private lateinit var sweep: DiscSweepView
    private lateinit var disc: View
    private lateinit var art: ImageView
    private lateinit var titleView: GlowTitleView
    private lateinit var artistView: TextView
    private lateinit var albumView: TextView
    private lateinit var seek: GlowSeekBar
    private lateinit var currentTime: TextView
    private lateinit var totalTime: TextView
    private lateinit var shuffleBtn: ImageButton
    private lateinit var repeatBtn: ImageButton
    private lateinit var playBtn: ImageButton
    private lateinit var favBtn: ImageButton
    private lateinit var unfavBtn: TextView
    private lateinit var eqBars: WaveBarsView
    private lateinit var glow: GlowRingView
    private lateinit var seekPreview: TextView
    private var closing = false

    private val listener: () -> Unit = { render() }

    /** Disc rotation runs only while playing. It keeps its angle when paused. */
    private val spin: ValueAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 20_000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { disc.rotation = spinBase + (it.animatedValue as Float) }
    }

    private val ticker = object : Runnable {
        override fun run() {
            updateProgress()
            handler.postDelayed(this, 400L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_now_playing)
        ThemeManager.apply(this)

        rootView = findViewById(R.id.np_root)
        aurora = findViewById(R.id.np_aurora)
        stage = findViewById(R.id.np_stage)
        sweep = findViewById(R.id.np_sweep)
        disc = findViewById(R.id.disc)
        art = findViewById(R.id.artwork)
        titleView = findViewById(R.id.title)
        artistView = findViewById(R.id.artist)
        albumView = findViewById(R.id.album)
        seek = findViewById(R.id.seek)
        currentTime = findViewById(R.id.current_time)
        totalTime = findViewById(R.id.total_time)
        shuffleBtn = findViewById(R.id.btn_shuffle)
        repeatBtn = findViewById(R.id.btn_repeat)
        playBtn = findViewById(R.id.btn_play_pause)
        favBtn = findViewById(R.id.btn_favorite)
        unfavBtn = findViewById(R.id.btn_unfav)
        eqBars = findViewById(R.id.np_eq_bars) as WaveBarsView
        glow = findViewById(R.id.np_glow)
        seekPreview = findViewById(R.id.seek_preview)

        // v2.4: glass reflection sheen over the disc.
        disc.foreground = GlossDrawable()
        art.background = SphereDrawable.accent(ThemeManager.palette(this).accent)
        art.clipToOutline = true
        art.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }
        // v2.4: hero disc springs in when the screen opens (instant in Low power mode).
        // v2.6: stage, sweep and glowing title enter together.
        if (!UserData.lowPower(this)) {
            val enter = resources.displayMetrics.density
            disc.scaleX = 0.84f
            disc.scaleY = 0.84f
            disc.alpha = 0f
            disc.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(360L)
                .setInterpolator(ClayMotion.SpringInterpolator()).start()
            titleView.alpha = 0f
            titleView.translationY = 12f * enter
            titleView.animate().alpha(1f).translationY(0f).setStartDelay(110L).setDuration(330L)
                .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
            stage.alpha = 0.35f
            stage.animate().alpha(1f).setDuration(420L).start()
        }

        findViewById<View>(R.id.btn_back).setOnClickListener { finishWithMotion() }
        // Gestures on the record: tap = play/pause, swipe left = next, swipe right = previous.
        installDiscGestures()
        // Quick win: swipe down anywhere on the background to close Now Playing.
        installSwipeDownToClose()
        playBtn.setOnClickListener {
            ClayMotion.pulse(playBtn)
            Player.toggle()
        }
        findViewById<View>(R.id.btn_prev).setOnClickListener { Player.previous() }
        findViewById<View>(R.id.btn_next).setOnClickListener { Player.next() }
        shuffleBtn.setOnClickListener { Player.toggleShuffle() }
        repeatBtn.setOnClickListener { Player.cycleRepeat() }
        favBtn.setOnClickListener {
            Player.current?.let {
                UserData.toggleFavorite(this, it.id)
                ClayMotion.pulse(favBtn)
                render()
            }
        }
        unfavBtn.setOnClickListener {
            val song = Player.current ?: return@setOnClickListener
            try {
                val blocked = UserData.toggleUnfav(this, song.id)
                Player.onUnfavChanged()
                ClayMotion.pulse(unfavBtn)
                toast(
                    if (blocked) "Added to Unfav. It will only play when you tap it."
                    else "Removed from Unfav"
                )
                render()
            } catch (t: Throwable) {
                CrashLog.handled(this, t, "now playing unfav")
            }
        }
        findViewById<View>(R.id.btn_queue).setOnClickListener {
            startActivity(android.content.Intent(this, QueueActivity::class.java))
        }
        findViewById<View>(R.id.btn_tune).setOnClickListener {
            startActivity(android.content.Intent(this, SoundSheetActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.sheet_in, R.anim.sheet_stay)
        }
        findViewById<View>(R.id.btn_add_playlist).setOnClickListener {
            Player.current?.let { showAddToPlaylistDialog(this, it.id) }
        }
        findViewById<View>(R.id.btn_more).setOnClickListener {
            val song = Player.current ?: return@setOnClickListener
            showSongMenu(
                this, song,
                extras = listOf(
                    "Lyrics" to { LyricsActivity.start(this, song) },
                    "Edit tags" to { TagEditActivity.start(this, song.id) },
                    "গাইড (Feature Guide)" to { GuideActivity.start(this) }
                )
            )
        }

        seek.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: android.widget.SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    currentTime.text = formatTime(progress.toLong())
                    showSeekPreview(progress, bar.max)
                }
            }

            override fun onStartTrackingTouch(bar: android.widget.SeekBar) {
                seeking = true
                showSeekPreview(bar.progress, bar.max)
            }

            override fun onStopTrackingTouch(bar: android.widget.SeekBar) {
                seeking = false
                seekPreview.visibility = View.GONE
                Player.seekTo(bar.progress)
            }
        })
        ClayMotion.install(window.decorView)
    }

    private fun installDiscGestures() {
        // Keep ClayMotion.install() from replacing this touch listener later in onCreate.
        disc.setTag(R.id.tag_clay_motion, true)
        val slop = resources.displayMetrics.density * 56f
        val tapSlop = resources.displayMetrics.density * 18f
        var downX = 0f
        var downY = 0f
        var downTime = 0L
        disc.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    downTime = System.currentTimeMillis()
                    v.animate().cancel()
                    v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(80L).start()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    ClayMotion.release(v)
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    val dt = System.currentTimeMillis() - downTime
                    if (event.actionMasked == MotionEvent.ACTION_UP && dt < 700L) {
                        try {
                            when {
                                kotlin.math.abs(dx) > slop && kotlin.math.abs(dx) > kotlin.math.abs(dy) -> {
                                    if (dx < 0) {
                                        toast("Next")
                                        Player.next()
                                    } else {
                                        toast("Previous")
                                        Player.previous()
                                    }
                                }
                                kotlin.math.abs(dx) < tapSlop && kotlin.math.abs(dy) < tapSlop -> {
                                    ClayMotion.pulse(v)
                                    Player.toggle()
                                }
                            }
                        } catch (t: Throwable) {
                            CrashLog.handled(this, t, "now playing gesture")
                        }
                    }
                    true
                }
                else -> true
            }
        }
    }

    private fun installSwipeDownToClose() {
        val d = resources.displayMetrics.density
        val closeDist = 110f * d
        var startX = 0f
        var startY = 0f
        var startT = 0L
        rootView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    startT = System.currentTimeMillis()
                    false
                }
                MotionEvent.ACTION_UP -> {
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    if (dy > closeDist && dy > kotlin.math.abs(dx) * 1.4f && System.currentTimeMillis() - startT < 700L) {
                        finishWithMotion()
                    }
                    false
                }
                else -> false
            }
        }
    }

    override fun onStart() {
        super.onStart()
        aurora.setActive(true)
        ThemeManager.apply(this)
        aurora.refresh()
        Player.addListener(listener)
        render()
    }

    override fun onStop() {
        Player.removeListener(listener)
        stopTicker()
        setSpinning(false)
        glow.setPlaying(false)
        stage.setPlaying(false)
        sweep.setPlaying(false)
        titleView.setGlow(false, 0)
        ClayMotion.breathe(playBtn, false)
        ClayMotion.float(disc, false)
        seek.setGlowActive(false)
        eqBars.setPlaying(false)
        aurora.setActive(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (ThemeManager.applyIfChanged(this)) {
            aurora.refresh()
            stage.refreshTheme()
        }
    }

    private fun startTicker() {
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    private fun stopTicker() {
        handler.removeCallbacks(ticker)
    }

    private fun render() {
        if (ThemeManager.applyIfChanged(this)) {
            aurora.refresh()
            stage.refreshTheme()
        }
        val p = ThemeManager.palette(this)
        val song = Player.current
        titleView.text = song?.uiTitle ?: "Nothing playing"
        artistView.text = if (song != null) song.uiArtist else "Pick a song from your library"
        artistView.visibility = if (song != null && song.uiArtist.isBlank()) View.GONE else View.VISIBLE
        albumView.text = song?.uiAlbum.orEmpty()
        albumView.visibility = if (albumView.text.isBlank() || albumView.text == "Music+") View.GONE else View.VISIBLE
        val songId = song?.id
        if (songId != renderedSongId) {
            renderedSongId = songId
            art.animate().cancel()
            art.alpha = 0.72f
            art.scaleX = 0.97f
            art.scaleY = 0.97f
            Artwork.load(this, song?.artworkUri, art)
            art.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240L)
                .setInterpolator(ClayMotion.SpringInterpolator()).start()
        }

        val playing = Player.wantsPlay
        if (renderedPlaying != null && renderedPlaying != playing) ClayMotion.pulse(playBtn)
        if (renderedPlaying == null) {
            playBtn.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        } else if (renderedPlaying != playing) {
            // v2.4: smooth flip morph between play and pause.
            ClayMotion.morphPlayIcon(playBtn, playing, android.graphics.Color.WHITE)
        }
        renderedPlaying = playing
        // v2.6: living stage, reflection sweep and glowing title follow play / pause.
        titleView.setGlow(playing, p.accent)
        stage.setPlaying(playing)
        stage.refreshTheme()
        sweep.setPlaying(playing)

        tint(shuffleBtn, Player.shuffle, p)
        val rep = Player.repeat
        repeatBtn.setImageResource(if (rep == Player.REPEAT_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat)
        tint(repeatBtn, rep != Player.REPEAT_OFF, p)

        val fav = song != null && UserData.isFavorite(this, song.id)
        tint(favBtn, fav, p)
        favBtn.contentDescription = if (fav) "Favorite: on" else "Favorite: off"
        // Clear word instead of a second heart: Block / Blocked.
        val blocked = song != null && UserData.isUnfav(this, song.id)
        unfavBtn.text = if (blocked) "Blocked" else "Block"
        unfavBtn.setTextColor(if (blocked) p.accent else p.textSecondary)
        unfavBtn.alpha = if (blocked) 1f else 0.85f
        // v2.6: waving colour bars always show; they use real spectrum data when the
        // phone provides it, otherwise a gentle decorative wave.
        eqBars.setPlaying(playing)

        val duration = Player.duration
        seek.max = duration
        totalTime.text = formatTime(duration.toLong())
        updateProgress()
        setSpinning(playing)
        glow.setPlaying(playing)
        ClayMotion.breathe(playBtn, playing)
        ClayMotion.float(disc, !playing)
        seek.setGlowActive(playing)
        // The ticker only runs while sound is playing; a paused screen costs nothing.
        if (playing) startTicker() else stopTicker()
    }

    private fun updateProgress() {
        if (seeking) return
        val pos = Player.position
        seek.progress = pos.coerceAtMost(seek.max)
        currentTime.text = formatTime(pos.toLong())
    }

    private fun setSpinning(on: Boolean) {
        if (on && !UserData.lowPower(this)) {
            if (!spin.isRunning) {
                spinBase = disc.rotation
                spin.start()
            }
        } else if (spin.isRunning) {
            spin.cancel()
        }
    }

    private fun showSeekPreview(progress: Int, max: Int) {
        if (max <= 0) return
        val target = formatTime(progress.toLong())
        val total = formatTime(max.toLong())
        val delta = (progress - Player.position) / 1000
        val sign = if (delta >= 0) "+" else "-"
        val absSec = kotlin.math.abs(delta)
        val diff = if (absSec >= 1) "  ($sign${absSec / 60}:${(absSec % 60).toString().padStart(2, '0')})" else ""
        seekPreview.text = "Jump to $target of $total$diff"
        if (seekPreview.visibility != View.VISIBLE) {
            seekPreview.visibility = View.VISIBLE
            seekPreview.alpha = 0f
            seekPreview.animate().alpha(1f).setDuration(120L).start()
        }
    }

    /** Slides the screen down and fades it before closing, like the sheet collapse. */
    private fun finishWithMotion() {
        if (closing || isFinishing) return
        closing = true
        if (UserData.lowPower(this)) {
            finish()
            return
        }
        rootView.animate().cancel()
        rootView.animate().translationY(resources.displayMetrics.density * 34f)
            .alpha(0f).scaleX(0.985f).scaleY(0.985f).setDuration(170L)
            .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))
            .withEndAction {
                finish()
                @Suppress("DEPRECATION")
                overridePendingTransition(0, R.anim.clay_exit)
            }.start()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        finishWithMotion()
    }

    private fun tint(view: ImageButton, active: Boolean, p: ThemeManager.Palette) {
        view.imageTintList = ColorStateList.valueOf(if (active) p.accent else p.iconSecondary)
    }

    private fun toast(message: String) = ClaySnack.show(this, message)
}
