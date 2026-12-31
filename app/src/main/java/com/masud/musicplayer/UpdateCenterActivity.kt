package com.masud.musicplayer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * "সব আপডেট" (All updates) screen (v2.6).
 *
 * Lists every GitHub release, newest first: version, date, size, numbered notes, an
 * installed badge and a newer badge. The newest release downloads and installs inside
 * the app (with browser fallback); older releases and Source ZIPs open in the browser.
 * Works offline with the last cached list and a Retry button.
 */
class UpdateCenterActivity : Activity() {

    private lateinit var summary: TextView
    private lateinit var status: TextView
    private lateinit var retry: Button
    private lateinit var cards: LinearLayout
    private lateinit var refreshBtn: ImageButton

    private val releases = ArrayList<UpdateInfo>()
    private var loading = false
    private var errorText: String? = null
    private var fromCache = false

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        buildUi()
        ThemeManager.apply(this)
        load()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val root = FrameLayout(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), 0)
        }

        // ---- top bar ----
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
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
            text = "সব আপডেট"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 25f)
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            gradientAnimated = true
        }
        val sub = TextView(this).apply {
            text = "All updates • GitHub Releases"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }
        titles.addView(title)
        titles.addView(sub)
        bar.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        refreshBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_refresh)
            background = null
            contentDescription = "Refresh updates"
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { load() }
        }
        bar.addView(refreshBtn, LinearLayout.LayoutParams(dp(44), dp(44)))
        column.addView(bar, LinearLayout.LayoutParams(-1, -2))

        // ---- installed + status ----
        summary = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            setPadding(dp(4), dp(6), dp(4), dp(2))
        }
        column.addView(summary, LinearLayout.LayoutParams(-1, -2))

        status = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(4), dp(2), dp(4), dp(6))
            visibility = View.GONE
        }
        column.addView(status, LinearLayout.LayoutParams(-1, -2))

        retry = Button(this).apply {
            text = "আবার চেষ্টা করো"
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setOnClickListener { load() }
            visibility = View.GONE
        }
        column.addView(retry, LinearLayout.LayoutParams(-1, dp(46)))

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
        }
        cards = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(28))
        }
        scroll.addView(cards, FrameLayout.LayoutParams(-1, -2))
        column.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        root.addView(column, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        MotionEngine.installEdgeBack(this)
    }

    private fun load() {
        loading = true
        errorText = null
        val cached = UpdateChecker.cachedReleases(this)
        if (cached.isNotEmpty()) {
            releases.clear()
            releases.addAll(cached)
            fromCache = true
        }
        render()
        UpdateChecker.fetchReleases(this) { res ->
            if (isFinishing || isDestroyed) return@fetchReleases
            loading = false
            fromCache = res.fromCache
            if (res.releases.isNotEmpty()) {
                releases.clear()
                releases.addAll(res.releases)
            }
            errorText = when {
                !res.ok && releases.isNotEmpty() ->
                    (res.errorBn ?: "আপডেটের তালিকা আনা যায়নি।") + " নিচে শেষবারের তালিকা দেখানো হচ্ছে।"
                !res.ok -> res.errorBn ?: "আপডেটের তালিকা আনা যায়নি। ইন্টারনেট চেক করে আবার চেষ্টা করো।"
                res.fallback -> "GitHub API এখন কাজ করছে না, তাই Atom ফিড থেকে তালিকা দেখানো হচ্ছে।"
                else -> null
            }
            render()
        }
    }

    private fun render() {
        val p = ThemeManager.palette(this)
        val installed = UpdateChecker.installedVersion(this)
        val latest = releases.firstOrNull()?.versionName
        summary.text = "আপনার ফোনে আছে: v$installed" + (if (latest != null) "   •   সর্বশেষ: v$latest" else "")
        summary.setTextColor(p.accent)

        val statusMsg = when {
            loading && releases.isNotEmpty() -> "নতুন তালিকা আনা হচ্ছে…"
            loading -> "GitHub থেকে সব রিলিজের তালিকা আনা হচ্ছে…"
            else -> errorText
        }
        if (statusMsg.isNullOrBlank()) {
            status.visibility = View.GONE
        } else {
            status.visibility = View.VISIBLE
            status.text = statusMsg
            status.setTextColor(if (loading) p.textSecondary else p.textPrimary)
        }
        retry.visibility = if (!loading && errorText != null) View.VISIBLE else View.GONE
        refreshBtn.alpha = if (loading) 0.45f else 1f
        refreshBtn.isEnabled = !loading

        cards.removeAllViews()
        if (releases.isEmpty() && !loading) {
            val empty = TextView(this).apply {
                text = "কোনো রিলিজ পাওয়া যায়নি।\nইন্টারনেট চেক করে 'আবার চেষ্টা করো' ট্যাপ করো, অথবা ব্রাউজারে GitHub Releases খোলো।"
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(p.textSecondary)
                setPadding(dp(18), dp(34), dp(18), dp(18))
            }
            cards.addView(empty, LinearLayout.LayoutParams(-1, -2))
            val open = actionButton("GitHub Releases ব্রাউজারে খোলো", primary = false)
            open.setOnClickListener {
                if (!UpdateChecker.openInBrowser(this, ReleaseParser.RELEASES_PAGE)) {
                    ClaySnack.show(this, "ব্রাউজার পাওয়া যায়নি")
                }
            }
            cards.addView(open, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(6) })
            return
        }
        for (r in releases) {
            cards.addView(buildCard(r, installed, latest), LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(12)
            })
        }
    }

    private fun buildCard(r: UpdateInfo, installed: String, latest: String?): View {
        val p = ThemeManager.palette(this)
        val d = resources.displayMetrics.density
        val isInstalled = r.versionName == installed
        val isNew = ReleaseParser.isNewer(r.versionName, installed)
        val isNewest = r.versionName == latest
        val accentForCard = when {
            isInstalled -> 0xFF22C55E.toInt()
            isNew -> p.accent
            else -> p.accent2
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = ThemeManager.claySurface(
                p, p.radiusDp * d,
                ThemeManager.blend(p.cardTop, accentForCard, if (p.dark) 0.16f else 0.10f),
                ThemeManager.blend(p.cardBottom, p.accent3, if (p.dark) 0.08f else 0.06f),
                shadowAlpha = 0.64f, glow = isNew || isNewest, glowColor = accentForCard,
                strokeColor = ThemeManager.withAlpha(
                    ThemeManager.blend(accentForCard, p.highlight, 0.35f), if (p.dark) 0.72f else 0.55f
                )
            )
            elevation = p.elevation * 0.45f * d
        }

        // Version + badges.
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val ver = TextView(this).apply {
            text = "v${r.versionName}"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            setTextColor(p.textPrimary)
        }
        top.addView(ver)
        if (isInstalled) {
            top.addView(badge("আপনার ফোনে আছে", if (p.dark) 0xFF15803D.toInt() else 0xFF166534.toInt()))
        }
        if (isNew) {
            top.addView(badge(
                "নতুন",
                ThemeManager.blend(p.accentDeep, p.accent, 0.38f),
                ThemeManager.blend(p.accentDeep, p.accent2, 0.34f)
            ))
        }
        if (isNewest && !isInstalled) {
            top.addView(badge(
                "সর্বশেষ",
                ThemeManager.blend(p.accentDeep, p.accent3, 0.38f),
                ThemeManager.blend(p.accentDeep, p.accent4, 0.34f)
            ))
        }
        card.addView(top, LinearLayout.LayoutParams(-1, -2))

        // Date • size • release name.
        val metaParts = ArrayList<String>(4)
        val date = r.dateText()
        if (date.isNotBlank()) metaParts.add(date)
        val size = r.sizeText()
        if (size.isNotBlank()) metaParts.add(size)
        val cleanTitle = r.title.removePrefix("Music Player").trim().trimStart('-', '–', '—').trim()
        if (cleanTitle.isNotBlank() && !cleanTitle.equals("v${r.versionName}", true)) metaParts.add("Music Player $cleanTitle")
        if (metaParts.isNotEmpty()) {
            val meta = TextView(this).apply {
                text = metaParts.joinToString("  •  ")
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(p.textSecondary)
                setPadding(0, dp(2), 0, 0)
            }
            card.addView(meta, LinearLayout.LayoutParams(-1, -2))
        }

        // Numbered notes.
        val notes = TextView(this).apply {
            text = r.notesText()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(dp(3).toFloat(), 1f)
            setTextColor(p.textPrimary)
            setPadding(0, dp(9), 0, dp(4))
        }
        card.addView(notes, LinearLayout.LayoutParams(-1, -2))

        // Buttons.
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        val download = actionButton("Download APK", primary = true)
        download.setOnClickListener {
            if (isNewest) {
                startNewestInstall(r)
            } else {
                if (!UpdateChecker.openInBrowser(this, r.apkUrl)) {
                    ClaySnack.show(this, "ব্রাউজার পাওয়া যায়নি")
                }
            }
        }
        row1.addView(download, LinearLayout.LayoutParams(0, dp(42), if (isNewest) 1.15f else 1f))
        if (isNewest) {
            val browser = actionButton("ব্রাউজারে", primary = false)
            browser.setOnClickListener {
                if (!UpdateChecker.openInBrowser(this, r.apkUrl)) {
                    ClaySnack.show(this, "ব্রাউজার পাওয়া যায়নি")
                }
            }
            row1.addView(browser, LinearLayout.LayoutParams(0, dp(42), 0.85f).apply { marginStart = dp(8) })
        }
        card.addView(row1, LinearLayout.LayoutParams(-1, -2))

        if (r.zipUrl.isNotBlank()) {
            val zip = actionButton("Source ZIP", primary = false)
            zip.setOnClickListener {
                if (!UpdateChecker.openInBrowser(this, r.zipUrl)) {
                    ClaySnack.show(this, "ব্রাউজার পাওয়া যায়নি")
                }
            }
            card.addView(zip, LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(8) })
        }
        return card
    }

    private fun badge(text: String, color: Int, color2: Int = color): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(color, color2)
            ).apply {
                cornerRadius = 999f * d
                setStroke(dp(1), 0x44FFFFFF)
            }
            setTag(R.id.tag_keep_text_color, true)
        }.also { lp ->
            (lp.layoutParams as? LinearLayout.LayoutParams)?.let { m ->
                m.marginStart = dp(6)
                lp.layoutParams = m
            }
        }.apply {
            val m = LinearLayout.LayoutParams(-2, -2)
            m.marginStart = dp(6)
            layoutParams = m
        }
    }

    private fun actionButton(label: String, primary: Boolean): TextView {
        val p = ThemeManager.palette(this)
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            isSingleLine = true
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            setPadding(dp(8), 0, dp(8), 0)
            background = ThemeManager.clayButtonDrawable(this@UpdateCenterActivity, primary)
            setTextColor(if (primary) 0xFFFFFFFF.toInt() else p.textPrimary)
            isClickable = true
            isFocusable = true
            setTag(R.id.tag_keep_text_color, true)
        }
    }

    private fun startNewestInstall(r: UpdateInfo) {
        val dialog = GlassDialog.Builder(this)
            .setTitle("v${r.versionName} আপডেট")
            .setMessage("সংযোগ করা হচ্ছে…")
            .setNegativeButton("বাতিল", null)
            .create()
        dialog.show()
        UpdateChecker.downloadAndInstall(this, r, object : UpdateChecker.InstallListener {
            override fun onStage(text: String) {
                setDialogMessage(dialog, text)
            }

            override fun onProgress(percent: Int) {
                setDialogMessage(dialog, if (percent >= 0) "ডাউনলোড হচ্ছে… $percent%" else "ডাউনলোড হচ্ছে…")
            }

            override fun onFinished(outcome: UpdateChecker.InstallOutcome, messageBn: String) {
                try { dialog.dismiss() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                if (isFinishing || isDestroyed) return
                when (outcome) {
                    UpdateChecker.InstallOutcome.OPENED,
                    UpdateChecker.InstallOutcome.NEED_PERMISSION ->
                        ClaySnack.show(this@UpdateCenterActivity, messageBn)
                    else -> showErrorDialog(messageBn, r)
                }
            }
        })
    }

    private fun setDialogMessage(dialog: AlertDialog, text: String) {
        val shown = Localizer.text(this, text)
        if (isFinishing || isDestroyed) return
        try { dialog.setMessage(shown) } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun showErrorDialog(message: String, r: UpdateInfo) {
        GlassDialog.Builder(this)
            .setTitle("আপডেট হয়নি")
            .setMessage(message)
            .setPositiveButton("ব্রাউজারে ডাউনলোড") { _, _ ->
                if (!UpdateChecker.openInBrowser(this, r.apkUrl)) ClaySnack.show(this, "ব্রাউজার পাওয়া যায়নি")
            }
            .setNeutralButton("আবার চেষ্টা") { _, _ -> startNewestInstall(r) }
            .setNegativeButton("বন্ধ", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        if (ThemeManager.applyIfChanged(this)) render()
        // Coming back from "Install unknown apps": continue the waiting install at once.
        UpdateChecker.resumePendingInstall(this)?.let { outcome ->
            if (!isFinishing) ClaySnack.show(this, UpdateChecker.outcomeMessage(outcome))
        }
    }
}
