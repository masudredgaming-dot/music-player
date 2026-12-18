package com.masud.musicplayer

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/**
 * Bottom control sheet opened from the sound bar above the mini player.
 * Slides up from the bottom with a dim background and closes on back or an outside tap.
 * It reuses the guarded [AudioFx] layer, so it works while a song plays, and also opens
 * safely when nothing is playing or the player was released.
 */
class SoundSheetActivity : Activity() {

    private lateinit var sheet: LinearLayout
    private var curve: EqCurveView? = null
    private var chipsRow: LinearLayout? = null
    private var summaryView: TextView? = null
    private var eqToggle: TextView? = null
    private var bassToggle: TextView? = null
    private var virtToggle: TextView? = null
    private var loudToggle: TextView? = null
    private var normalToggle: TextView? = null
    private val bandBars = ArrayList<SeekBar>()
    private val bandValues = ArrayList<TextView>()
    private var trackingBand = false
    private var lastPreset: String = ""

    private val fxListener: () -> Unit = { safe { refreshUi() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            AudioFx.init(this)
            Player.init(this)
            buildUi()
            refreshUi()
        } catch (t: Throwable) {
            CrashLog.write(applicationContext, Thread.currentThread(), t, "SOUND SHEET")
            finishGracefully()
        }
    }

    override fun onStart() {
        super.onStart()
        safe { AudioFx.addListener(fxListener) }
    }

