package com.masud.musicplayer

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/**
 * Design Studio: accent colour, background depth, clay roundness, clay depth and text size,
 * with a live preview. Every change is saved at once and repainted through [ThemeManager],
 * so the whole app updates with no restart. Light and Dark keep separate designs.
 */
class DesignStudioActivity : Activity() {

    private lateinit var root: LinearLayout
    private lateinit var previewCard: LinearLayout
    private lateinit var previewTitle: TextView
    private lateinit var previewArtist: TextView
    private lateinit var modeLight: TextView
    private lateinit var modeDark: TextView
    private lateinit var accentRow: LinearLayout
    private lateinit var radiusValue: TextView

    private var editDark = true
    private var design: Design = DesignStore.defaults(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        editDark = ThemeManager.isDark(this)
        design = DesignStore.get(this, editDark)
        buildUi()
        ThemeManager.apply(this)
        renderPreview()
    }

    // ---- ui ----

    private fun buildUi() {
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
        header.addView(title("Design Studio"), LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header, matchWrap())

        root.addView(
            sub("Changes apply at once. Light and Dark keep separate designs.")
                .apply { setPadding(0, dp(2), 0, dp(14)) },
            matchWrap()
        )

        // Mode selector
        val modes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        modeLight = modeTab("Light") { switchMode(false) }
        modeDark = modeTab("Dark") { switchMode(true) }
        modes.addView(modeLight, weight())
        modes.addView(modeDark, weight())
        root.addView(modes, matchWrap())
        renderModeTabs()

        // v2.4: theme presets right inside the studio.
        root.addView(section("Theme preset"))
        val presets = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            ThemePresets.NEON to "Neon",
            ThemePresets.SUNSET to "Sunset",
            ThemePresets.OCEAN to "Ocean",
            ThemePresets.MONO to "Mono"
        ).forEach { (id, label) ->
            val tab = segment(label, design.preset == id) {
                update(design.copy(preset = id, accent = ThemePresets.accent(id, editDark), bgShift = 0))
                buildUi()
                ThemeManager.apply(this)
                renderPreview()
            }
            presets.addView(tab, weight())
        }
        root.addView(presets, matchWrap())

        // Live preview
        root.addView(section("Live preview"))
        previewCard = buildPreview()
        root.addView(previewCard, LinearLayout.LayoutParams(-1, -2))

        // Accent
        root.addView(section("Accent colour"))
        accentRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(accentRow, LinearLayout.LayoutParams(-1, -2))
        renderAccentDots()

        addSlider("Custom hue", 0, 359, DesignStore.hueOf(design.accent).toInt(), { "$it°" }) { hue ->
            update(design.copy(accent = DesignStore.accentFromHue(hue.toFloat(), editDark)))
            renderAccentDots()
        }

        // Shape and depth
        root.addView(section("Clay shape"))
        addSlider("Background depth", -100, 100, design.bgShift, { shiftText(it) }) { shift ->
            update(design.copy(bgShift = shift))
        }
        radiusValue = TextView(this)
        addSlider("Clay roundness", 8, 32, design.radiusDp, { "$it dp" }) { radius ->
            update(design.copy(radiusDp = radius))
        }

