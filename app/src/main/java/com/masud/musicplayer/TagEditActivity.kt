package com.masud.musicplayer

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream

/**
 * Tag editor: change song title, artist, album and cover.
 *
 * The edit is always stored as an app-level override so it works on every Android version
 * and every format without extra storage permission. Saving also tries to update the
 * MediaStore row for other apps when the system allows it.
 */
class TagEditActivity : Activity() {

    private var songId: Long = -1L
    private var coverUri: String? = null
    private lateinit var titleInput: EditText
    private lateinit var artistInput: EditText
    private lateinit var albumInput: EditText
    private lateinit var coverPreview: ImageView
    private lateinit var coverState: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        songId = intent.getLongExtra(EXTRA_SONG_ID, -1L)
        val song = LibraryRepository.songById(songId)
        if (song == null) {
            finish()
            return
        }
        buildUi(song)
        ThemeManager.apply(this)
    }

    private fun buildUi(song: Song) {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(24))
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
            contentDescription = "Back"
            setOnClickListener { finish() }
        }
        header.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))
        header.addView(label("Edit tags", 20f, true), LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header, matchWrap())
        root.addView(
            label(song.path ?: "MediaStore item", 11f, false).apply {
                alpha = 0.7f
                setPadding(0, dp(2), 0, dp(12))
            },
            matchWrap()
        )

        val existing = UserData.tagOverride(this, song.id)
        coverUri = existing?.coverPath ?: song.coverOverride ?: song.artworkUri.toString()

        titleInput = edit(song.title, "Title")
        root.addView(field("Title", titleInput), matchWrap())
        artistInput = edit(song.artist, "Artist")
        root.addView(field("Artist", artistInput), matchWrap())
        albumInput = edit(song.album, "Album")
        root.addView(field("Album", albumInput), matchWrap())

        root.addView(label("Cover", 13f, true).apply { setPadding(0, dp(14), 0, dp(6)) }, matchWrap())
        coverPreview = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(110), dp(110))
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        root.addView(coverPreview, LinearLayout.LayoutParams(dp(110), dp(110)))
        coverState = label("", 11f, false).apply { alpha = 0.75f; setPadding(0, dp(4), 0, 0) }
        root.addView(coverState, matchWrap())
        updateCoverPreview()

        val pick = Button(this).apply {
            text = "Choose cover image"
            isAllCaps = false
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
                try {
                    startActivityForResult(intent, REQ_COVER)
                } catch (t: Throwable) {
                    CrashLog.handled(this@TagEditActivity, t, "tag cover picker")
                    toast("No file picker is available")
                }
            }
        }
        root.addView(pick, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(10) })

        val save = Button(this).apply {
            text = "Save changes"
            isAllCaps = false
            setOnClickListener { saveChanges(song) }
        }
        root.addView(save, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(18) })

        val reset = Button(this).apply {
            text = "Remove my edits"
            isAllCaps = false
            setOnClickListener {
                UserData.clearTagOverride(this@TagEditActivity, song.id)
                LibraryRepository.refresh(this@TagEditActivity)
                toast("Edits removed")
                finish()
            }
        }
        root.addView(reset, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })

        root.addView(
            label(
                "Edits are saved inside MUSIC PLAYER and work for every format. When the system allows it, the MediaStore title, artist and album are updated too so other apps see them.",
                11f, false
            ).apply { setPadding(0, dp(14), 0, 0); alpha = 0.75f },
            matchWrap()
        )
    }

    private fun updateCoverPreview() {
        val uri = coverUri?.let { Uri.parse(it) }
        if (uri != null) Artwork.load(this, uri, coverPreview) else Artwork.load(this, null, coverPreview)
        val custom = uri?.scheme == "file"
        coverState.text = if (custom) "Custom cover saved" else "Using album cover from the file"
    }

    private fun saveChanges(song: Song) {
        try {
            val title = titleInput.text.toString().trim().ifEmpty { song.title }
            val artist = artistInput.text.toString().trim().ifEmpty { song.artist }
            val album = albumInput.text.toString().trim().ifEmpty { song.album }
            val cover = coverUri?.takeIf { it != song.artworkUri.toString() }

            // Best-effort MediaStore update for other apps; may be refused on newer Android.
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.TITLE, title)
                    put(MediaStore.Audio.Media.ARTIST, artist)
                    put(MediaStore.Audio.Media.ALBUM, album)
                }
                contentResolver.update(song.uri, values, null, null)
            } catch (_: Throwable) {
                // Refused by the system: the in-app override below still works.
            }

            UserData.saveTagOverride(this, song.id, TagOverride(title, artist, album, cover))
            LibraryRepository.refresh(this)
            Player.notifyThemeChanged()
            toast("Tags saved")
            finish()
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "tag save")
            toast("Could not save tags")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_COVER || resultCode != RESULT_OK) return
        val source = data?.data ?: return
        AppExecutors.bg {
            try {
                val dir = File(filesDir, "covers").apply { mkdirs() }
                val file = File(dir, "cover_${songId}.img")
                contentResolver.openInputStream(source)?.use { input ->
                    FileOutputStream(file).use { out -> input.copyTo(out) }
                }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    coverUri = Uri.fromFile(file).toString()
                    updateCoverPreview()
                }
            } catch (t: Throwable) {
                CrashLog.handled(this, t, "tag cover copy")
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    toast("ছবিটি পড়া যায়নি / Could not read that image")
                }
            }
        }
    }

    private fun field(name: String, input: EditText): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(10), 0, 0)
        addView(label(name, 12f, true), matchWrap())
        addView(input, matchWrap())
    }

    private fun edit(value: String, hint: String): EditText = EditText(this).apply {
        setText(value)
        this.hint = hint
        setSingleLine()
    }

    private fun label(text: String, size: Float, bold: Boolean): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = ClaySnack.show(this, message)

    companion object {
        private const val EXTRA_SONG_ID = "song_id"
        private const val REQ_COVER = 9201

        fun start(context: android.content.Context, songId: Long) {
            context.startActivity(
                Intent(context, TagEditActivity::class.java).putExtra(EXTRA_SONG_ID, songId)
            )
        }
    }
}