    override fun onStop() {
        safe { AudioFx.removeListener(fxListener) }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        safe {
            paintTheme()
            refreshUi()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        closeSheet()
    }

    private fun closeSheet() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.sheet_stay, R.anim.sheet_out)
    }

    private fun finishGracefully() {
        try {
            toast("Sound controls closed after an error. Details are in Download/appcrash.txt")
            closeSheet()
        } catch (_: Throwable) {
        }
    }

    private inline fun safe(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "sound sheet")
        }
    }

    private fun paintTheme() {
        val design = ThemeManager.design(this)
        val dark = ThemeManager.isDark(this)
        ThemeManager.paintWith(sheet, design, dark)
        val p = ThemeManager.palette(this)
        summaryView?.setTextColor(p.textSecondary)
        sheet.background = ThemeManager.claySurface(p, p.radiusDp * 1.6f * resources.displayMetrics.density, p.cardTop, p.cardBottom, 0.7f)
        sheet.elevation = p.elevation * 2f * resources.displayMetrics.density
    }

    private fun buildUi() {
        bandBars.clear()
        bandValues.clear()
        curve = null
        chipsRow = null
        eqToggle = null; bassToggle = null; virtToggle = null; loudToggle = null; normalToggle = null

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.TRANSPARENT)
        // Outside tap closes the sheet. The dim comes from the window theme.
        val outside = View(this).apply {
            setOnClickListener { closeSheet() }
            isClickable = true
        }
        root.addView(outside, FrameLayout.LayoutParams(-1, -1))

        sheet = LinearLayout(this).apply {
            id = R.id.sheet_panel
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(18))
            isClickable = true
            setOnClickListener { }
        }
        val sheetHeight = (resources.displayMetrics.heightPixels * 0.74f).toInt()
        root.addView(sheet, FrameLayout.LayoutParams(-1, sheetHeight, Gravity.BOTTOM))

        val handle = View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(3).toFloat()
                setColor(0x55FFFFFF)
            }
        }
        sheet.addView(handle, LinearLayout.LayoutParams(dp(44), dp(5)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(10)
        })
        installDragToClose(handle)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(label("Sound", 19f, true), LinearLayout.LayoutParams(0, -2, 1f))
        val close = ImageButton(this).apply {
            setImageResource(R.drawable.ic_close)
            background = null
            contentDescription = "Close sound controls"
            setOnClickListener { closeSheet() }
        }
        header.addView(close, LinearLayout.LayoutParams(dp(42), dp(42)))
        sheet.addView(header, matchWrap())
        summaryView = label(AudioFx.summary(), 12f, false).apply {
            text = "During playback: " + AudioFx.summary()
        }
        sheet.addView(summaryView, matchWrap())

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(4))
        }
        scroll.addView(content)
        sheet.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val fxReady = AudioFx.sessionId > 0
        if (!fxReady) {
            content.addView(
                label(
                    "Play a song to tune the equalizer and effects. Speed, pitch and balance work already.",
                    12f, false
                ).apply { setPadding(0, dp(8), 0, dp(4)); alpha = 0.8f },
                matchWrap()
            )
        } else if (!AudioFx.anySupported()) {
            content.addView(
                label("No audio effect is available on this device for this song.", 12f, false)
                    .apply { setPadding(0, dp(8), 0, dp(4)); alpha = 0.8f },
                matchWrap()
            )
        }

        if (fxReady && AudioFx.equalizerSupported) {
            val eqRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, 0)
            }
            eqRow.addView(label("Equalizer", 14f, true), LinearLayout.LayoutParams(0, -2, 1f))
            eqToggle = toggle(AudioFx.eqOn) { safe { AudioFx.setEqOn(!AudioFx.eqOn); refreshUi() } }
            eqRow.addView(eqToggle)
            content.addView(eqRow, matchWrap())

            val cv = EqCurveView(this).apply {
                interactive = true
                onChanged = { safe { refreshAfterCurveDrag() } }
            }
            curve = cv
            content.addView(cv, LinearLayout.LayoutParams(-1, dp(92)).apply { topMargin = dp(4) })

            // Frequency labels under the curve (5 bands: 60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz).
            val freqRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz").forEach { f ->
                val tv = label(f, 10f, false).apply {
                    gravity = Gravity.CENTER
                    maxLines = 1
                    isSingleLine = true
                    alpha = 0.85f
                }
                freqRow.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
            }
            content.addView(freqRow, matchWrap())

            val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            chipsRow = chips
            content.addView(chips, matchWrap())
        }

        if (fxReady) {
            addSwitchSlider(content, "Bass boost", AudioFx.bassSupported, { AudioFx.bassOn }, AudioFx.bassStrength,
                { on -> AudioFx.setBassOn(on); refreshUi() },
                { v -> AudioFx.setBassStrength(v) },
                { t -> bassToggle = t })
            addSwitchSlider(content, "Virtualizer", AudioFx.virtualizerSupported, { AudioFx.virtualizerOn }, AudioFx.virtualizerStrength,
                { on -> AudioFx.setVirtualizerOn(on); refreshUi() },
                { v -> AudioFx.setVirtualizerStrength(v) },
                { t -> virtToggle = t })
            addSwitchSlider(content, "Loudness", AudioFx.loudnessSupported, { AudioFx.loudOn }, AudioFx.loudGainMb,
                { on -> AudioFx.setLoudOn(on); refreshUi() },
                { v -> AudioFx.setLoudGainMb(v) },
                { t -> loudToggle = t })
            val normRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, 0)
            }
            normRow.addView(label("Normalizer", 13f, true), LinearLayout.LayoutParams(0, -2, 1f))
            val nt = toggle(AudioFx.normaliseOn) { safe { AudioFx.setNormaliseOn(!AudioFx.normaliseOn); refreshUi() } }
            normalToggle = nt
            normRow.addView(nt)
            content.addView(normRow, matchWrap())
        }

        content.addView(label("Playback", 14f, true).apply { setPadding(0, dp(12), 0, 0) }, matchWrap())
        addTransport(content, "Speed", 50, 200, (Player.speedValue * 100).toInt(), { "${it / 100f}x" }) { v ->
            Player.setSpeed(v / 100f)
            AudioFx.saveTransport(Player.speedValue, Player.pitchValue, Player.balanceValue)
        }
        addTransport(content, "Pitch", 50, 200, (Player.pitchValue * 100).toInt(), { "${it / 100f}x" }) { v ->
            Player.setPitch(v / 100f)
            AudioFx.saveTransport(Player.speedValue, Player.pitchValue, Player.balanceValue)
        }
        addTransport(content, "Balance", -100, 100, (Player.balanceValue * 100).toInt(), { v ->
            when {
                v == 0 -> "Centre"
                v < 0 -> "Left ${-v}%"
                else -> "Right $v%"
            }
        }) { v ->
            Player.setBalance(v / 100f)
            AudioFx.saveTransport(Player.speedValue, Player.pitchValue, Player.balanceValue)
        }

        // v2.3: clear reset + auto reset for the next song.
        val autoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, 0)
        }
        autoRow.addView(
            label("Next song starts normal", 13f, true),
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        val autoToggle = TextView(this).apply {
            isClickable = true
            isFocusable = true
            setOnClickListener {
                safe {
                    val now = !UserData.optBool(this@SoundSheetActivity, UserData.OPT_AUTO_RESET_SOUND, true)
                    UserData.setOptBool(this@SoundSheetActivity, UserData.OPT_AUTO_RESET_SOUND, now)
                    styleToggle(this, now)
                    toast(if (now) "Next song starts with normal sound" else "Sound tweaks stay for the next song")
                }
            }
        }
        styleToggle(autoToggle, UserData.optBool(this, UserData.OPT_AUTO_RESET_SOUND, true))
        autoRow.addView(autoToggle)
        content.addView(autoRow, matchWrap())
        content.addView(
            label("On: a new song starts with normal sound. Only a preset you picked stays.", 11f, false)
                .apply { setPadding(0, dp(4), 0, 0); alpha = 0.75f },
            matchWrap()
        )
        val resetBtn = TextView(this).apply {
            text = "Reset sound to normal"
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                safe {
                    AudioFx.resetAll()
                    Player.resetSound()
                    buildUi()
                    paintTheme()
                    refreshUi()
                    toast("Sound reset to normal")
                }
            }
        }
        content.addView(resetBtn, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14); bottomMargin = dp(6) })

        setContentView(root)
        safe { paintTheme() }
        safe {
            val p2 = ThemeManager.palette(this)
            resetBtn.background = ThemeManager.clayButtonDrawable(this, primary = false)
            resetBtn.setTextColor(p2.textPrimary)
        }
        // Sheet rises with a spring feel as well as the window slide animation.
        sheet.translationY = dp(40).toFloat()
        sheet.alpha = 0f
        sheet.animate().translationY(0f).alpha(1f).setDuration(260L)
            .setInterpolator(ClayMotion.SpringInterpolator()).start()
    }

    /** v2.4: drag the handle down to close the sheet, release to snap back or dismiss. */
    private fun installDragToClose(handle: View) {
        val threshold = dp(90)
        var startY = 0f
        var dragging = false
        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    startY = event.rawY
                    dragging = true
                    sheet.animate().cancel()
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    if (!dragging) return@setOnTouchListener true
                    val dy = (event.rawY - startY).coerceAtLeast(0f)
                    sheet.translationY = dy
                    val h = sheet.height.coerceAtLeast(1)
                    sheet.alpha = (1f - dy / h * 0.9f).coerceIn(0.35f, 1f)
                    true
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    if (!dragging) return@setOnTouchListener true
                    dragging = false
                    val dy = sheet.translationY
                    if (event.actionMasked == android.view.MotionEvent.ACTION_UP && dy > threshold) {
                        sheet.animate().translationY(sheet.height.toFloat()).alpha(0f)
                            .setDuration(170L)
                            .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))
                            .withEndAction { closeSheet() }.start()
                    } else {
                        sheet.animate().translationY(0f).alpha(1f).setDuration(220L)
                            .setInterpolator(ClayMotion.SpringInterpolator()).start()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun addSwitchSlider(
        parent: LinearLayout,
        title: String,
        supported: Boolean,
        isOn: () -> Boolean,
        start: Int,
        onToggle: (Boolean) -> Unit,
        onChange: (Int) -> Unit,
        setToggle: (TextView?) -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        row.addView(
            label(title, 13f, if (supported) true else false).apply { alpha = if (supported) 1f else 0.55f },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        if (!supported) {
            row.addView(label("Unavailable", 11f, false).apply { alpha = 0.6f })
            parent.addView(row, matchWrap())
            return
        }
        // Read the live state on every tap so the switch turns off as well as on.
        val t = toggle(isOn()) { safe { onToggle(!isOn()) } }
        setToggle(t)
        row.addView(t)
        parent.addView(row, matchWrap())
        val bar = SeekBar(this).apply {
            max = 1000
            progress = start.coerceIn(0, 1000)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) safe { onChange(p) }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        parent.addView(bar, matchWrap())
    }

    private fun addTransport(
        parent: LinearLayout,
        title: String,
        minValue: Int,
        maxValue: Int,
        start: Int,
        format: (Int) -> String,
        onChange: (Int) -> Unit
    ) {
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        head.addView(label(title, 12f, true), LinearLayout.LayoutParams(0, -2, 1f))
        val clamped = start.coerceIn(minValue, maxValue)
        val valueView = label(format(clamped), 12f, false)
        head.addView(valueView)
        parent.addView(head, matchWrap())
        val bar = SeekBar(this).apply {
            max = (maxValue - minValue).coerceAtLeast(1)
            progress = (clamped - minValue).coerceAtLeast(0)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = minValue + p
                    valueView.text = format(v)
                    if (fromUser) safe { onChange(v) }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        parent.addView(bar, matchWrap())
    }

    private fun refreshAfterCurveDrag() {
        if (!trackingBand) syncBands()
        if (lastPreset != AudioFx.preset) {
            lastPreset = AudioFx.preset
            renderChips()
        }
    }

    private fun refreshUi() {
        summaryView?.text = "During playback: " + AudioFx.summary()
        styleToggleOrNull(eqToggle, AudioFx.eqOn)
        styleToggleOrNull(bassToggle, AudioFx.bassOn)
        styleToggleOrNull(virtToggle, AudioFx.virtualizerOn)
        styleToggleOrNull(loudToggle, AudioFx.loudOn)
        styleToggleOrNull(normalToggle, AudioFx.normaliseOn)
        curve?.invalidate()
        renderChips()
        if (!trackingBand) syncBands()
    }

    private fun syncBands() {
        val min = AudioFx.bandMinDb()
        for (i in bandBars.indices) {
            val p = (AudioFx.bandLevelDb(i) - min).toInt().coerceIn(0, bandBars[i].max)
            if (bandBars[i].progress != p) bandBars[i].progress = p
            bandValues.getOrNull(i)?.text = dbText(AudioFx.bandLevelDb(i))
        }
    }

    private fun renderChips() {
        val row = chipsRow ?: return
        row.removeAllViews()
        val p = ThemeManager.palette(this)
        AudioFx.allPresetNames().forEach { name ->
            val selected = name == AudioFx.preset
            val chip = TextView(this).apply {
                text = name
                textSize = 11f
                gravity = Gravity.CENTER
                maxLines = 1
                isSingleLine = true
                setPadding(dp(10), dp(6), dp(10), dp(6))
                isSelected = selected
                setTextColor(if (selected) Color.WHITE else p.textSecondary)
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(if (selected) p.accent else ThemeManager.withAlpha(p.cardStroke, 0.35f))
                }
                if (!selected && name != AudioFx.PRESET_CUSTOM) {
                    setOnClickListener { safe { AudioFx.applyPreset(name); refreshUi() } }
                }
            }
            row.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        }
    }

    private fun styleToggleOrNull(view: TextView?, on: Boolean) {
        if (view != null) styleToggle(view, on)
    }

    private fun styleToggle(view: TextView, on: Boolean) {
        val p = ThemeManager.palette(this)
        view.text = if (on) "ON" else "OFF"
        view.maxLines = 1
        view.isSingleLine = true
        view.gravity = Gravity.CENTER
        view.isSelected = false
        view.setTextColor(if (on) Color.WHITE else p.textSecondary)
        view.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(if (on) p.accent else ThemeManager.withAlpha(p.cardStroke, 0.3f))
            setStroke(dp(1), if (on) p.accent else p.cardStroke)
        }
        view.setPadding(dp(12), dp(5), dp(12), dp(5))
    }

    private fun toggle(on: Boolean, onClick: () -> Unit): TextView =
        TextView(this).apply {
            styleToggle(this, on)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    private fun label(text: String, size: Float, bold: Boolean): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun dbText(db: Float): String = when {
        db > 0f -> "+${"%.1f".format(db)} dB"
        else -> "${"%.1f".format(db)} dB"
    }

    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = ClaySnack.show(this, message)
}