        root.addView(section("Clay depth"))
        val depths = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Soft", "Medium", "Deep").forEachIndexed { index, name ->
            val tab = segment(name, design.depth == index + 1) {
                update(design.copy(depth = index + 1))
                buildUi()
                ThemeManager.apply(this)
                renderPreview()
            }
            depths.addView(tab, weight())
        }
        root.addView(depths, matchWrap())

        root.addView(section("Text size"))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Small", "Normal", "Large").forEachIndexed { index, name ->
            val tab = segment(name, design.textStep == index) {
                update(design.copy(textStep = index))
                buildUi()
                ThemeManager.apply(this)
                renderPreview()
            }
            texts.addView(tab, weight())
        }
        root.addView(texts, matchWrap())

        // Actions
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(22), 0, 0)
        }
        val save = Button(this).apply {
            text = "Save & close"
            isAllCaps = false
            setOnClickListener {
                DesignStore.save(this@DesignStudioActivity, editDark, design)
                toast("Design saved")
                finish()
            }
        }
        val reset = Button(this).apply {
            text = "Reset"
            isAllCaps = false
            setOnClickListener {
                design = DesignStore.reset(this@DesignStudioActivity, editDark)
                buildUi()
                ThemeManager.apply(this@DesignStudioActivity)
                renderPreview()
                toast("Design reset")
            }
        }
        actions.addView(reset, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginEnd = dp(6) })
        actions.addView(save, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginStart = dp(6) })
        root.addView(actions, matchWrap())
    }

    private fun buildPreview(): LinearLayout {
        val card = LinearLayout(this).apply {
            id = R.id.studio_card
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        card.addView(sub("LIVE PREVIEW").apply { letterSpacing = 0.18f })
        previewTitle = title("Midnight Drive").apply {
            setPadding(0, dp(6), 0, 0)
            textSize = 17f
        }
        card.addView(previewTitle)
        previewArtist = sub("MASUD STUDIO").apply { setPadding(0, dp(2), 0, dp(10)) }
        card.addView(previewArtist)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val play = ImageButton(this).apply {
            id = R.id.studio_play
            setImageResource(R.drawable.ic_play)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            contentDescription = "Preview play"
            setOnClickListener { ClayMotion.pulse(it) }
        }
        controls.addView(play, LinearLayout.LayoutParams(dp(46), dp(46)))
        val bar = SeekBar(this).apply {
            max = 100
            progress = 52
            contentDescription = "Preview progress"
        }
        controls.addView(bar, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
        card.addView(controls, matchWrap())
        card.addView(sub("1:24 / 3:48").apply { setPadding(dp(2), dp(4), 0, 0) })
        return card
    }

    private fun renderPreview() {
        ThemeManager.paintWith(previewCard, design, editDark)
        val p = ThemeManager.paletteFor(design, editDark)
        previewArt = p
    }

    private var previewArt: ThemeManager.Palette? = null

    private fun renderAccentDots() {
        accentRow.removeAllViews()
        val p = ThemeManager.paletteFor(design, editDark)
        DesignStore.presetAccents.forEach { color ->
            val selected = color == design.accent
            val dot = View(this)
            dot.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
                setStroke(dp(if (selected) 3 else 1), if (selected) p.textPrimary else p.cardStroke)
            }
            dot.elevation = dp(if (selected) 6 else 2).toFloat()
            dot.contentDescription = "Accent preset"
            dot.setOnClickListener {
                update(design.copy(accent = color))
                renderAccentDots()
            }
            val lp = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(9) }
            accentRow.addView(dot, lp)
        }
    }

    private fun renderModeTabs() {
        val p = ThemeManager.paletteFor(design, editDark)
        listOf(modeLight to false, modeDark to true).forEach { (view, isDarkMode) ->
            val active = isDarkMode == editDark
            view.isSelected = active
            view.setTextColor(if (active) p.accent else p.textSecondary)
            view.background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(if (active) ThemeManager.withAlpha(p.accent, 0.16f) else Color.TRANSPARENT)
                setStroke(dp(1), if (active) p.accent else p.cardStroke)
            }
        }
    }

    private fun switchMode(dark: Boolean) {
        if (editDark == dark) return
        editDark = dark
        // Editing a mode also makes it the active appearance, so the preview and the app agree.
        ThemeManager.setDark(this, dark)
        design = DesignStore.get(this, dark)
        buildUi()
        ThemeManager.apply(this)
        renderPreview()
    }

    // ---- change plumbing ----

    private fun update(newDesign: Design) {
        design = newDesign
        DesignStore.save(this, editDark, design)
        if (editDark == ThemeManager.isDark(this)) {
            // Repaint this screen and the window chrome with the new values right away.
            ThemeManager.apply(this, root)
        }
        ThemeManager.paintWith(previewCard, design, editDark)
    }

    // ---- small builders ----

    private fun addSlider(
        label: String,
        min: Int,
        max: Int,
        start: Int,
        format: (Int) -> String,
        onChange: (Int) -> Unit
    ) {
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        head.addView(sub(label), LinearLayout.LayoutParams(0, -2, 1f))
        val valueView = sub(format(start))
        head.addView(valueView)
        root.addView(head, matchWrap())
        val bar = SeekBar(this).apply {
            this.max = max - min
            progress = start - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    val v = min + progress
                    valueView.text = format(v)
                    if (fromUser) onChange(v)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        root.addView(bar, LinearLayout.LayoutParams(-1, -2))
    }

    private fun modeTab(text: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(12))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }.also {
            it.layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f)
        }

    private fun segment(text: String, active: Boolean, onClick: () -> Unit): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, dp(11), 0, dp(11))
            isSelected = active
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            val p = ThemeManager.paletteFor(design, editDark)
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(if (active) ThemeManager.withAlpha(p.accent, 0.18f) else Color.TRANSPARENT)
                setStroke(dp(1), if (active) p.accent else p.cardStroke)
            }
            setTextColor(if (active) p.accent else p.textSecondary)
        }.also {
            it.layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginEnd = dp(6)
            }
        }

    private fun section(text: String): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(20), 0, dp(8))
        }

    private fun title(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 21f
        setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun sub(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 12f
    }

    private fun shiftText(shift: Int): String = when {
        shift == 0 -> "Base"
        shift > 0 -> "+$shift lighter"
        else -> "$shift deeper"
    }

    private fun weight() = LinearLayout.LayoutParams(0, -2, 1f)
    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) = ClaySnack.show(this, message)
}
