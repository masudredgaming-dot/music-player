package com.masud.musicplayer

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/**
 * Live sound screen. Every control writes a real Android AudioEffect or MediaPlayer value
 * through the guarded [AudioFx] layer, so an unsupported or failing effect is shown as
 * unavailable instead of crashing. Unexpected runtime errors are logged and close the
 * screen cleanly.
 */
class AudioTuneActivity : Activity() {

    private lateinit var root: LinearLayout
    private var curve: EqCurveView? = null
    private var presetValue: TextView? = null
    private var presetChips: LinearLayout? = null
    private var eqToggle: TextView? = null
    private var bassToggle: TextView? = null
    private var virtualizerToggle: TextView? = null
    private var loudnessToggle: TextView? = null
    private var normaliseToggle: TextView? = null
    private var bassBar: SeekBar? = null
    private var virtualizerBar: SeekBar? = null
    private var loudnessBar: SeekBar? = null

    private val bandBars = ArrayList<SeekBar>()
    private val bandValues = ArrayList<TextView>()
    private var trackingBand = false

    private val fxListener: () -> Unit = { safe { refreshUi() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        try {
            AudioFx.init(this)
            Player.init(this)
            buildUi()
            ThemeManager.apply(this)
            refreshUi()
        } catch (t: Throwable) {
            CrashLog.write(applicationContext, Thread.currentThread(), t, "SOUND SCREEN")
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
            ThemeManager.apply(this)
            refreshUi()
        }
    }

    private fun finishGracefully() {
        try {
            toast("Sound screen closed after an error. Details are in Download/appcrash.txt")
            finish()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private inline fun safe(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "sound screen")
        }
    }

    // ---- ui ----

    private fun buildUi() {
        bandBars.clear()
        bandValues.clear()
        curve = null
        presetChips = null
        eqToggle = null; bassToggle = null; virtualizerToggle = null; loudnessToggle = null; normaliseToggle = null
        bassBar = null; virtualizerBar = null; loudnessBar = null

        val scroll = ScrollView(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(30))
        }
        scroll.addView(root)
        setContentView(scroll)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = ImageButton(this).apply {
            setImageResource(R.drawable.ic_back)
            background = null
            setPadding(dp(8), dp(8), dp(8), dp(8))
            contentDescription = "Back"
            setOnClickListener { finish() }
        }
        header.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))
        header.addView(label("Sound", 21f, true), LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header, matchWrap())
        root.addView(
            label("Real effects on the playing song. Saved for the next one.", 12f, false)
                .apply { setPadding(0, dp(2), 0, dp(12)) },
            matchWrap()
        )

        val fxReady = AudioFx.sessionId > 0
        if (!fxReady) {
            val card = card()
            card.addView(label("Play a song to tune the sound", 14f, true))
            card.addView(
                label(
                    "The equalizer, bass and loudness effects attach to the audio session of the song that is playing. Playback speed, pitch and balance work already.",
                    12f, false
                ).apply { setPadding(0, dp(6), 0, 0) }
            )
            root.addView(card, cardLp())
        }

        if (fxReady && !AudioFx.anySupported()) {
            val card = card()
            card.addView(label("No audio effect is available on this device.", 13f, true))
            card.addView(
                label(
                    "The player still works normally. This phone's audio system did not expose an equalizer, bass or loudness effect for this song.",
                    12f, false
                ).apply { setPadding(0, dp(6), 0, 0) }
            )
            root.addView(card, cardLp())
        }

        // Equalizer card
        if (fxReady && AudioFx.equalizerSupported) {
            val card = card()
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(label("Equalizer", 15f, true), LinearLayout.LayoutParams(0, -2, 1f))
            val toggle = toggle(AudioFx.eqOn) {
                safe {
                    AudioFx.setEqOn(!AudioFx.eqOn)
                    refreshUi()
                }
            }
            eqToggle = toggle
            top.addView(toggle)
            card.addView(top, matchWrap())

            val cv = EqCurveView(this).apply {
                interactive = true
                onChanged = { safe { refreshAfterCurveDrag() } }
            }
            curve = cv
            card.addView(cv, LinearLayout.LayoutParams(-1, dp(116)).apply { topMargin = dp(8) })
            card.addView(
                label("Drag the curve or use the sliders below.", 11f, false)
                    .apply { setPadding(0, dp(2), 0, 0); alpha = 0.75f },
                matchWrap()
            )

            presetValue = label("Preset: ${AudioFx.preset}", 12f, false).apply { setPadding(0, dp(6), 0, 0) }
            card.addView(presetValue, matchWrap())

            presetChips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            card.addView(presetChips, matchWrap())

            val savePreset = Button(this).apply {
                text = "Save current curve as preset"
                isAllCaps = false
                textSize = 12f
                setOnClickListener { safe { promptSavePreset() } }
            }
            card.addView(savePreset, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(10) })
            root.addView(card, cardLp())

            for (i in 0 until AudioFx.bandCount()) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dp(8), 0, 0)
                }
                val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                head.addView(
                    label(freqLabel(AudioFx.bandFreqHz(i)), 12f, true),
                    LinearLayout.LayoutParams(0, -2, 1f)
                )
                val valueView = label(dbText(AudioFx.bandLevelDb(i)), 12f, false)
                head.addView(valueView)
                row.addView(head, matchWrap())
                val index = i
                val bar = SeekBar(this).apply {
                    val min = AudioFx.bandMinDb()
                    val max = AudioFx.bandMaxDb()
                    this.max = (max - min).coerceAtLeast(1)
                    progress = (AudioFx.bandLevelDb(i) - min).toInt().coerceIn(0, this.max)
                    contentDescription = "Band ${i + 1}"
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                            if (!fromUser) return
                            safe {
                                val db = min + p
                                AudioFx.setBandLevelMb(index, db * 100)
                                valueView.text = dbText(db.toFloat())
                                presetValue?.text = "Preset: ${AudioFx.preset}"
                                renderChips()
                                curve?.invalidate()
                            }
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) { trackingBand = true }
                        override fun onStopTrackingTouch(sb: SeekBar?) { trackingBand = false }
                    })
                }
                row.addView(bar, matchWrap())
                root.addView(row, matchWrap())
                bandBars.add(bar)
                bandValues.add(valueView)
            }
        }

        // Bass boost
        if (fxReady) {
            val bass = card()
            bassToggle = effectHeader(bass, "Bass boost", AudioFx.bassSupported, { AudioFx.bassOn }) { on ->
                AudioFx.setBassOn(on)
                refreshUi()
            }
            if (AudioFx.bassSupported) {
                bassBar = effectSlider(bass, "Strength", 0, 1000, AudioFx.bassStrength) { value ->
                    AudioFx.setBassStrength(value)
                }
            } else {
                bass.addView(unsupported(), matchWrap())
            }
            root.addView(bass, cardLp())

            val virt = card()
            virtualizerToggle = effectHeader(virt, "Virtualizer (wider sound)", AudioFx.virtualizerSupported, { AudioFx.virtualizerOn }) { on ->
                AudioFx.setVirtualizerOn(on)
                refreshUi()
            }
            if (AudioFx.virtualizerSupported) {
                virtualizerBar = effectSlider(virt, "Strength", 0, 1000, AudioFx.virtualizerStrength) { value ->
                    AudioFx.setVirtualizerStrength(value)
                }
            } else {
                virt.addView(unsupported(), matchWrap())
            }
            root.addView(virt, cardLp())

            val loud = card()
            loudnessToggle = effectHeader(loud, "Loudness (gain)", AudioFx.loudnessSupported, { AudioFx.loudOn }) { on ->
                AudioFx.setLoudOn(on)
                refreshUi()
            }
            if (AudioFx.loudnessSupported) {
                loudnessBar = effectSlider(loud, "Gain", 0, 1000, AudioFx.loudGainMb) { value ->
                    AudioFx.setLoudGainMb(value)
                }
            } else {
                loud.addView(unsupported(), matchWrap())
            }
            val normaliseRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(10), 0, 0)
            }
            normaliseRow.addView(
                label("Volume normalizer (ReplayGain)", 13f, true),
                LinearLayout.LayoutParams(0, -2, 1f)
            )
            val nt = toggle(AudioFx.normaliseOn) {
                safe {
                    AudioFx.setNormaliseOn(!AudioFx.normaliseOn)
                    refreshUi()
                }
            }
            normaliseToggle = nt
            normaliseRow.addView(nt)
            loud.addView(normaliseRow, matchWrap())
            loud.addView(
                label(
                    "Uses the ReplayGain tag inside the file when present. Songs without the tag play unchanged.",
                    11f, false
                ).apply { setPadding(0, dp(4), 0, 0); alpha = 0.75f },
                matchWrap()
            )
            root.addView(loud, cardLp())
        }

        // Transport
        root.addView(sectionLabel("Playback"), matchWrap())
        val transport = card()
        addTransportSlider(
            transport, "Speed", 50, 200, (Player.speedValue * 100).toInt(), { "${it / 100f}x" }
        ) { value ->
            Player.setSpeed(value / 100f)
            AudioFx.saveTransport(Player.speedValue, Player.pitchValue, Player.balanceValue)
        }
        addTransportSlider(
            transport, "Pitch", 50, 200, (Player.pitchValue * 100).toInt(), { "${it / 100f}x" }
        ) { value ->
            Player.setPitch(value / 100f)
            AudioFx.saveTransport(Player.speedValue, Player.pitchValue, Player.balanceValue)
        }
        addTransportSlider(
            transport, "Balance L / R", -100, 100, (Player.balanceValue * 100).toInt(), { balanceText(it) }
        ) { value ->
            Player.setBalance(value / 100f)
            AudioFx.saveTransport(Player.speedValue, Player.pitchValue, Player.balanceValue)
        }
        root.addView(transport, cardLp())

        root.addView(
            label(
                "Speed and pitch are remembered for the current song. Balance is saved globally.",
                11f, false
            ).apply { setPadding(dp(4), dp(8), dp(4), 0); alpha = 0.75f },
            matchWrap()
        )

        // Auto reset option: manual custom tweaks go back to normal on the next song.
        val autoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(2))
        }
        autoRow.addView(
            label("Reset custom tweaks on next song", 13f, true),
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        val autoState = label("", 12f, true).apply {
            isClickable = true
            isFocusable = true
            setPadding(dp(14), dp(6), dp(14), dp(6))
            setOnClickListener {
                safe {
                    val now = !UserData.optBool(this@AudioTuneActivity, UserData.OPT_AUTO_RESET_SOUND, true)
                    UserData.setOptBool(this@AudioTuneActivity, UserData.OPT_AUTO_RESET_SOUND, now)
                    styleToggle(this, now)
                    toast(if (now) "Next song starts with normal sound" else "Sound tweaks stay for the next song")
                }
            }
        }
        styleToggle(autoState, UserData.optBool(this, UserData.OPT_AUTO_RESET_SOUND, true))
        autoRow.addView(autoState)
        transport.addView(autoRow, matchWrap())
        transport.addView(
            label(
                "On: a new song starts normal. Only your chosen preset stays. Reset puts EQ, bass, speed and pitch back to normal now.",
                11f, false
            ).apply { setPadding(0, dp(6), 0, 0); alpha = 0.75f },
            matchWrap()
        )

        val reset = Button(this).apply {
            text = "Reset sound to normal"
            isAllCaps = false
            setOnClickListener {
                safe {
                    AudioFx.resetAll()
                    Player.resetSound()
                    buildUi()
                    ThemeManager.apply(this@AudioTuneActivity)
                    refreshUi()
                    toast("Sound reset to normal")
                }
            }
        }
        root.addView(reset, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(18) })
    }

    private fun effectHeader(
        parent: LinearLayout,
        title: String,
        supported: Boolean,
        isOn: () -> Boolean,
        onToggle: (Boolean) -> Unit
    ): TextView? {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(
            label(title, 15f, true).apply { alpha = if (supported) 1f else 0.55f },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        val toggleView: TextView?
        if (supported) {
            // Read the live state on every tap so the switch turns off as well as on.
            toggleView = toggle(isOn()) { safe { onToggle(!isOn()) } }
            row.addView(toggleView)
        } else {
            row.addView(label("Not supported", 12f, false).apply { alpha = 0.6f })
            toggleView = null
        }
        parent.addView(row, matchWrap())
        return toggleView
    }

    private fun effectSlider(
        parent: LinearLayout,
        labelText: String,
        min: Int,
        max: Int,
        start: Int,
        onChange: (Int) -> Unit
    ): SeekBar {
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        head.addView(label(labelText, 12f, false), LinearLayout.LayoutParams(0, -2, 1f))
        val valueView = label(labelOfStrength(start), 12f, false)
        head.addView(valueView)
        parent.addView(head, matchWrap())
        val bar = SeekBar(this).apply {
            this.max = (max - min).coerceAtLeast(1)
            progress = (start - min).coerceIn(0, this.max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    safe {
                        val v = min + p
                        valueView.text = labelOfStrength(v)
                        onChange(v)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        parent.addView(bar, matchWrap())
        return bar
    }

    private fun addTransportSlider(
        parent: LinearLayout,
        title: String,
        min: Int,
        max: Int,
        start: Int,
        format: (Int) -> String,
        onChange: (Int) -> Unit
    ) {
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        head.addView(label(title, 12f, true), LinearLayout.LayoutParams(0, -2, 1f))
        val clampedStart = start.coerceIn(min, max)
        val valueView = label(format(clampedStart), 12f, false)
        head.addView(valueView)
        parent.addView(head, matchWrap())
        val bar = SeekBar(this).apply {
            this.max = (max - min).coerceAtLeast(1)
            progress = (clampedStart - min).coerceAtLeast(0)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = min + p
                    valueView.text = format(v)
                    if (fromUser) safe { onChange(v) }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        parent.addView(bar, matchWrap())
    }

    // ---- custom presets ----

    private fun promptSavePreset() {
        val input = EditText(this).apply {
            hint = "Preset name"
            setSingleLine()
        }
        val pad = dp(16)
        input.setPadding(pad, pad, pad, pad)
        AlertDialog.Builder(this)
            .setTitle("Save preset")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                safe {
                    val name = input.text.toString().trim()
                    if (name.isEmpty()) {
                        toast("Enter a preset name")
                    } else if (AudioFx.saveCustomPreset(name)) {
                        renderChips()
                        presetValue?.text = "Preset: ${AudioFx.preset}"
                        toast("Preset saved: $name")
                    } else {
                        toast("That name is already used")
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun chipMenu(name: String) {
        val items = arrayOf("Rename preset", "Delete preset")
        AlertDialog.Builder(this)
            .setTitle(name)
            .setItems(items) { _, which ->
                safe {
                    if (which == 0) {
                        val input = EditText(this).apply { setText(name); setSingleLine() }
                        val pad = dp(16)
                        input.setPadding(pad, pad, pad, pad)
                        AlertDialog.Builder(this)
                            .setTitle("Rename preset")
                            .setView(input)
                            .setPositiveButton("Rename") { _, _ ->
                                safe {
                                    if (AudioFx.renameCustomPreset(name, input.text.toString())) {
                                        renderChips()
                                        presetValue?.text = "Preset: ${AudioFx.preset}"
                                        toast("Preset renamed")
                                    } else {
                                        toast("That name is already used")
                                    }
                                }
                            }
                            .setNegativeButton("Cancel", null).show()
                    } else {
                        AudioFx.deleteCustomPreset(name)
                        renderChips()
                        presetValue?.text = "Preset: ${AudioFx.preset}"
                        toast("Preset deleted")
                    }
                }
            }
            .show()
    }

    // ---- state ----

    private fun refreshAfterCurveDrag() {
        val label = "Preset: ${AudioFx.preset}"
        if (presetValue?.text != label) {
            presetValue?.text = label
            renderChips()
        }
        if (!trackingBand) syncBands()
    }

    private fun refreshUi() {
        styleToggleOrNull(eqToggle, AudioFx.eqOn)
        styleToggleOrNull(bassToggle, AudioFx.bassOn)
        styleToggleOrNull(virtualizerToggle, AudioFx.virtualizerOn)
        styleToggleOrNull(loudnessToggle, AudioFx.loudOn)
        styleToggleOrNull(normaliseToggle, AudioFx.normaliseOn)
        presetValue?.text = "Preset: ${AudioFx.preset}"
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
        val chips = presetChips ?: return
        chips.removeAllViews()
        val p = ThemeManager.palette(this)
        val customNames = AudioFx.customPresets().map { it.first }.toSet()
        AudioFx.allPresetNames().forEach { name ->
            val selected = name == AudioFx.preset
            val chip = TextView(this).apply {
                text = name
                textSize = 12f
                gravity = Gravity.CENTER
                maxLines = 1
                isSingleLine = true
                setPadding(dp(12), dp(7), dp(12), dp(7))
                isSelected = selected
                setTextColor(if (selected) Color.WHITE else p.textSecondary)
                background = GradientDrawable().apply {
                    cornerRadius = dp(18).toFloat()
                    setColor(if (selected) p.accent else ThemeManager.withAlpha(p.cardStroke, 0.35f))
                }
                if (!selected && name != AudioFx.PRESET_CUSTOM) {
                    setOnClickListener {
                        safe {
                            AudioFx.applyPreset(name)
                            refreshUi()
                        }
                    }
                }
                if (name in customNames) {
                    setOnLongClickListener {
                        safe { chipMenu(name) }
                        true
                    }
                }
            }
            chips.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(7) })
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
            cornerRadius = dp(16).toFloat()
            setColor(if (on) p.accent else ThemeManager.withAlpha(p.cardStroke, 0.3f))
            setStroke(dp(1), if (on) p.accent else p.cardStroke)
        }
        view.setPadding(dp(14), dp(6), dp(14), dp(6))
    }

    private fun toggle(on: Boolean, onClick: () -> Unit): TextView =
        TextView(this).apply {
            styleToggle(this, on)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    // ---- small builders ----

    private fun card(): LinearLayout = LinearLayout(this).apply {
        id = R.id.fx_card
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(16))
    }

    private fun cardLp() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }

    private fun unsupported(): TextView = label("Not supported by this device", 12f, false)
        .apply { alpha = 0.6f; setPadding(0, dp(8), 0, 0) }

    private fun sectionLabel(text: String): TextView = label(text, 14f, true)
        .apply { setPadding(0, dp(20), 0, dp(2)) }

    private fun label(text: String, size: Float, bold: Boolean): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun freqLabel(hz: Int): String =
        if (hz >= 1000) "${"%.1f".format(hz / 1000f)} kHz" else "$hz Hz"

    private fun dbText(db: Float): String = when {
        db > 0f -> "+${"%.1f".format(db)} dB"
        else -> "${"%.1f".format(db)} dB"
    }

    private fun labelOfStrength(value: Int): String = "${value / 10}%"

    private fun balanceText(value: Int): String = when {
        value == 0 -> "Centre"
        value < 0 -> "Left ${-value}%"
        else -> "Right $value%"
    }

    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = android.widget.Toast.makeText(
        this, message, android.widget.Toast.LENGTH_SHORT
    ).show()
}
