package com.masud.musicplayer

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

/**
 * Download music screen: paste or share a link from YouTube, Facebook, Instagram, TikTok,
 * SoundCloud, X or a direct media URL, pick the audio quality, and watch the real queue
 * with progress, speed, ETA, cancel, retry and history. Files land in Music+.
 */
class DownloadActivity : Activity() {

    companion object {
        const val EXTRA_SHARED_TEXT = "shared_text"
        const val EXTRA_TASK_ID = "task_id"

        fun open(context: Context, sharedText: String? = null) {
            val i = Intent(context, DownloadActivity::class.java)
            if (!sharedText.isNullOrBlank()) i.putExtra(EXTRA_SHARED_TEXT, sharedText)
            if (context !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }

    private lateinit var input: EditText
    private lateinit var siteState: TextView
    private lateinit var statusLine: TextView
    private lateinit var qualityRow: LinearLayout
    private lateinit var activeHeader: TextView
    private lateinit var activeContainer: LinearLayout
    private lateinit var historyHeader: TextView
    private lateinit var historyContainer: LinearLayout
    private lateinit var hintCard: LinearLayout
    private lateinit var emptyActive: TextView

    private var quality = AudioQuality.BEST
    private val cards = HashMap<String, TaskCard>()
    private val activeKeys = ArrayList<String>()
    private val historyKeys = ArrayList<String>()
    private val listener: () -> Unit = { render() }
    private var listenerOn = false

    private class TaskCard(val id: String) {
        lateinit var root: LinearLayout
        lateinit var badge: TextView
        lateinit var title: TextView
        lateinit var subtitle: TextView
        lateinit var percent: TextView
        lateinit var bar: ProgressBar
        lateinit var meta: TextView
        lateinit var actions: LinearLayout
        var stateKey: String = ""
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        Downloads.init(this)
        buildUi()
        ThemeManager.apply(this)
        ClayMotion.install(window.decorView)
        MotionEngine.installEdgeBack(this)
        handleIntent(intent)
        if (!UserData.downloadConsent(this)) showFirstRunConsent()
    }

    /** v5.0.0: one time downloader consent screen. Stored as a setting. */
    private fun showFirstRunConsent() {
        if (isFinishing) return
        android.app.AlertDialog.Builder(this)
            .setTitle("Download consent / ডাউনলোডের অনুমতি")
            .setMessage(
                "Only download audio or video that you own or have the right to save.\n" +
                    "You are responsible for what you download and how you use it.\n\n" +
                    "শুধু সেই অডিও বা ভিডিও ডাউনলোড করুন যার মালিক আপনি, অথবা যা সংরক্ষণের অধিকার আপনার আছে। " +
                    "কী ডাউনলোড করছেন এবং কীভাবে ব্যবহার করছেন তার দায়িত্ব আপনার।"
            )
            .setCancelable(false)
            .setPositiveButton("I understand / আমি বুঝেছি") { _, _ ->
                UserData.setDownloadConsent(this, true)
                ClaySnack.show(this, "Consent saved. ডাউনলোড চালু হয়েছে।")
            }
            .setNegativeButton("Close / বন্ধ") { _, _ -> finish() }
            .show()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(source: Intent?) {
        if (source == null) return
        val shared = source.getStringExtra(EXTRA_SHARED_TEXT)
            ?: if (source.action == Intent.ACTION_SEND) {
                source.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                    ?: source.getStringExtra(Intent.EXTRA_SUBJECT)
            } else null
        if (!shared.isNullOrBlank()) {
            val url = LinkDetector.extractUrl(shared)
            input.setText(url.ifBlank { shared.trim() })
            input.setSelection(input.text.length)
            if (url.isNotBlank()) {
                statusLine.text = "Link received from another app. Tap Download to save the audio."
            }
        }
        val taskId = source.getStringExtra(EXTRA_TASK_ID)
        if (!taskId.isNullOrBlank()) {
            statusLine.text = "Opened from a finished download."
        }
        updateSite()
    }

    // ---------------------------------------------------------------- UI

    private fun buildUi() {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(32))
        }
        scroll.isFillViewport = true
        scroll.addView(root)
        setContentView(scroll)

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = ImageButton(this).apply {
            id = R.id.btn_back
            setImageResource(R.drawable.ic_back)
            contentDescription = "Back"
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { finish() }
        }
        header.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))
        val headText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), 0, 0, 0)
        }
        val title = TextView(this).apply {
            text = "Download music"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
        }
        headText.addView(title)
        val sub = TextView(this).apply {
            text = "Paste a link or share one from another app"
            textSize = 12f
        }
        headText.addView(sub)
        header.addView(headText, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header, matchWrap())

        // Paste card
        val pasteCard = LinearLayout(this).apply {
            id = R.id.dl_card
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
        }
        pasteCard.addView(label("PASTE LINK"))
        input = EditText(this).apply {
            id = R.id.dl_input
            hint = "Paste one or more links (one per line):\nhttps://youtu.be/…  •  example.com/song.mp3"
            textSize = 14f
            minLines = 2
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI or android.text.InputType.TYPE_CLASS_TEXT
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        pasteCard.addView(input, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        siteState = TextView(this).apply {
            text = "Supported: YouTube, Facebook, Instagram, TikTok, SoundCloud, X and direct audio links."
            textSize = 12f
            setPadding(dp(2), dp(8), dp(2), dp(2))
        }
        pasteCard.addView(siteState, matchWrap())

        val pasteRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        val pasteBtn = chipButton("Paste", false) { pasteFromClipboard() }
        pasteRow.addView(pasteBtn, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(5) })
        val getBtn = chipButton("Download audio", true) { startDownload() }
        pasteRow.addView(getBtn, LinearLayout.LayoutParams(0, dp(46), 1.4f).apply { marginStart = dp(5) })
        pasteCard.addView(pasteRow, matchWrap())

        pasteCard.addView(label("AUDIO QUALITY").apply { setPadding(0, dp(14), 0, dp(4)) })
        qualityRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pasteCard.addView(qualityRow, matchWrap())
        renderQualityChips()

        statusLine = TextView(this).apply {
            text = ""
            textSize = 12f
            setPadding(dp(2), dp(10), dp(2), 0)
            visibility = View.GONE
        }
        pasteCard.addView(statusLine, matchWrap())
        root.addView(pasteCard)

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateSite()
            }
        })

        // Active queue
        activeHeader = sectionHeader("Downloads")
        root.addView(activeHeader, matchWrap())
        activeContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(activeContainer, matchWrap())
        emptyActive = TextView(this).apply {
            text = "No downloads yet.\nPaste a link above and your music will appear here with real progress."
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(18), dp(12), dp(18))
        }
        root.addView(emptyActive, matchWrap())

        // History
        historyHeader = sectionHeader("History")
        root.addView(historyHeader, matchWrap())
        historyContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(historyContainer, matchWrap())

        // Notes card
        hintCard = LinearLayout(this).apply {
            id = R.id.dl_card
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) }
        }
        hintCard.addView(label("GOOD TO KNOW"))
        hintCard.addView(body("• Files are saved to the Music+ folder and added to your library at once.\n" +
            "• Downloads run in the background with a progress notification.\n" +
            "• A failed or cancelled download never leaves a half file in your library.\n" +
            "• YouTube is tried with 11 app clients and every link is re-checked if the server returns HTTP 403. Facebook uses its embed player and TikTok its web data.\n" +
            "• If a link still cannot be read, the card shows the reason and buttons to open the link in your browser or share it to another app."))
        hintCard.addView(riskNote())
        root.addView(hintCard)
    }

    private fun riskNote(): TextView = TextView(this).apply {
        text = "Download only content you have the right to save. Respect copyright and the rules of each site."
        textSize = 12f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(10), 0, 0)
    }

    private fun renderQualityChips() {
        qualityRow.removeAllViews()
        val p = ThemeManager.palette(this)
        AudioQuality.values().forEachIndexed { index, q ->
            val chip = TextView(this).apply {
                text = q.label
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(10), dp(6), dp(10))
                isSelected = q == quality
                setTextColor(if (q == quality) p.textPrimary else p.textSecondary)
                background = ThemeManager.clayChipDrawable(this@DownloadActivity, q == quality)
                setOnClickListener {
                    quality = q
                    renderQualityChips()
                    (qualityRow.getChildAt(index) as? View)?.let { ClayMotion.pulse(it) }
                }
            }
            qualityRow.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (index > 0) marginStart = dp(6)
            })
        }
    }

    private fun updateSite() {
        val raw = input.text?.toString().orEmpty()
        val links = QueueMath.parseBatchLinks(raw)
        val link = LinkDetector.detect(raw)
        val p = ThemeManager.palette(this)
        when {
            raw.isBlank() -> {
                siteState.text = "Supported: YouTube, Facebook, Instagram, TikTok, SoundCloud, X and direct audio links."
                siteState.setTextColor(p.textMuted)
            }
            links.size > 1 -> {
                // v3.0.0 batch downloads: several links in one go.
                siteState.text = "${links.size} links found • tap Download audio to add them all in order"
                siteState.setTextColor(p.accent)
            }
            link == null -> {
                siteState.text = "No link found yet. Paste a full https:// link."
                siteState.setTextColor(p.textMuted)
            }
            link.site == Site.UNKNOWN -> {
                siteState.text = "Detected: ${LinkDetector.hostOf(link.url)} — this site is not supported."
                siteState.setTextColor(ThemeManager.blend(p.textMuted, Color.RED, 0.35f))
            }
            else -> {
                siteState.text = "Detected: ${link.site.label} ✓"
                siteState.setTextColor(p.accent)
            }
        }
    }

    private fun pasteFromClipboard() {
        try {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
            if (text.isBlank()) {
                ClaySnack.show(this, "The clipboard is empty")
                return
            }
            val url = LinkDetector.extractUrl(text)
            input.setText(url.ifBlank { text.trim() })
            input.setSelection(input.text.length)
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "download paste")
            ClaySnack.show(this, "Could not read the clipboard")
        }
    }

    private fun startDownload() {
        val raw = input.text?.toString().orEmpty()
        // v3.0.0 batch downloads: one or many links, added in the order you pasted them.
        val batch = QueueMath.parseBatchLinks(raw)
        val links: List<LinkInfo> = if (batch.size > 1) {
            batch.mapNotNull { LinkDetector.detect(it) }
        } else {
            listOfNotNull(LinkDetector.detect(raw))
        }
        if (links.isEmpty()) {
            showStatus("Paste a link first, for example https://youtu.be/…")
            return
        }
        val valid = ArrayList<LinkInfo>()
        var unsupported = 0
        var badYouTube = 0
        var badLinks = 0
        for (link in links) {
            when {
                link.site == Site.UNKNOWN -> unsupported++
                link.site == Site.YOUTUBE && link.videoId == null -> badYouTube++
                else -> valid.add(link)
            }
        }
        if (batch.size > 1) badLinks = (batch.size - links.size).coerceAtLeast(0)
        if (valid.isEmpty()) {
            val msg = when {
                unsupported > 0 -> "${unsupported} link(s) use a site that is not supported. Use YouTube, Facebook, Instagram, TikTok, SoundCloud, X or a direct audio file link."
                badYouTube > 0 -> "${badYouTube} YouTube link(s) have no video. Use a video link."
                else -> "No usable link was found. Paste full https:// links, one per line."
            }
            showStatus(msg)
            return
        }
        hideKeyboard()
        valid.forEach { Downloads.enqueue(this, it, quality) }
        input.setText("")
        statusLine.visibility = View.GONE
        val skipped = unsupported + badYouTube + badLinks
        val msg = if (valid.size == 1 && skipped == 0) "Added to the download queue"
        else "Added ${valid.size} links to the download queue" + (if (skipped > 0) " • $skipped skipped" else "")
        ClaySnack.show(this, msg)
        render()
    }

    private fun showStatus(message: String) {
        statusLine.text = message
        statusLine.visibility = View.VISIBLE
        statusLine.setTextColor(ThemeManager.blend(ThemeManager.palette(this).textSecondary, Color.RED, 0.35f))
    }

    // ---------------------------------------------------------------- render

    override fun onStart() {
        super.onStart()
        if (!listenerOn) {
            Downloads.addListener(listener)
            listenerOn = true
        }
        ThemeManager.apply(this)
        rebuildCards()
        render()
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.apply(this)
    }

    override fun onStop() {
        if (listenerOn) {
            Downloads.removeListener(listener)
            listenerOn = false
        }
        super.onStop()
    }

    private fun rebuildCards() {
        cards.clear()
        activeContainer.removeAllViews()
        historyContainer.removeAllViews()
        activeKeys.clear()
        historyKeys.clear()
    }

    private fun render() {
        val p = ThemeManager.palette(this)
        val all = Downloads.snapshot()
        val active = all.filter { it.isActive }
        val history = all.filter { !it.isActive }

        val newActive = active.map { it.id }
        val newHistory = history.map { it.id }
        if (newActive != activeKeys) {
            activeKeys.clear(); activeKeys.addAll(newActive)
            activeContainer.removeAllViews()
            active.forEach { activeContainer.addView(cardFor(it.id).root) }
        }
        if (newHistory != historyKeys) {
            historyKeys.clear(); historyKeys.addAll(newHistory)
            historyContainer.removeAllViews()
            history.forEach { historyContainer.addView(cardFor(it.id).root) }
        }
        active.forEach { t -> bindCard(cardFor(t.id), t, p) }
        history.forEach { t -> bindCard(cardFor(t.id), t, p) }

        emptyActive.visibility = if (all.isEmpty()) View.VISIBLE else View.GONE
        activeHeader.text = if (active.isEmpty()) "DOWNLOADS" else "DOWNLOADS • ${active.size} ACTIVE"
        historyHeader.text = if (history.isEmpty()) "HISTORY" else "HISTORY • ${history.size}"
        historyHeader.visibility = if (history.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun cardFor(taskId: String): TaskCard {
        val existing = cards[taskId]
        if (existing != null) return existing
        val card = TaskCard(taskId)
        val root = LinearLayout(this).apply {
            id = R.id.dl_card
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        card.badge = TextView(this).apply {
            textSize = 10f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(9), dp(4), dp(9), dp(4))
            letterSpacing = 0.08f
        }
        top.addView(card.badge)
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(8), 0)
        }
        card.title = TextView(this).apply {
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        titles.addView(card.title, matchWrap())
        card.subtitle = TextView(this).apply {
            textSize = 12f
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, 0)
        }
        titles.addView(card.subtitle, matchWrap())
        top.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        card.percent = TextView(this).apply {
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.END
        }
        top.addView(card.percent)
        root.addView(top, matchWrap())

        card.bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = false
            minimumHeight = dp(10)
            layoutParams = LinearLayout.LayoutParams(-1, dp(12)).apply { topMargin = dp(10) }
        }
        root.addView(card.bar)

        card.meta = TextView(this).apply {
            textSize = 12f
            setPadding(0, dp(7), 0, 0)
        }
        root.addView(card.meta, matchWrap())

        card.actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        root.addView(card.actions, matchWrap())
        card.root = root
        cards[taskId] = card
        return card
    }

    private fun bindCard(card: TaskCard, t: DlTask, p: ThemeManager.Palette) {
        val stateKey = "${t.status}|${ThemeManager.isDark(this)}|${p.accent}|${p.radiusDp}"
        val fresh = card.stateKey != stateKey
        if (fresh) {
            card.stateKey = stateKey
            card.root.background = ThemeManager.clayPanelDrawable(this)
            card.badge.background = ThemeManager.clayChipDrawable(this, true)
            card.badge.setTextColor(p.textPrimary)
            card.badge.text = t.site.name.take(12)
            card.percent.setTextColor(p.accent)
            card.title.setTextColor(p.textPrimary)
            card.subtitle.setTextColor(p.textSecondary)
            card.meta.setTextColor(p.textMuted)
            styleProgress(card.bar, p)
            buildActions(card, t, p)
            ClayMotion.install(card.root)
        }

        card.title.text = t.title
        card.subtitle.text = when (t.status) {
            DlTask.QUEUED -> "Waiting in queue"
            DlTask.RESOLVING -> t.stage.ifBlank { "Reading the link..." }
            DlTask.DOWNLOADING -> if (t.note.isNotBlank()) t.note else "Downloading audio"
            DlTask.DONE -> buildString {
                append("Saved to Music+")
                t.filePath?.let { append(" • $it") }
            }
            DlTask.FAILED -> t.error ?: "Download failed"
            DlTask.CANCELED -> "Cancelled"
            else -> ""
        }
        if (t.status == DlTask.FAILED) card.subtitle.setTextColor(ThemeManager.blend(p.textSecondary, Color.RED, 0.45f))
        else card.subtitle.setTextColor(p.textSecondary)

        when (t.status) {
            DlTask.QUEUED, DlTask.RESOLVING -> {
                card.percent.text = "…"
                card.bar.isIndeterminate = true
                card.meta.text = if (t.status == DlTask.QUEUED) "Queued • quality ${t.quality.label}" else "Working…"
            }
            DlTask.DOWNLOADING -> {
                card.percent.text = "${t.percent}%"
                card.bar.isIndeterminate = false
                card.bar.progress = t.percent
                card.meta.text = buildString {
                    if (t.total > 0) append("${mb(t.bytes)} MB / ${mb(t.total)} MB")
                    else append("${mb(t.bytes)} MB")
                    if (t.speedBps > 0) append("  •  ${mb(t.speedBps)} MB/s")
                    val eta = etaSeconds(t)
                    if (eta > 0) append("  •  ${etaText(eta)} left")
                }
            }
            DlTask.DONE -> {
                card.percent.text = "100%"
                card.bar.isIndeterminate = false
                card.bar.progress = 100
                card.meta.text = buildString {
                    if (t.total > 0) append("${mb(t.total)} MB")
                    if (t.note.isNotBlank()) { if (isNotEmpty()) append("  •  "); append(t.note) }
                    if (isNotEmpty()) append("  •  ")
                    append("Quality ${t.quality.label} • ${t.site.label}")
                }
            }
            DlTask.FAILED -> {
                card.percent.text = if (t.percent > 0) "${t.percent}%" else "!"
                card.bar.isIndeterminate = false
                card.bar.progress = 0
                card.meta.text = if (t.bytes > 0 && t.total > 0) "Stopped at ${mb(t.bytes)} MB of ${mb(t.total)} MB • Retry resumes" else "Nothing was saved"
            }
            else -> {
                card.percent.text = "—"
                card.bar.isIndeterminate = false
                card.bar.progress = 0
                card.meta.text = if (t.total > 0) "${mb(t.total)} MB" else ""
            }
        }
    }

    private fun buildActions(card: TaskCard, t: DlTask, p: ThemeManager.Palette) {
        card.actions.removeAllViews()
        fun row(vararg buttons: Pair<String, Pair<Boolean, () -> Unit>>) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(0) }
            }
            buttons.forEachIndexed { index, (label, spec) ->
                val v = chipButton(label, spec.first, spec.second)
                val lp = LinearLayout.LayoutParams(0, dp(42), 1f)
                if (index > 0) lp.marginStart = dp(6)
                r.addView(v, lp)
            }
            card.actions.addView(r, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        }
        fun fallbackRow() {
            row(
                "Open in browser" to (true to {
                    if (!LinkFallback.openBrowser(this, t.url)) {
                        ClaySnack.show(this, "No browser found to open this link")
                    }
                }),
                "Share link" to (false to {
                    if (!LinkFallback.shareExternal(this, t.url)) {
                        ClaySnack.show(this, "No app found to share this link")
                    }
                })
            )
        }
        when (t.status) {
            DlTask.QUEUED, DlTask.RESOLVING, DlTask.DOWNLOADING -> row("Cancel" to (false to {
                Downloads.cancel(this, t.id)
                render()
            }))
            DlTask.FAILED -> {
                fallbackRow()
                row(
                    "Retry" to (false to {
                        Downloads.retry(this, t.id)
                        ClaySnack.show(this, "Retrying…")
                        render()
                    }),
                    "Remove" to (false to {
                        Downloads.remove(this, t.id)
                        render()
                    })
                )
            }
            DlTask.CANCELED -> {
                fallbackRow()
                row(
                    "Retry" to (false to {
                        Downloads.retry(this, t.id)
                        render()
                    }),
                    "Remove" to (false to {
                        Downloads.remove(this, t.id)
                        render()
                    })
                )
            }
            DlTask.DONE -> row(
                "Play now" to (true to { playTask(t) }),
                "Add to playlist" to (false to { addTaskToPlaylist(t) }),
                "Remove" to (false to {
                    Downloads.remove(this, t.id)
                    render()
                })
            )
        }
    }

    private fun playTask(t: DlTask) {
        val soundId = t.songId
        var song = if (soundId >= 0) LibraryRepository.songById(soundId) else null
        if (song == null && soundId >= 0) song = LibraryRepository.songs.firstOrNull { it.id == soundId }
        if (song == null) {
            LibraryRepository.refresh(this)
            ClaySnack.show(this, "The library is still updating. The song will be in Library in a moment.")
            return
        }
        Player.init(this)
        Player.playManual(this, song, listOf(song))
        startActivity(Intent(this, NowPlayingActivity::class.java))
    }

    private fun addTaskToPlaylist(t: DlTask) {
        if (t.songId < 0) {
            ClaySnack.show(this, "The song is still being added to the library. Try again in a moment.")
            return
        }
        showAddToPlaylistDialog(this, t.songId)
    }

    private fun styleProgress(bar: ProgressBar, p: ThemeManager.Palette) {
        val d = resources.displayMetrics.density
        val r = 999f * d
        val track = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(p.inputBg, p.cardStroke)).apply { cornerRadius = r }
        val fill = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(ThemeManager.lighten(p.accent, 0.30f), p.accent, p.accentDeep)
        ).apply { cornerRadius = r }
        val clip = ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL)
        val layer = LayerDrawable(arrayOf(track, clip))
        layer.setId(0, android.R.id.background)
        layer.setId(1, android.R.id.progress)
        bar.progressDrawable = layer
        bar.progressTintList = null
        bar.progressBackgroundTintList = null
        bar.indeterminateDrawable = track
    }

    // ---------------------------------------------------------------- small builders

    private fun chipButton(text: String, primary: Boolean, onClick: () -> Unit): TextView {
        val p = ThemeManager.palette(this)
        return TextView(this).apply {
            this.text = text
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            isClickable = true
            isFocusable = true
            setTextColor(if (primary) Color.WHITE else p.accent)
            background = ThemeManager.clayButtonDrawable(this@DownloadActivity, primary)
            setOnClickListener { onClick() }
        }
    }

    private fun label(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 11f
        letterSpacing = 0.16f
        setTypeface(typeface, Typeface.BOLD)
    }

    private fun body(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 13f
        setLineSpacing(dp(3).toFloat(), 1f)
        setPadding(0, dp(6), 0, 0)
    }

    private fun sectionHeader(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 12f
        letterSpacing = 0.14f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(2), dp(20), dp(2), dp(4))
    }

    private fun hideKeyboard() {
        try {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(input.windowToken, 0)
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun mb(bytes: Long): String = String.format(Locale.US, "%.1f", bytes / 1048576.0)

    private fun etaSeconds(t: DlTask): Int {
        if (t.speedBps <= 0 || t.total <= t.bytes) return 0
        return ((t.total - t.bytes) / t.speedBps).toInt().coerceIn(1, 86_400)
    }

    private fun etaText(sec: Int): String = if (sec >= 60) "${sec / 60}m ${sec % 60}s" else "${sec}s"

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
}
