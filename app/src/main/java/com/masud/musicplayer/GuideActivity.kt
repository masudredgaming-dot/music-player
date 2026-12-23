package com.masud.musicplayer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/**
 * Live Bengali Feature Guide (v2.5). Every real feature is listed in groups with:
 * a Bengali name + English name, a short Bengali explanation, a "কীভাবে ব্যবহার করবেন"
 * step line, a small code-drawn live demo, and a real button that opens the actual screen
 * or runs the actual action. A Bengali/English search box filters the list and a local
 * "নতুন কী আছে" card lists the latest version changes (Driven by [GuideData]).
 */
class GuideActivity : Activity() {

    private lateinit var listView: ListView
    private lateinit var searchInput: EditText
    private lateinit var emptyView: TextView
    // v4.0.0 crash fix: the adapter needs the attached Activity context (resources), so it
    // must be created lazily. Creating it as a field ran before attach() and crashed the
    // Guide with NullPointerException on every open.
    private val adapter: GuideAdapter by lazy { GuideAdapter() }
    private val items = ArrayList<GuideItem>()

    private sealed class GuideItem {
        data class Section(val title: String) : GuideItem()
        data class Feature(val feature: GuideFeature) : GuideItem()
        data class WhatsNew(val points: List<String>) : GuideItem()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        buildUi()
        ThemeManager.apply(this)
        applyFilter("")
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 0)
            background = null
        }

        // ---- top bar ----
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(14), dp(4))
        }
        val back = ImageButton(this).apply {
            setImageResource(R.drawable.ic_back)
            background = null
            contentDescription = "Back"
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { finish() }
        }
        bar.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), 0, 0, 0)
        }
        val title = GradientTextView(this).apply {
            text = "গাইড"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        }
        val sub = TextView(this).apply {
            text = "Feature Guide • সব ফিচার সহজ বাংলায়"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }
        titles.addView(title)
        titles.addView(sub)
        bar.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(bar, LinearLayout.LayoutParams(-1, -2))

        // ---- search box ----
        val searchWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(2), dp(16), dp(8))
        }
        searchInput = EditText(this).apply {
            hint = "ফিচার খুঁজুন (বাংলা বা English)"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            isSingleLine = true
            maxLines = 1
            setPadding(dp(14), dp(10), dp(14), dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    applyFilter(s?.toString().orEmpty())
                }
            })
        }
        searchWrap.addView(searchInput, LinearLayout.LayoutParams(-1, dp(46)))
        root.addView(searchWrap, LinearLayout.LayoutParams(-1, -2))

        // ---- list + empty state ----
        val body = FrameLayout(this)
        listView = ListView(this).apply {
            divider = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            dividerHeight = dp(6)
            clipToPadding = false
            setPadding(dp(14), 0, dp(14), dp(28))
            adapter = this@GuideActivity.adapter
            isTextFilterEnabled = false
        }
        body.addView(listView, FrameLayout.LayoutParams(-1, -1))
        emptyView = TextView(this).apply {
            text = "কোনো ফিচার পাওয়া যায়নি।\nঅন্য শব্দ দিয়ে খুঁজুন।"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(24), dp(24), dp(24), dp(24))
            visibility = View.GONE
        }
        body.addView(emptyView, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        listView.emptyView = emptyView
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        MotionEngine.installEdgeBack(this)
    }

    private fun applyFilter(query: String) {
        val q = query.trim()
        items.clear()
        if (q.isEmpty()) {
            items.add(GuideItem.WhatsNew(GuideData.whatsNew))
        }
        val found = GuideData.grouped(GuideData.search(q))
        var lastGroup = ""
        for (f in found) {
            if (f.group != lastGroup) {
                lastGroup = f.group
                items.add(GuideItem.Section(f.group))
            }
            items.add(GuideItem.Feature(f))
        }
        adapter.notifyDataSetChanged()
        try {
            listView.setSelection(0)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    override fun onResume() {
        super.onResume()
        // Keep colours and switches in sync after the user changes a theme in another screen.
        ThemeManager.applyIfChanged(this)
        adapter.notifyDataSetChanged()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun runAction(action: GuideAction) {
        try {
            when (action) {
                GuideAction.NONE -> {}
                GuideAction.OPEN_NOW_PLAYING -> {
                    startActivity(Intent(this, NowPlayingActivity::class.java))
                    @Suppress("DEPRECATION")
                    overridePendingTransition(R.anim.clay_enter, R.anim.clay_exit)
                }
                GuideAction.OPEN_LIBRARY -> openTab(MainActivity.TAB_LIBRARY)
                GuideAction.OPEN_PLAYLISTS -> openTab(MainActivity.TAB_PLAYLIST)
                GuideAction.OPEN_HOME -> openTab(MainActivity.TAB_HOME)
                GuideAction.OPEN_SETTINGS -> openTab(MainActivity.TAB_SETTINGS)
                GuideAction.OPEN_SOUND_SCREEN -> startActivity(Intent(this, AudioTuneActivity::class.java))
                GuideAction.OPEN_SOUND_SHEET -> {
                    startActivity(Intent(this, SoundSheetActivity::class.java))
                    @Suppress("DEPRECATION")
                    overridePendingTransition(R.anim.sheet_in, R.anim.sheet_stay)
                }
                GuideAction.OPEN_DESIGN_STUDIO -> startActivity(Intent(this, DesignStudioActivity::class.java))
                GuideAction.OPEN_DOWNLOAD -> DownloadActivity.open(this)
                GuideAction.OPEN_SLEEP_DIALOG -> showSleepTimerDialog()
                GuideAction.OPEN_QUEUE -> startActivity(Intent(this, QueueActivity::class.java))
                GuideAction.OPEN_UNFAV -> startActivity(Intent(this, UnfavActivity::class.java))
                GuideAction.OPEN_FAVORITES -> SongListActivity.start(this, "Favorites", UserData.favorites(this), null)
                GuideAction.OPEN_PERMISSIONS -> startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                )
                GuideAction.OPEN_STATS -> startActivity(Intent(this, ListeningStatsActivity::class.java))
                GuideAction.OPEN_SEARCH -> SearchActivity.open(this)
                GuideAction.OPEN_UPDATES -> startActivity(Intent(this, UpdateCenterActivity::class.java))
            }
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "guide action")
            ClaySnack.show(this, "স্ক্রিনটি খোলা যায়নি। আবার চেষ্টা করুন।")
        }
    }

    private fun openTab(tab: Int) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_TAB, tab)
        )
    }

    /** Same real sleep timer dialog as Settings, opened directly from the guide. */
    private fun showSleepTimerDialog() {
        val presets = SleepTimerMath.presets
        val choices = Array(presets.size + 4) { i ->
            when {
                i < presets.size -> "${presets[i]} minutes"
                i == presets.size -> "End of current song"
                i == presets.size + 1 -> "End of queue"
                i == presets.size + 2 -> "Custom…"
                else -> "Turn off timer"
            }
        }
        AlertDialog.Builder(this).setTitle("Sleep timer")
            .setItems(choices) { _, which ->
                when {
                    which < presets.size -> { Player.setSleepTimer(presets[which]); toast("Sleep timer set for ${presets[which]} minutes. Volume fades out first.") }
                    which == presets.size -> { Player.setSleepEndOfSong(); toast("Music stops at the end of this song. Volume fades out first.") }
                    which == presets.size + 1 -> { Player.setSleepEndOfQueue(); toast("Music stops at the end of the queue. Volume fades out first.") }
                    which == presets.size + 2 -> {
                        val input = EditText(this).apply {
                            hint = "Minutes (1–1440)"
                            inputType = android.text.InputType.TYPE_CLASS_NUMBER
                        }
                        AlertDialog.Builder(this).setTitle("Custom sleep timer").setView(input)
                            .setPositiveButton("Start") { _, _ ->
                                val minutes = input.text.toString().toIntOrNull()
                                if (minutes == null || minutes !in 1..1440) {
                                    toast("Enter 1 to 1440 minutes")
                                } else {
                                    Player.setSleepTimer(minutes)
                                    toast("Sleep timer set for $minutes minutes")
                                }
                            }.setNegativeButton("Cancel", null).show()
                    }
                    else -> { Player.cancelSleepTimer(); toast("Sleep timer turned off") }
                }
            }.show()
    }

    private fun toast(message: String) = ClaySnack.show(this, message)

    // ---------------------------------------------------------------- adapter

    private inner class GuideAdapter : BaseAdapter() {

        private val density: Float by lazy { resources.displayMetrics.density }
        private var cachedKey = 0
        private var cardBg: Drawable? = null
        private var buttonBg: Drawable? = null
        private var iconBg: Drawable? = null

        private fun ensureDrawables(p: ThemeManager.Palette) {
            val key = 31 * (31 * (p.accent + if (p.dark) 1 else 0) + p.radiusDp.toInt()) + p.elevation.toInt()
            if (key == cachedKey && cardBg != null) return
            cachedKey = key
            cardBg = ThemeManager.clayCardDrawable(applicationContext, p.radiusDp)
            buttonBg = ThemeManager.clayButtonDrawable(applicationContext, primary = true)
            iconBg = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ThemeManager.withAlpha(p.accent, 0.18f))
                setStroke((1.2f * density).toInt().coerceAtLeast(1), ThemeManager.withAlpha(p.accent, 0.40f))
            }
        }

        override fun getCount(): Int = items.size

        override fun getItem(position: Int): Any = items[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getViewTypeCount(): Int = 3

        override fun getItemViewType(position: Int): Int = when (items[position]) {
            is GuideItem.Feature -> 1
            is GuideItem.WhatsNew -> 2
            else -> 0
        }

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val item = items[position]
            return when (item) {
                is GuideItem.Section -> bindSection(convertView, item.title)
                is GuideItem.WhatsNew -> bindWhatsNew(convertView, item.points)
                is GuideItem.Feature -> bindFeature(convertView, item.feature)
            }
        }

        private fun bindSection(convertView: View?, title: String): View {
            val tv = (convertView as? TextView) ?: TextView(this@GuideActivity).apply {
                layoutParams = AbsListView.LayoutParams(-1, -2)
                setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                letterSpacing = 0.06f
                isSelected = true
                setPadding(dp(6), dp(16), dp(6), dp(6))
            }
            tv.text = title
            ThemeManager.styleText(tv, ThemeManager.palette(this@GuideActivity))
            return tv
        }

        private fun bindWhatsNew(convertView: View?, points: List<String>): View {
            val holder: WhatsHolder
            val card: LinearLayout
            if (convertView is LinearLayout && convertView.tag is WhatsHolder) {
                card = convertView
                holder = convertView.tag as WhatsHolder
            } else {
                card = LinearLayout(this@GuideActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    layoutParams = AbsListView.LayoutParams(-1, -2)
                }
                val title = TextView(this@GuideActivity).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
                }
                val sub = TextView(this@GuideActivity).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(0, dp(3), 0, dp(8))
                }
                val body = LinearLayout(this@GuideActivity).apply { orientation = LinearLayout.VERTICAL }
                card.addView(title)
                card.addView(sub)
                card.addView(body)
                holder = WhatsHolder(title, sub, body)
                card.tag = holder
                ClayMotion.install(card)
            }
            val p = ThemeManager.palette(this@GuideActivity)
            ensureDrawables(p)
            holder.title.text = "নতুন কী আছে — v${GuideData.APP_VERSION}"
            holder.sub.text = "সর্বশেষ আপডেটে যা যা যোগ বা বদল হয়েছে"
            holder.body.removeAllViews()
            points.forEachIndexed { i, line ->
                val row = TextView(this@GuideActivity).apply {
                    text = "${i + 1}. $line"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setLineSpacing(dp(3).toFloat(), 1f)
                    setPadding(0, dp(4), 0, dp(4))
                }
                holder.body.addView(row, LinearLayout.LayoutParams(-1, -2))
            }
            card.background = cardBg
            card.elevation = p.elevation * 0.5f * density
            ThemeManager.styleText(card, p)
            holder.title.setTextColor(p.accent)
            return card
        }

        private fun bindFeature(convertView: View?, feature: GuideFeature): View {
            val holder: FeatureHolder
            val card: LinearLayout
            if (convertView is LinearLayout && convertView.tag is FeatureHolder) {
                card = convertView
                holder = convertView.tag as FeatureHolder
            } else {
                card = LinearLayout(this@GuideActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(13), dp(14), dp(12))
                    layoutParams = AbsListView.LayoutParams(-1, -2)
                }
                // top row: icon + names
                val top = LinearLayout(this@GuideActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val iconWrap = FrameLayout(this@GuideActivity)
                val icon = ImageView(this@GuideActivity).apply {
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                    setPadding(dp(9), dp(9), dp(9), dp(9))
                }
                iconWrap.addView(icon, FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER))
                top.addView(iconWrap, LinearLayout.LayoutParams(dp(40), dp(40)))
                val names = LinearLayout(this@GuideActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), 0, 0, 0)
                }
                val nameBn = TextView(this@GuideActivity).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
                    maxLines = 2
                }
                val nameEn = TextView(this@GuideActivity).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    maxLines = 2
                }
                names.addView(nameBn)
                names.addView(nameEn)
                top.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
                card.addView(top, LinearLayout.LayoutParams(-1, -2))

                // explanation + steps
                val what = TextView(this@GuideActivity).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setLineSpacing(dp(2).toFloat(), 1f)
                    setPadding(0, dp(8), 0, 0)
                }
                val how = TextView(this@GuideActivity).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setLineSpacing(dp(2).toFloat(), 1f)
                    setPadding(0, dp(5), 0, 0)
                }
                card.addView(what, LinearLayout.LayoutParams(-1, -2))
                card.addView(how, LinearLayout.LayoutParams(-1, -2))

                // live demo + real action button
                val bottom = LinearLayout(this@GuideActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(9), 0, 0)
                }
                val demo = GuideDemoView(this@GuideActivity).apply {
                    contentDescription = "Live demo"
                }
                bottom.addView(demo, LinearLayout.LayoutParams(0, dp(58), 1f))
                val go = Button(this@GuideActivity).apply {
                    isAllCaps = false
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
                    minWidth = 0
                    minimumWidth = 0
                    minHeight = 0
                    minimumHeight = 0
                    setPadding(dp(14), dp(8), dp(14), dp(8))
                    stateListAnimator = null
                    setOnClickListener { }
                }
                bottom.addView(go, LinearLayout.LayoutParams(-2, dp(38)).apply { marginStart = dp(10) })
                card.addView(bottom, LinearLayout.LayoutParams(-1, -2))

                holder = FeatureHolder(iconWrap, icon, nameBn, nameEn, what, how, demo, go, bottom)
                card.tag = holder
                ClayMotion.install(card)
            }
            val p = ThemeManager.palette(this@GuideActivity)
            ensureDrawables(p)
            card.background = cardBg
            card.elevation = p.elevation * 0.42f * density

            holder.icon.setImageResource(feature.iconRes)
            holder.icon.imageTintList = ColorStateList.valueOf(p.accent)
            holder.iconWrap.background = iconBg
            holder.nameBn.text = feature.nameBn
            holder.nameEn.text = feature.nameEn
            holder.what.text = feature.whatBn
            holder.how.text = "কীভাবে ব্যবহার করবেন: ${feature.howBn}"
            holder.demo.demo = feature.demo
            val hasAction = feature.action != GuideAction.NONE
            holder.go.visibility = if (hasAction) View.VISIBLE else View.GONE
            holder.go.text = feature.actionLabel
            holder.go.background = buttonBg
            ThemeManager.styleText(card, p)
            if (hasAction) {
                holder.go.setTextColor(Color.WHITE)
                holder.go.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
                holder.go.setOnClickListener {
                    ClayMotion.pulse(holder.go)
                    runAction(feature.action)
                }
            } else {
                holder.go.setOnClickListener(null)
            }
            // Card tap also runs the real action when one exists (except the switch-like button).
            if (hasAction) {
                card.setOnClickListener {
                    ClayMotion.pulse(card)
                    runAction(feature.action)
                }
                card.isClickable = true
                card.isFocusable = true
            } else {
                card.setOnClickListener(null)
                card.isClickable = false
                card.isFocusable = false
            }
            return card
        }
    }

    private class FeatureHolder(
        val iconWrap: FrameLayout,
        val icon: ImageView,
        val nameBn: TextView,
        val nameEn: TextView,
        val what: TextView,
        val how: TextView,
        val demo: GuideDemoView,
        val go: Button,
        val bottom: LinearLayout
    )

    private class WhatsHolder(
        val title: TextView,
        val sub: TextView,
        val body: LinearLayout
    )

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, GuideActivity::class.java)
            if (context is Activity) MotionEngine.startPush(context, intent) else context.startActivity(intent)
        }
    }
}
