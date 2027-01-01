package com.masud.musicplayer

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.DocumentsContract
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Download music screen (v6.0.0). Clean preview card (thumbnail, title, duration, Rename),
 * save location with free space and Change (SAF folder picker), a two-column quality grid
 * with the real formats the engine produces, a big Download button, the open-source tool
 * row, and the real download queue with Pause / Continue / Cancel / Retry / Play.
 */
class DownloadActivity : Activity() {

    companion object {
        const val EXTRA_SHARED_TEXT = "shared_text"
        const val EXTRA_TASK_ID = "task_id"
        const val REQ_TREE = 6101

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
    private lateinit var previewCard: LinearLayout
    private lateinit var previewThumb: ImageView
    private lateinit var previewTitle: TextView
    private lateinit var previewMeta: TextView
    private lateinit var renameBtn: TextView
    private lateinit var pathLabel: TextView
    private lateinit var pathSub: TextView
    private lateinit var qualityGrid: LinearLayout
    private lateinit var activeHeader: TextView
    private lateinit var activeContainer: LinearLayout
    private lateinit var historyHeader: TextView
    private lateinit var historyContainer: LinearLayout
    private lateinit var emptyActive: TextView

    private var quality = AudioQuality.BEST
    private var customTitle = ""
    private var previewSeq = 0
    private val cards = HashMap<String, TaskCard>()
    private val activeKeys = ArrayList<String>()
    private val historyKeys = ArrayList<String>()
    private val listener: () -> Unit = { render() }
    private var listenerOn = false

    // v7.0.0 Termux mode + live progress
    private lateinit var videoNote: TextView
    private lateinit var termuxStateLine: TextView
    private lateinit var termuxStatusLine: TextView
    private lateinit var termuxToggle: TextView
    private lateinit var termuxModeNote: TextView
    private lateinit var termuxContainer: LinearLayout
    private var termuxMode = false
    private var termuxKind = "audio"
    private var termuxQuality = "BEST"
    private var polling = false
    private val pollHandler = Handler(Looper.getMainLooper())
    private val termuxActive = LinkedHashMap<String, TermuxJob>()
    private val termuxFinished = LinkedHashMap<String, Pair<TermuxJob, TermuxStatus?>>()
    private val termuxStatus = HashMap<String, TermuxStatus?>()
    private val termuxCards = HashMap<String, TermuxCardUi>()
    private val termuxOrder = ArrayList<String>()
    // v7.4.0 automatic download setup
    private lateinit var autoChip: TextView
    private lateinit var autoSetupBtn: TextView
    private var autoState: String = AutoSetupMath.PERMISSION_NEEDED
    private var userForcedInApp = false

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

    private class TermuxCardUi(val id: String) {
        lateinit var root: LinearLayout
        lateinit var title: TextView
        lateinit var subtitle: TextView
        lateinit var percent: TextView
        lateinit var bar: ProgressBar
        lateinit var meta: TextView
        lateinit var actions: LinearLayout
        var builtState: String = ""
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

    private fun t(key: String): String = Lang.t(this, key)

    private fun showFirstRunConsent() {
        if (isFinishing) return
        GlassDialog.Builder(this)
            .setTitle(t("consent_title"))
            .setMessage(Lang.error(this, "consent"))
            .setCancelable(false)
            .setPositiveButton(t("consent_ok")) { _, _ ->
                UserData.setDownloadConsent(this, true)
                ClaySnack.show(this, t("consent_saved"))
            }
            .setNegativeButton(t("close")) { _, _ -> finish() }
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
            if (url.isNotBlank()) statusLine.text = t("shared_link")
        }
        val taskId = source.getStringExtra(EXTRA_TASK_ID)
        if (!taskId.isNullOrBlank()) statusLine.text = t("opened_done")
        updateSite()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_TREE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                contentResolver.takePersistableUriPermission(uri, flags)
                UserData.setDownloadsTree(this, uri.toString())
                renderPath()
                ClaySnack.show(this, t("folder_saved"))
            } catch (e: Throwable) {
                CrashLog.handled(this, e, "saf tree")
                ClaySnack.show(this, t("folder_saved"))
            }
        }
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
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val back = ImageButton(this).apply {
            id = R.id.btn_back
            setImageResource(R.drawable.ic_back)
            contentDescription = t("close")
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { finish() }
        }
        header.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))
        val headText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, 0, 0) }
        headText.addView(TextView(this).apply { text = t("download_title"); textSize = 22f; setTypeface(typeface, Typeface.BOLD) })
        headText.addView(TextView(this).apply { text = t("download_sub"); textSize = 12f })
        header.addView(headText, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header, matchWrap())

        // Paste card
        val pasteCard = LinearLayout(this).apply {
            id = R.id.dl_card
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
        }
        pasteCard.addView(label(t("paste_link").uppercase(Locale.US)))
        input = EditText(this).apply {
            id = R.id.dl_input
            hint = t("paste_hint")
            textSize = 14f
            minLines = 2
            maxLines = 5
            gravity = Gravity.TOP or Gravity.START
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI or android.text.InputType.TYPE_CLASS_TEXT
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        pasteCard.addView(input, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        siteState = TextView(this).apply { text = t("supported"); textSize = 12f; setPadding(dp(2), dp(8), dp(2), dp(2)) }
        pasteCard.addView(siteState, matchWrap())
        val pasteRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        pasteRow.addView(chipButton(t("paste"), false) { pasteFromClipboard() }, LinearLayout.LayoutParams(0, dp(46), 0.7f).apply { marginEnd = dp(5) })
        pasteCard.addView(pasteRow, matchWrap())
        statusLine = TextView(this).apply { text = ""; textSize = 12f; setPadding(dp(2), dp(10), dp(2), 0); visibility = View.GONE }
        pasteCard.addView(statusLine, matchWrap())
        root.addView(pasteCard)
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { updateSite() }
        })

        // Preview card (glass card with thumbnail, title, duration, Rename)
        previewCard = LinearLayout(this).apply {
            id = R.id.dl_card
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
            visibility = View.GONE
        }
        previewCard.addView(label(t("preview").uppercase(Locale.US)))
        val prevRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, 0) }
        previewThumb = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = ThemeManager.clayIconDrawable(this@DownloadActivity)
            setPadding(0, 0, 0, 0)
        }
        prevRow.addView(previewThumb, LinearLayout.LayoutParams(dp(84), dp(84)))
        val prevText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        previewTitle = TextView(this).apply { textSize = 15f; setTypeface(typeface, Typeface.BOLD); maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }
        prevText.addView(previewTitle, matchWrap())
        previewMeta = TextView(this).apply { textSize = 12f; setPadding(0, dp(4), 0, 0) }
        prevText.addView(previewMeta, matchWrap())
        prevRow.addView(prevText, LinearLayout.LayoutParams(0, -2, 1f))
        previewCard.addView(prevRow, matchWrap())
        val previewActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        renameBtn = chipButton(t("rename"), false) { showRenameDialog() }
        previewActions.addView(renameBtn, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(5) })
        previewActions.addView(chipButton(t("termux_quick_send"), false) { quickSendToTermux() }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(5) })
        previewCard.addView(previewActions, matchWrap())
        root.addView(previewCard)

        // Save location card
        val pathCard = LinearLayout(this).apply {
            id = R.id.dl_card
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        }
        pathCard.addView(label(t("path")))
        pathLabel = TextView(this).apply { textSize = 14f; setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(8), 0, 0) }
        pathCard.addView(pathLabel, matchWrap())
        pathSub = TextView(this).apply { textSize = 12f; setPadding(0, dp(3), 0, 0); setLineSpacing(dp(2).toFloat(), 1f) }
        pathCard.addView(pathSub, matchWrap())
        val pathRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        pathRow.addView(chipButton(t("path_change"), true) { pickFolder() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(5) })
        pathRow.addView(chipButton(t("path_reset"), false) {
            UserData.setDownloadsTree(this, "")
            renderPath()
            ClaySnack.show(this, Lang.error(this, "storage_ok"))
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(5) })
        pathCard.addView(pathRow, matchWrap())
        root.addView(pathCard)

        // Quality card: two-column grid of the real audio formats + video note
        val qualityCard = LinearLayout(this).apply {
            id = R.id.dl_card
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        }
        qualityCard.addView(label(t("music_quality")))
        qualityGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, 0) }
        qualityCard.addView(qualityGrid, matchWrap())
        renderQualityGrid()
        qualityCard.addView(label(t("video_quality")).apply { setPadding(0, dp(12), 0, 0) })
        videoNote = TextView(this).apply {
            text = t("video_tool_note")
            textSize = 12f
            setPadding(0, dp(6), 0, 0)
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        qualityCard.addView(videoNote, matchWrap())
        root.addView(qualityCard)

        // Termux card (v7.0.0): background download in Termux with live progress
        val termuxCard = LinearLayout(this).apply {
            id = R.id.dl_card
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        }
        termuxCard.addView(label(t("termux_title").uppercase(Locale.US)))
        termuxCard.addView(TextView(this).apply {
            text = t("termux_sub")
            textSize = 12f
            setPadding(0, dp(6), 0, 0)
            setLineSpacing(dp(2).toFloat(), 1f)
        }, matchWrap())
        termuxStateLine = TextView(this).apply {
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(10), 0, 0)
        }
        termuxCard.addView(termuxStateLine, matchWrap())
        termuxStatusLine = TextView(this).apply { textSize = 12f; setPadding(0, dp(3), 0, 0); setLineSpacing(dp(2).toFloat(), 1f) }
        termuxCard.addView(termuxStatusLine, matchWrap())
        // v7.4.0: simple status chip and the one-tap Auto setup + plain-language guide
        autoChip = TextView(this).apply {
            text = t("auto_setup_chip_need")
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(10) }
        }
        termuxCard.addView(autoChip)
        val autoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        autoSetupBtn = chipButton(t("auto_setup"), true) { startAutoSetup() }
        autoRow.addView(autoSetupBtn, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(5) })
        autoRow.addView(chipButton(t("how_download_works"), false) { showDownloadGuide() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(5) })
        termuxCard.addView(autoRow, matchWrap())
        termuxToggle = chipButton(t("termux_mode"), false) { toggleTermuxMode() }
        termuxCard.addView(termuxToggle, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(10) })
        val termuxRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
        termuxRow.addView(chipButton(t("termux_connect"), true) { showTermuxSetup() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(5) })
        termuxRow.addView(chipButton(t("termux_get_termux"), false) { openTermuxSite() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(5) })
        termuxCard.addView(termuxRow, matchWrap())
        termuxModeNote = TextView(this).apply { textSize = 11f; setPadding(0, dp(8), 0, 0); setLineSpacing(dp(2).toFloat(), 1f) }
        termuxCard.addView(termuxModeNote, matchWrap())
        root.addView(termuxCard)

        // Live Termux progress cards
        termuxContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(termuxContainer, matchWrap())

        // Big Download button
        val dlBtn = TextView(this).apply {
            text = t("download")
            textSize = 16f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            isClickable = true
            setTextColor(Color.WHITE)
            background = ThemeManager.clayButtonDrawable(this@DownloadActivity, true)
            setOnClickListener { startDownload() }
        }
        root.addView(dlBtn, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(14) })
        ClayMotion.install(dlBtn)

        // Open-source tool row
        val toolRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
            isClickable = true
            setOnClickListener { openTool() }
        }
        toolRow.addView(TextView(this).apply { text = t("tool_row"); textSize = 14f; setTypeface(typeface, Typeface.BOLD) })
        toolRow.addView(TextView(this).apply { text = t("tool_row_sub"); textSize = 12f; setPadding(0, dp(3), 0, 0) })
        root.addView(toolRow)
        ClayMotion.install(toolRow)

        // Active queue
        activeHeader = sectionHeader(t("downloads"))
        root.addView(activeHeader, matchWrap())
        activeContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(activeContainer, matchWrap())
        emptyActive = TextView(this).apply {
            text = t("empty"); textSize = 13f; gravity = Gravity.CENTER; setPadding(dp(12), dp(18), dp(12), dp(18))
        }
        root.addView(emptyActive, matchWrap())

        historyHeader = sectionHeader(t("history"))
        root.addView(historyHeader, matchWrap())
        historyContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(historyContainer, matchWrap())

        // Notes card
        val hintCard = LinearLayout(this).apply {
            id = R.id.dl_card
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) }
        }
        hintCard.addView(label(t("good_to_know")))
        hintCard.addView(TextView(this).apply { text = t("hint_body"); textSize = 13f; setLineSpacing(dp(3).toFloat(), 1f); setPadding(0, dp(6), 0, 0) })
        hintCard.addView(TextView(this).apply { text = t("storage_note"); textSize = 12f; setPadding(0, dp(8), 0, 0) })
        hintCard.addView(TextView(this).apply {
            text = t("risk_note"); textSize = 12f; setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(10), 0, 0)
        })
        root.addView(hintCard)
        renderPath()
        applyTermuxModeUi()
        renderTermuxState()
    }

    private fun pickFolder() {
        try {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(i, REQ_TREE)
        } catch (e: Throwable) {
            CrashLog.handled(this, e, "pick folder")
            ClaySnack.show(this, Lang.error(this, "storage_fallback"))
        }
    }

    private fun openTool() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppVersion6.TOOL_URL)))
        } catch (e: Throwable) {
            CrashLog.handled(this, e, "open tool")
            ClaySnack.show(this, t("tool_unavailable"))
        }
    }

    private fun renderPath() {
        val p = ThemeManager.palette(this)
        val tree = UserData.downloadsTree(this)
        val folder = UserData.downloadsFolder(this)
        val mode: String
        val label: String
        when {
            tree.isNotBlank() -> {
                mode = StorageRules.MODE_SAF
                label = t("path_saf") + " • " + folderNameFromTree(tree)
            }
            android.os.Build.VERSION.SDK_INT >= 29 -> {
                mode = StorageRules.MODE_MEDIASTORE
                label = t("path_mediastore") + " (" + StorageRules.mediaStoreRelative(folder, android.os.Build.VERSION.SDK_INT) + ")"
            }
            else -> {
                mode = StorageRules.MODE_APP
                label = t("path_app")
            }
        }
        pathLabel.text = label
        pathLabel.setTextColor(p.textPrimary)
        val free = freeSpaceText(mode)
        pathSub.text = if (free.isNotBlank()) "${t("free_space")}: $free\n${t("storage_note")}" else t("storage_note")
        pathSub.setTextColor(p.textSecondary)
        try { pathLabel.text = label } catch (_: Throwable) { /* harmless: optional call, failure is safe to ignore */ }
    }

    private fun folderNameFromTree(tree: String): String = try {
        val docId = DocumentsContract.getTreeDocumentId(Uri.parse(tree))
        docId.substringAfter(":").substringAfterLast('/').ifBlank { "Music+" }
    } catch (_: Throwable) {
        "Music+"
    }

    private fun freeSpaceText(mode: String): String = try {
        val path = when (mode) {
            StorageRules.MODE_MEDIASTORE -> android.os.Environment.getExternalStorageDirectory().absolutePath
            else -> filesDir.absolutePath
        }
        val sf = StatFs(path)
        val bytes = sf.availableBytes
        if (bytes <= 0L) "" else mb(bytes) + " MB"
    } catch (_: Throwable) {
        ""
    }

    private fun renderQualityGrid() {
        qualityGrid.removeAllViews()
        val options = listOf(
            Triple(AudioQuality.BEST, t("quality_best"), "M4A • best"),
            Triple(AudioQuality.AAC, t("quality_aac"), "M4A • ~128k"),
            Triple(AudioQuality.SMALL, t("quality_small"), "M4A • ~64k")
        )
        var row: LinearLayout? = null
        options.forEachIndexed { index, (q, label, format) ->
            if (index % 2 == 0) {
                row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = if (index > 0) dp(8) else 0 }
                }
                qualityGrid.addView(row)
            }
            val selected = q == quality && (!termuxMode || termuxKind == "audio")
            val cell = qualityCell(label, format, selected) {
                quality = q
                termuxKind = "audio"
                termuxQuality = q.name
                renderQualityGrid()
            }
            val lp = LinearLayout.LayoutParams(0, -2, 1f)
            if (index % 2 == 1) lp.marginStart = dp(8)
            row?.addView(cell, lp)
        }
        if (!termuxMode) return
        // v7: video MP4 144p to 1440p is offered in Termux mode through yt-dlp
        val labels = linkedMapOf(
            "144" to "144p", "240" to "240p", "360" to "360p", "480" to "480p",
            "720" to "720p HD", "1080" to "1080p HD", "1440" to "2K 1440p"
        )
        var vRow: LinearLayout? = null
        V6Spec.videoQualities.forEachIndexed { index, key ->
            if (index % 2 == 0) {
                vRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
                }
                qualityGrid.addView(vRow)
            }
            val selected = termuxKind == "video" && termuxQuality == key
            val cell = qualityCell(labels[key] ?: "${key}p", "MP4 • Termux", selected) {
                termuxKind = "video"
                termuxQuality = key
                renderQualityGrid()
            }
            val lp = LinearLayout.LayoutParams(0, -2, 1f)
            if (index % 2 == 1) lp.marginStart = dp(8)
            vRow?.addView(cell, lp)
        }
    }

    private fun qualityCell(label: String, sub: String, selected: Boolean, onClick: () -> Unit): LinearLayout {
        val p = ThemeManager.palette(this)
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            isSelected = selected
            background = ThemeManager.clayChipDrawable(this@DownloadActivity, selected)
            isClickable = true
            setOnClickListener {
                onClick()
                ClayMotion.pulse(this)
            }
        }
        cell.addView(TextView(this).apply {
            text = label
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(if (selected) p.accent else p.textPrimary)
        })
        cell.addView(TextView(this).apply {
            text = sub
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(if (selected) p.accent else p.textMuted)
            setPadding(0, dp(2), 0, 0)
        })
        ClayMotion.install(cell)
        return cell
    }

    private fun showRenameDialog() {
        val edit = EditText(this).apply {
            setText(customTitle.ifBlank { previewTitle.text.toString() })
            setSingleLine()
            hint = t("rename_title")
        }
        val pad = dp(16)
        edit.setPadding(pad, pad, pad, pad)
        GlassDialog.Builder(this)
            .setTitle(t("rename_title"))
            .setView(edit)
            .setPositiveButton(t("save")) { _, _ ->
                customTitle = FormatPicker.tidyText(edit.text.toString()).take(80)
                previewTitle.text = customTitle.ifBlank { t("download_title") }
            }
            .setNegativeButton(t("cancel"), null)
            .show()
    }

    private fun updateSite() {
        val raw = input.text?.toString().orEmpty()
        val links = QueueMath.parseBatchLinks(raw)
        val link = LinkDetector.detect(raw)
        val p = ThemeManager.palette(this)
        when {
            raw.isBlank() -> {
                siteState.text = t("supported")
                siteState.setTextColor(p.textMuted)
                previewCard.visibility = View.GONE
            }
            links.size > 1 -> {
                siteState.text = "${links.size} ${t("links_found")}"
                siteState.setTextColor(p.accent)
                previewCard.visibility = View.GONE
            }
            link == null -> {
                siteState.text = t("no_link_found")
                siteState.setTextColor(p.textMuted)
                previewCard.visibility = View.GONE
            }
            link.site == Site.UNKNOWN -> {
                siteState.text = t("unsupported_now") + " (${LinkDetector.hostOf(link.url)})"
                siteState.setTextColor(ThemeManager.blend(p.textMuted, Color.RED, 0.35f))
                previewCard.visibility = View.GONE
            }
            else -> {
                siteState.text = "${t("detected")}: ${link.site.label} ✓"
                siteState.setTextColor(p.accent)
                fetchPreview(link)
            }
        }
    }

    /** v6.0.0 link preview: reads the real title and thumbnail when the site answers. */
    private fun fetchPreview(link: LinkInfo) {
        val seq = ++previewSeq
        customTitle = ""
        previewCard.visibility = View.VISIBLE
        previewThumb.setImageDrawable(null)
        previewTitle.text = t("preview_loading")
        previewMeta.text = link.site.label
        val fallback = LinkPreviewMath.fallback(link.url, link.site.label + " audio", link.site.label)
        AppExecutors.bg {
            var preview = fallback
            var bmp: Bitmap? = null
            try {
                val oembed = when (link.site) {
                    Site.YOUTUBE -> "https://www.youtube.com/oembed?format=json&url=" + Uri.encode(link.url)
                    Site.VIMEO -> "https://vimeo.com/api/oembed.json?url=" + Uri.encode(link.url)
                    Site.SOUNDCLOUD -> "https://soundcloud.com/oembed?format=json&url=" + Uri.encode(link.url)
                    else -> ""
                }
                if (oembed.isNotBlank()) {
                    val body = httpText(oembed)
                    LinkPreviewMath.fromJson(body, fallback.title, link.site.label)?.let { preview = it }
                }
                if (!preview.fromNetwork && link.site != Site.YOUTUBE) {
                    val html = httpText(link.url, 140_000)
                    val title = Regex("<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)", RegexOption.IGNORE_CASE)
                        .find(html)?.groupValues?.get(1)
                        ?: Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
                    val img = Regex("<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)", RegexOption.IGNORE_CASE)
                        .find(html)?.groupValues?.get(1).orEmpty()
                    if (!title.isNullOrBlank()) {
                        preview = LinkPreview(FormatPicker.decodeTitle(title.trim()), img, 0, link.site.label, true)
                    }
                }
                if (preview.thumbnailUrl.isNotBlank()) bmp = httpBitmap(preview.thumbnailUrl)
            } catch (_: Throwable) {
                // network preview is optional: fall back to the honest site label
            }
            val show = preview
            val image = bmp
            runOnUiThread {
                if (isFinishing || isDestroyed || seq != previewSeq) return@runOnUiThread
                previewTitle.text = customTitle.ifBlank { show.title }
                val dur = LinkPreviewMath.formatDuration(show.durationSec)
                previewMeta.text = buildString {
                    append(show.site)
                    if (dur.isNotBlank()) append(" • $dur")
                    append(if (show.fromNetwork) " • " + t("preview_ready") else " • " + t("preview_fail"))
                }
                if (image != null) previewThumb.setImageBitmap(image)
            }
        }
    }

    private fun httpText(url: String, max: Int = 200_000): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 12_000
            conn.readTimeout = 12_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", DownloadEngine.UA_DESKTOP)
            conn.setRequestProperty("Accept-Language", "en-US,en;q=0.8,bn;q=0.6")
            conn.inputStream.use { s ->
                val buf = ByteArray(16_384)
                val out = java.io.ByteArrayOutputStream(16_384)
                var total = 0
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    val keep = minOf(n, max - total)
                    if (keep > 0) { out.write(buf, 0, keep); total += keep }
                    if (total >= max) break
                }
                return String(out.toByteArray(), Charsets.UTF_8)
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun httpBitmap(url: String): Bitmap? {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 12_000
            conn.readTimeout = 12_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", DownloadEngine.UA_DESKTOP)
            val bytes = conn.inputStream.use { it.readBytes() }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } finally {
            conn.disconnect()
        }
    }

    private fun pasteFromClipboard() {
        try {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
            if (text.isBlank()) {
                ClaySnack.show(this, t("clipboard_empty"))
                return
            }
            val url = LinkDetector.extractUrl(text)
            input.setText(url.ifBlank { text.trim() })
            input.setSelection(input.text.length)
        } catch (e: Throwable) {
            CrashLog.handled(this, e, "download paste")
            ClaySnack.show(this, t("clipboard_error"))
        }
    }

    private fun startDownload() {
        val raw = input.text?.toString().orEmpty()
        val batch = QueueMath.parseBatchLinks(raw)
        val links: List<LinkInfo> = if (batch.size > 1) batch.mapNotNull { LinkDetector.detect(it) }
        else listOfNotNull(LinkDetector.detect(raw))
        if (links.isEmpty()) {
            showStatus(Lang.error(this, "no_link"))
            return
        }
        val valid = ArrayList<LinkInfo>()
        var unsupported = 0
        var badYouTube = 0
        for (link in links) {
            when {
                link.site == Site.UNKNOWN -> unsupported++
                link.site == Site.YOUTUBE && link.videoId == null -> badYouTube++
                else -> valid.add(link)
            }
        }
        if (valid.isEmpty()) {
            val msg = when {
                unsupported > 0 -> Lang.error(this, "unsupported_site")
                badYouTube > 0 -> "YouTube link has no video. Use a video link."
                else -> Lang.error(this, "no_link")
            }
            showStatus(msg)
            return
        }
        hideKeyboard()
        if (termuxMode) {
            sendLinksToTermux(valid)
            return
        }
        valid.forEach { Downloads.enqueue(this, it, quality) }
        input.setText("")
        statusLine.visibility = View.GONE
        val skipped = unsupported + badYouTube
        val msg = if (valid.size == 1 && skipped == 0) t("added_one")
        else "${t("added_many")}: ${valid.size}" + (if (skipped > 0) " • $skipped ${t("skipped")}" else "")
        ClaySnack.show(this, msg)
        render()
    }

    // ---------------------------------------------------------------- Termux (v7.0.0)

    private fun toggleTermuxMode() {
        termuxMode = !termuxMode
        applyTermuxModeUi()
        renderQualityGrid()
        ClaySnack.show(this, t(if (termuxMode) "termux_mode_on" else "termux_mode"))
    }

    private fun applyTermuxModeUi() {
        val p = ThemeManager.palette(this)
        termuxToggle.text = if (termuxMode) "✓ " + t("termux_mode") else t("termux_mode")
        termuxToggle.setTextColor(if (termuxMode) Color.WHITE else p.accent)
        termuxToggle.background = ThemeManager.clayButtonDrawable(this, termuxMode)
        val note = t(if (termuxMode) "termux_video_note" else "video_tool_note")
        termuxModeNote.text = note
        termuxModeNote.setTextColor(p.textSecondary)
        videoNote.text = note
        videoNote.setTextColor(p.textSecondary)
    }

    private fun renderTermuxState() {
        if (!this::termuxStateLine.isInitialized) return
        val p = ThemeManager.palette(this)
        val installed = TermuxBridge.isInstalled(this)
        val connected = installed && TermuxBridge.isConnected(this)
        val line = (if (installed) t("termux_status_installed") else t("termux_status_missing")) + "  •  " +
            (if (connected) t("termux_status_connected") else t("termux_status_not_connected"))
        termuxStateLine.text = line
        termuxStateLine.setTextColor(if (connected) p.accent else ThemeManager.blend(p.textSecondary, Color.RED, 0.25f))
        termuxStatusLine.text = if (installed) t("termux_setup_note") else Lang.termuxError(this, "termux_not_installed")
        termuxStatusLine.setTextColor(p.textSecondary)
    }

    /** v7.4.0: checks the local tool and starts it by itself when Termux was allowed before. */
    private fun refreshAutoSetup() {
        AutoSetupManager.autoStartIfPossible(this) { state ->
            if (isFinishing || isDestroyed) return@autoStartIfPossible
            applyAutoState(state)
        }
    }

    private fun applyAutoState(state: String) {
        autoState = state
        if (!this::autoChip.isInitialized) return
        val p = ThemeManager.palette(this)
        autoChip.text = t(if (state == AutoSetupMath.RUNNING_SETUP) "auto_setup_waiting" else AutoSetupMath.stateKey(state))
        autoChip.background = ThemeManager.clayChipDrawable(this, state == AutoSetupMath.READY)
        autoChip.setTextColor(
            when (state) {
                AutoSetupMath.READY -> p.accent
                AutoSetupMath.TERMUX_MISSING -> ThemeManager.blend(p.textSecondary, Color.RED, 0.25f)
                else -> p.textPrimary
            }
        )
        // When the tool is ready, links go to Termux by themselves unless the user picked in-app.
        if (state == AutoSetupMath.READY && !termuxMode && !userForcedInApp) {
            termuxMode = true
            applyTermuxModeUi()
            renderQualityGrid()
            ClaySnack.show(this, t("auto_setup_auto_on"))
        }
        renderTermuxState()
    }

    /** One tap: runs the whole Termux setup or start the status server; never asks for Python. */
    private fun startAutoSetup() {
        if (this::autoSetupBtn.isInitialized) ClayMotion.pulse(autoSetupBtn)
        if (!TermuxBridge.isInstalled(this)) {
            applyAutoState(AutoSetupMath.TERMUX_MISSING)
            GlassDialog.Builder(this)
                .setTitle(t("auto_setup"))
                .setMessage(Lang.termuxError(this, "termux_not_installed"))
                .setPositiveButton(t("termux_get_termux")) { _, _ -> openTermuxSite() }
                .setNegativeButton(t("close"), null)
                .show()
            return
        }
        ClaySnack.show(this, t("auto_setup_sent"))
        AutoSetupManager.runAutoSetup(
            this,
            onState = { st ->
                if (isFinishing || isDestroyed) return@runAutoSetup
                applyAutoState(st)
                when (st) {
                    AutoSetupMath.READY -> ClaySnack.show(this, t("auto_setup_ready"))
                    AutoSetupMath.PERMISSION_NEEDED, AutoSetupMath.FAILED -> ClaySnack.show(this, t("auto_setup_denied"))
                }
            },
            onCopied = {
                if (!isFinishing) ClaySnack.show(this, t("auto_setup_copied"))
            }
        )
    }

    /** Plain-language guide in English and Bangla with the copy fallback. */
    private fun showDownloadGuide() {
        GlassDialog.Builder(this)
            .setTitle(t("guide_title"))
            .setMessage(AutoSetupMath.guideSteps(Lang.isBangla(this)) + "\n\n" + AutoSetupMath.SETUP_COMMAND)
            .setPositiveButton(t("guide_copy")) { _, _ -> copySetupCommand() }
            .setNeutralButton(t("guide_open_termux")) { _, _ -> openTermuxApp() }
            .setNegativeButton(t("guide_ok"), null)
            .show()
    }

    private fun openTermuxSite() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TermuxSpec.TERMUX_GITHUB)))
        } catch (e: Throwable) {
            CrashLog.handled(this, e, "open termux site")
            ClaySnack.show(this, t("no_browser"))
        }
    }

    private fun openTermuxApp(): Boolean {
        return try {
            val i = packageManager.getLaunchIntentForPackage(TermuxSpec.PACKAGE)
            if (i == null) {
                ClaySnack.show(this, Lang.termuxError(this, "termux_not_installed"))
                false
            } else {
                startActivity(i)
                true
            }
        } catch (e: Throwable) {
            CrashLog.handled(this, e, "open termux")
            false
        }
    }

    private fun showTermuxSetup() {
        val msg = t("termux_setup_steps") + "\n\n" + TermuxSpec.SETUP_COMMAND
        GlassDialog.Builder(this)
            .setTitle(t("termux_setup_title"))
            .setMessage(msg)
            .setPositiveButton(t("termux_copy_setup")) { _, _ -> copySetupCommand() }
            .setNeutralButton(t("termux_open_termux")) { _, _ -> openTermuxApp() }
            .setNegativeButton(t("close"), null)
            .show()
    }

    private fun copySetupCommand() {
        try {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("termux setup", TermuxSpec.SETUP_COMMAND))
            ClaySnack.show(this, t("termux_setup_copied"))
        } catch (e: Throwable) {
            CrashLog.handled(this, e, "copy setup")
            ClaySnack.show(this, t("clipboard_error"))
        }
    }

    private fun quickSendToTermux() {
        val raw = input.text?.toString().orEmpty()
        val batch = QueueMath.parseBatchLinks(raw)
        val links: List<LinkInfo> = if (batch.size > 1) batch.mapNotNull { LinkDetector.detect(it) }
        else listOfNotNull(LinkDetector.detect(raw))
        val valid = links.filter { it.site != Site.UNKNOWN && !(it.site == Site.YOUTUBE && it.videoId == null) }
        if (valid.isEmpty()) {
            showStatus(Lang.error(this, if (links.isEmpty()) "no_link" else "unsupported_site"))
            return
        }
        hideKeyboard()
        sendLinksToTermux(valid)
    }

    private fun sendLinksToTermux(links: List<LinkInfo>) {
        var sent = 0
        var lastFail: TermuxBridge.SendResult? = null
        for (link in links) {
            val single = links.size == 1 && previewCard.visibility == View.VISIBLE
            val title = if (single) previewTitle.text?.toString().orEmpty() else link.site.label
            val (kind, q) = AutoSetupMath.handoffPlan(termuxMode && termuxKind == "video", termuxQuality, quality.name)
            val pair = TermuxBridge.send(this, link.url, kind, q, title)
            if (pair.first == TermuxBridge.SendResult.SENT && pair.second != null) {
                val job = pair.second!!
                termuxActive[job.id] = job
                termuxStatus[job.id] = null
                sent++
            } else {
                lastFail = pair.first
            }
        }
        if (sent > 0) {
            input.setText("")
            statusLine.visibility = View.GONE
            startPolling()
            renderTermuxCards()
            ClaySnack.show(this, t("termux_sent"))
            if (lastFail == null) return
        }
        lastFail?.let { showTermuxFallback(it, links) }
    }

    private fun showTermuxFallback(result: TermuxBridge.SendResult, links: List<LinkInfo>) {
        val msg = Lang.termuxError(this, TermuxBridge.fallbackMessageKey(result))
        showStatus(msg)
        val b = GlassDialog.Builder(this)
            .setTitle(t("termux_title"))
            .setMessage(msg)
            .setNegativeButton(t("close"), null)
        if (result == TermuxBridge.SendResult.NOT_INSTALLED) {
            b.setNeutralButton(t("termux_get_termux")) { _, _ -> openTermuxSite() }
        } else {
            b.setNeutralButton(t("termux_connect")) { _, _ -> showTermuxSetup() }
        }
        b.setPositiveButton(t("termux_use_in_app")) { _, _ ->
            userForcedInApp = true
            termuxMode = false
            applyTermuxModeUi()
            renderQualityGrid()
            links.forEach { Downloads.enqueue(this, it, quality) }
            ClaySnack.show(this, t("added_one"))
            render()
        }
        b.show()
    }

    private fun powerSave(): Boolean = try {
        (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode
    } catch (_: Throwable) {
        false
    }

    private fun startPolling() {
        renderTermuxState()
        if (termuxActive.isEmpty() || polling) return
        polling = true
        pollHandler.removeCallbacks(pollRunnable)
        pollHandler.post(pollRunnable)
    }

    private fun stopPolling() {
        polling = false
        pollHandler.removeCallbacks(pollRunnable)
    }

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (termuxActive.isEmpty()) {
                polling = false
                return
            }
            val jobs = termuxActive.values.toList()
            AppExecutors.bg {
                val out = HashMap<String, TermuxStatus?>()
                val act = this@DownloadActivity
                for (j in jobs) out[j.id] = TermuxBridge.poll(act, j.id, j.port)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    for (j in jobs) {
                        val st = out[j.id]
                        termuxStatus[j.id] = st
                        when {
                            st == null -> TermuxBridge.notifyProgress(act, j, null)
                            st.isDone -> onTermuxDone(j, st)
                            st.isError || st.isPaused -> onTermuxFinished(j, st)
                            else -> {
                                TermuxBridge.markConnected(act)
                                TermuxBridge.notifyProgress(act, j, st)
                            }
                        }
                    }
                    renderTermuxCards()
                    renderTermuxState()
                }
            }
            if (termuxActive.isNotEmpty()) {
                pollHandler.postDelayed(this, if (powerSave()) 3000L else 1000L)
            } else {
                polling = false
            }
        }
    }

    private fun onTermuxDone(job: TermuxJob, status: TermuxStatus) {
        termuxActive.remove(job.id)
        TermuxBridge.removeActive(this, job.id)
        termuxFinished[job.id] = job to status
        TermuxBridge.markConnected(this)
        TermuxBridge.notifyProgress(this, job, status)
        try { LibraryRepository.refresh(this) } catch (_: Throwable) { }
        ClaySnack.show(this, t("termux_done"))
    }

    private fun onTermuxFinished(job: TermuxJob, status: TermuxStatus) {
        termuxActive.remove(job.id)
        TermuxBridge.removeActive(this, job.id)
        termuxFinished[job.id] = job to status
        TermuxBridge.notifyProgress(this, job, status)
    }

    private fun termuxCardFor(id: String): TermuxCardUi {
        termuxCards[id]?.let { return it }
        val p = ThemeManager.palette(this)
        val c = TermuxCardUi(id)
        val root = LinearLayout(this).apply {
            this.id = R.id.dl_card
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            background = ThemeManager.clayPanelDrawable(this@DownloadActivity)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val badge = TextView(this).apply {
            text = "TERMUX"; textSize = 10f; setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
            setPadding(dp(9), dp(4), dp(9), dp(4)); background = ThemeManager.clayChipDrawable(this@DownloadActivity, true); setTextColor(p.textPrimary)
        }
        top.addView(badge)
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, dp(8), 0) }
        c.title = TextView(this).apply { textSize = 15f; setTypeface(typeface, Typeface.BOLD); maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setTextColor(p.textPrimary) }
        titles.addView(c.title, matchWrap())
        c.subtitle = TextView(this).apply { textSize = 12f; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setTextColor(p.textSecondary) }
        titles.addView(c.subtitle, matchWrap())
        top.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        c.percent = TextView(this).apply { textSize = 22f; setTypeface(typeface, Typeface.BOLD); gravity = Gravity.END; setTextColor(p.accent) }
        top.addView(c.percent)
        root.addView(top, matchWrap())
        c.bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; isIndeterminate = false; minimumHeight = dp(10)
            layoutParams = LinearLayout.LayoutParams(-1, dp(12)).apply { topMargin = dp(10) }
        }
        root.addView(c.bar)
        styleProgress(c.bar, p)
        c.meta = TextView(this).apply { textSize = 12f; setPadding(0, dp(7), 0, 0); setTextColor(p.textMuted) }
        root.addView(c.meta, matchWrap())
        c.actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        root.addView(c.actions, matchWrap())
        c.root = root
        ClayMotion.install(root)
        termuxCards[id] = c
        return c
    }

    private fun bindTermuxCard(c: TermuxCardUi, job: TermuxJob, status: TermuxStatus?, active: Boolean) {
        val title = status?.title?.ifBlank { job.title }?.ifBlank { t("termux_job") } ?: job.title.ifBlank { t("termux_job") }
        c.title.text = title
        val mode = if (job.kind == "video") "MP4 ${job.quality}p" else "M4A ${job.quality}"
        when {
            active && status == null -> {
                c.subtitle.text = t("termux_running")
                c.percent.text = "…"
                c.bar.isIndeterminate = true
                c.meta.text = t("termux_job") + " ${job.id}"
            }
            active && status != null -> {
                c.subtitle.text = mode
                c.percent.text = TermuxStatusMath.formatPercent(status.percent)
                c.bar.isIndeterminate = false
                c.bar.progress = status.percent
                c.meta.text = buildString {
                    val sp = TermuxStatusMath.formatSpeed(status.speedBps)
                    if (sp.isNotBlank()) append(sp)
                    val eta = TermuxStatusMath.formatEta(status.etaSec)
                    if (eta.isNotBlank()) { if (isNotEmpty()) append("  •  "); append(eta) }
                    if (isNotEmpty()) append("  •  "); append(t("termux_job") + " " + job.id)
                }
            }
            status != null && status.isDone -> {
                c.subtitle.text = t("termux_done") + (if (status.filename.isNotBlank()) " • ${status.filename}" else "")
                c.percent.text = "100%"
                c.bar.isIndeterminate = false
                c.bar.progress = 100
                c.meta.text = status.filepath.ifBlank { mode }
            }
            status != null && status.isPaused -> {
                c.subtitle.text = t("termux_paused")
                c.percent.text = TermuxStatusMath.formatPercent(status.percent)
                c.bar.isIndeterminate = false
                c.bar.progress = status.percent
                c.meta.text = mode
            }
            else -> {
                c.subtitle.text = t("termux_failed")
                c.percent.text = "!"
                c.bar.isIndeterminate = false
                c.bar.progress = 0
                c.meta.text = status?.error?.ifBlank { t("termux_failed") } ?: t("termux_failed")
            }
        }
        val stateKey = "$active|${status?.state ?: "null"}|${TermuxBridge.isConnected(this)}"
        if (c.builtState == stateKey) return
        c.builtState = stateKey
        c.actions.removeAllViews()
        fun add(label: String, primary: Boolean, onClick: () -> Unit) {
            val b = chipButton(label, primary, onClick)
            val lp = LinearLayout.LayoutParams(0, dp(42), 1f)
            if (c.actions.childCount > 0) lp.marginStart = dp(6)
            c.actions.addView(b, lp)
        }
        if (active) {
            add(t("cancel"), false) {
                if (TermuxBridge.stop(this, job.id, job.port)) ClaySnack.show(this, t("termux_stop_sent"))
                else ClaySnack.show(this, t("termux_send_failed"))
            }
        } else if (status != null && status.isDone) {
            add(t("play_now"), true) { playTermuxResult(status) }
            add(t("remove"), false) { removeTermuxCard(job.id) }
        } else {
            add(t("retry"), true) {
                val pair = TermuxBridge.send(this, job.url, job.kind, job.quality, job.title)
                if (pair.first == TermuxBridge.SendResult.SENT && pair.second != null) {
                    removeTermuxCard(job.id, keepNotification = false)
                    termuxActive[pair.second!!.id] = pair.second!!
                    termuxStatus[pair.second!!.id] = null
                    startPolling()
                    renderTermuxCards()
                } else {
                    showTermuxFallback(pair.first, listOfNotNull(LinkDetector.detect(job.url)))
                }
            }
            add(t("remove"), false) { removeTermuxCard(job.id) }
        }
    }

    private fun removeTermuxCard(id: String, keepNotification: Boolean = false) {
        termuxActive.remove(id)
        termuxFinished.remove(id)
        TermuxBridge.removeActive(this, id)
        if (!keepNotification) TermuxBridge.cancelNotification(this, id)
        termuxCards.remove(id)?.let { c -> termuxContainer.removeView(c.root) }
        termuxOrder.remove(id)
        renderTermuxCards()
    }

    private fun renderTermuxCards() {
        if (!this::termuxContainer.isInitialized) return
        val ids = ArrayList<String>()
        ids.addAll(termuxActive.keys)
        ids.addAll(termuxFinished.keys)
        if (ids != termuxOrder) {
            termuxOrder.clear()
            termuxOrder.addAll(ids)
            termuxContainer.removeAllViews()
            for (id in ids) termuxContainer.addView(termuxCardFor(id).root)
        }
        for (id in ids) {
            val active = termuxActive[id]
            if (active != null) {
                bindTermuxCard(termuxCardFor(id), active, termuxStatus[id], true)
            } else {
                val pair = termuxFinished[id] ?: continue
                bindTermuxCard(termuxCardFor(id), pair.first, pair.second, false)
            }
        }
    }

    private fun playTermuxResult(status: TermuxStatus) {
        try { LibraryRepository.refresh(this) } catch (_: Throwable) { }
        val name = status.filename.ifBlank { status.filepath.substringAfterLast('/') }
        val song = LibraryRepository.songs.firstOrNull { s -> name.isNotBlank() && s.path?.endsWith(name) == true }
        if (song == null) {
            ClaySnack.show(this, t("scan_library"))
            return
        }
        Player.init(this)
        Player.playManual(this, song, listOf(song))
        startActivity(Intent(this, NowPlayingActivity::class.java))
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
        // v7: pick up saved Termux job ids again after the screen is reopened
        for (j in TermuxBridge.activeJobs(this)) {
            if (!termuxActive.containsKey(j.id) && !termuxFinished.containsKey(j.id)) {
                termuxActive[j.id] = j
                termuxStatus[j.id] = null
            }
        }
        if (termuxActive.isNotEmpty()) {
            startPolling()
            renderTermuxCards()
        }
        renderTermuxState()
        refreshAutoSetup()
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.apply(this)
        renderPath()
        renderTermuxState()
        refreshAutoSetup()
    }

    override fun onStop() {
        if (listenerOn) {
            Downloads.removeListener(listener)
            listenerOn = false
        }
        stopPolling()
        super.onStop()
    }

    override fun onDestroy() {
        pollHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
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
        val active = all.filter { it.isActive || it.status == DlTask.PAUSED }
        val history = all.filter { !it.isActive && it.status != DlTask.PAUSED }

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
        activeHeader.text = if (active.isEmpty()) t("downloads") else "${t("downloads")} • ${active.size} ${t("active")}"
        historyHeader.text = if (history.isEmpty()) t("history") else "${t("history")} • ${history.size}"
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
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        card.badge = TextView(this).apply {
            textSize = 10f; setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
            setPadding(dp(9), dp(4), dp(9), dp(4)); letterSpacing = 0.08f
        }
        top.addView(card.badge)
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, dp(8), 0) }
        card.title = TextView(this).apply { textSize = 15f; setTypeface(typeface, Typeface.BOLD); maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }
        titles.addView(card.title, matchWrap())
        card.subtitle = TextView(this).apply { textSize = 12f; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, dp(2), 0, 0) }
        titles.addView(card.subtitle, matchWrap())
        top.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        card.percent = TextView(this).apply { textSize = 22f; setTypeface(typeface, Typeface.BOLD); gravity = Gravity.END }
        top.addView(card.percent)
        root.addView(top, matchWrap())
        card.bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; isIndeterminate = false; minimumHeight = dp(10)
            layoutParams = LinearLayout.LayoutParams(-1, dp(12)).apply { topMargin = dp(10) }
        }
        root.addView(card.bar)
        card.meta = TextView(this).apply { textSize = 12f; setPadding(0, dp(7), 0, 0) }
        root.addView(card.meta, matchWrap())
        card.actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, 0) }
        root.addView(card.actions, matchWrap())
        card.root = root
        cards[taskId] = card
        return card
    }

    private fun bindCard(card: TaskCard, task: DlTask, p: ThemeManager.Palette) {
        val stateKey = "${task.status}|${ThemeManager.isDark(this)}|${p.accent}|${p.radiusDp}"
        val fresh = card.stateKey != stateKey
        if (fresh) {
            card.stateKey = stateKey
            card.root.background = ThemeManager.clayPanelDrawable(this)
            card.badge.background = ThemeManager.clayChipDrawable(this, true)
            card.badge.setTextColor(p.textPrimary)
            card.badge.text = task.site.name.take(12)
            card.percent.setTextColor(p.accent)
            card.title.setTextColor(p.textPrimary)
            card.subtitle.setTextColor(p.textSecondary)
            card.meta.setTextColor(p.textMuted)
            styleProgress(card.bar, p)
            buildActions(card, task, p)
            ClayMotion.install(card.root)
        }

        card.title.text = task.title
        card.subtitle.text = when (task.status) {
            DlTask.QUEUED -> t("queued")
            DlTask.RESOLVING -> task.stage.ifBlank { t("resolving") }
            DlTask.DOWNLOADING -> if (task.note.isNotBlank()) task.note else t("downloading_audio")
            DlTask.DONE -> buildString {
                append(t("saved_musicplus"))
                task.filePath?.let { append(" • $it") }
            }
            DlTask.FAILED -> task.error ?: t("download_failed")
            DlTask.CANCELED -> t("cancelled")
            DlTask.PAUSED -> t("paused")
            else -> ""
        }
        if (task.status == DlTask.FAILED) card.subtitle.setTextColor(ThemeManager.blend(p.textSecondary, Color.RED, 0.45f))
        else card.subtitle.setTextColor(p.textSecondary)

        when (task.status) {
            DlTask.QUEUED, DlTask.RESOLVING -> {
                card.percent.text = "…"
                card.bar.isIndeterminate = true
                card.meta.text = if (task.status == DlTask.QUEUED) "${t("queued")} • ${task.quality.label}" else "Working…"
            }
            DlTask.DOWNLOADING -> {
                card.percent.text = "${task.percent}%"
                card.bar.isIndeterminate = false
                card.bar.progress = task.percent
                card.meta.text = buildString {
                    if (task.total > 0) append("${mb(task.bytes)} MB / ${mb(task.total)} MB") else append("${mb(task.bytes)} MB")
                    if (task.speedBps > 0) append("  •  ${mb(task.speedBps)} MB/s")
                    val eta = etaSeconds(task)
                    if (eta > 0) append("  •  ${etaText(eta)}")
                }
            }
            DlTask.PAUSED -> {
                card.percent.text = "${task.percent}%"
                card.bar.isIndeterminate = false
                card.bar.progress = task.percent
                card.meta.text = if (task.bytes > 0 && task.total > 0) "${mb(task.bytes)} MB / ${mb(task.total)} MB" else ""
            }
            DlTask.DONE -> {
                card.percent.text = "100%"
                card.bar.isIndeterminate = false
                card.bar.progress = 100
                card.meta.text = buildString {
                    if (task.total > 0) append("${mb(task.total)} MB")
                    if (task.note.isNotBlank()) { if (isNotEmpty()) append("  •  "); append(task.note) }
                    if (isNotEmpty()) append("  •  ")
                    append("${task.quality.label} • ${task.site.label}")
                }
            }
            DlTask.FAILED -> {
                card.percent.text = if (task.percent > 0) "${task.percent}%" else "!"
                card.bar.isIndeterminate = false
                card.bar.progress = 0
                card.meta.text = if (task.bytes > 0 && task.total > 0)
                    LangStrings.t("retry_resumes", Lang.code(this)).replace("%1\$s", mb(task.bytes)).replace("%2\$s", mb(task.total))
                else t("nothing_saved")
            }
            else -> {
                card.percent.text = "—"
                card.bar.isIndeterminate = false
                card.bar.progress = 0
                card.meta.text = if (task.total > 0) "${mb(task.total)} MB" else ""
            }
        }
    }

    private fun buildActions(card: TaskCard, task: DlTask, p: ThemeManager.Palette) {
        card.actions.removeAllViews()
        fun row(vararg buttons: Pair<String, Pair<Boolean, () -> Unit>>) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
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
                t("open_browser") to (true to {
                    if (!LinkFallback.openBrowser(this, task.url)) ClaySnack.show(this, t("no_browser"))
                }),
                t("share_link") to (false to {
                    if (!LinkFallback.shareExternal(this, task.url)) ClaySnack.show(this, t("no_share"))
                })
            )
        }
        when (task.status) {
            DlTask.QUEUED, DlTask.RESOLVING, DlTask.DOWNLOADING -> row(
                t("pause") to (false to {
                    Downloads.pause(this, task.id)
                    render()
                }),
                t("cancel") to (false to {
                    Downloads.cancel(this, task.id)
                    render()
                })
            )
            DlTask.PAUSED -> {
                row(
                    t("resume") to (true to {
                        Downloads.retry(this, task.id)
                        render()
                    }),
                    t("remove") to (false to {
                        Downloads.remove(this, task.id)
                        render()
                    })
                )
            }
            DlTask.FAILED -> {
                fallbackRow()
                row(
                    t("retry") to (false to {
                        Downloads.retry(this, task.id)
                        ClaySnack.show(this, t("retrying"))
                        render()
                    }),
                    t("remove") to (false to {
                        Downloads.remove(this, task.id)
                        render()
                    })
                )
            }
            DlTask.CANCELED -> {
                fallbackRow()
                row(
                    t("retry") to (false to { Downloads.retry(this, task.id); render() }),
                    t("remove") to (false to { Downloads.remove(this, task.id); render() })
                )
            }
            DlTask.DONE -> row(
                t("play_now") to (true to { playTask(task) }),
                t("add_playlist") to (false to { addTaskToPlaylist(task) }),
                t("remove") to (false to { Downloads.remove(this, task.id); render() })
            )
        }
    }

    private fun playTask(task: DlTask) {
        val soundId = task.songId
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

    private fun addTaskToPlaylist(task: DlTask) {
        if (task.songId < 0) {
            ClaySnack.show(this, "The song is still being added to the library. Try again in a moment.")
            return
        }
        showAddToPlaylistDialog(this, task.songId)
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

    private fun etaSeconds(task: DlTask): Int {
        if (task.speedBps <= 0 || task.total <= task.bytes) return 0
        return ((task.total - task.bytes) / task.speedBps).toInt().coerceIn(1, 86_400)
    }

    private fun etaText(sec: Int): String = if (sec >= 60) "${sec / 60}m ${sec % 60}s" else "${sec}s"

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
}
