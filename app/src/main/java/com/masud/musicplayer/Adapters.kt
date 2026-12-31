package com.masud.musicplayer

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView

/**
 * One list row. Section headers use keys starting with "h:" and have no songId.
 * songIds holds the context list, so tapping a song can start playback from it.
 */
data class Row(
    val key: String,
    val title: String,
    val subtitle: String = "",
    val trailing: String = "",
    val art: Uri? = null,
    val songId: Long? = null,
    val songIds: List<Long> = emptyList(),
    val playlistId: String? = null,
    /** Collection icon (heart, clock, star...) shown in a pink circle instead of artwork. */
    val iconRes: Int? = null,
    /** v7.1.0 playlist collage: song ids used for the 2 to 4 tile cover when there is no cover. */
    val collageIds: List<Long> = emptyList()
)

fun songRow(song: Song, contextIds: List<Long>): Row = Row(
    key = "s:${song.id}",
    title = song.uiTitle,
    subtitle = listOf(song.uiArtist, song.uiAlbum).filter { it.isNotBlank() && !it.equals("Music+", true) }
        .ifEmpty { listOf(song.uiAlbum) }.joinToString(" • "),
    trailing = formatTime(song.durationMs),
    art = song.artworkUri,
    songId = song.id,
    songIds = contextIds
)

class RowAdapter(context: Context, private val rows: MutableList<Row>) : BaseAdapter() {

    private val inflater = LayoutInflater.from(context)
    private val appContext = context.applicationContext

    /** Selected song ids. Rows read this flag; the owner decides when to rebuild. */
    var selected: Set<Long> = emptySet()

    /** Optional callback after a row's Unfav icon was tapped. */
    var onUnfavToggled: ((Long, Boolean) -> Unit)? = null

    /**
     * Row tap and long-press callbacks. The row view itself handles the touch through a real
     * OnClickListener, so a tap works even when the row holds a clickable child icon
     * (the Unfav button) and works on the very first tap.
     */
    var onRowClick: ((Row) -> Unit)? = null
    var onRowLongClick: ((Row, View) -> Boolean)? = null

    // Clay card background and palette are cached per design, so scrolling does not build
    // new gradient drawables for every row bind.
    private var cachedDesignKey: Int = 0
    private var cachedPanel: Drawable? = null
    private var cachedPalette: ThemeManager.Palette? = null
    private var cachedSphere: Drawable? = null

    private fun paletteNow(): ThemeManager.Palette {
        val p = ThemeManager.palette(appContext)
        val key = 31 * (31 * (31 * (31 * p.accent + if (p.dark) 1 else 0) + p.radiusDp.toInt()) +
            p.elevation.toInt()) + p.cardTop * 31 + p.cardBottom
        if (key != cachedDesignKey || cachedPanel == null || cachedPalette == null) {
            cachedDesignKey = key
            cachedPanel = ThemeManager.clayPanelDrawable(appContext)
            cachedPalette = p
            cachedSphere = null
        }
        return cachedPalette ?: p
    }

    override fun getCount(): Int = rows.size

    override fun getItem(position: Int): Row = rows[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val recycled = convertView != null
        val v = convertView ?: inflater.inflate(R.layout.item_row, parent, false)
        val row = rows.getOrNull(position) ?: Row(key = "", title = "")
        val isHeader = row.key.startsWith("h:")

        val title = v.findViewById<TextView>(R.id.row_title)
        title.text = row.title
        title.setTypeface(null, if (isHeader) Typeface.BOLD else Typeface.NORMAL)
        // Section headers are accent text on a transparent strip, not a clay card.
        title.isSelected = isHeader
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, if (isHeader) 17f else 15f)
        title.setTag(R.id.tag_text_base, title.textSize)

        val subtitle = v.findViewById<TextView>(R.id.row_subtitle)
        subtitle.text = row.subtitle
        subtitle.visibility = if (row.subtitle.isEmpty()) View.GONE else View.VISIBLE

        v.findViewById<TextView>(R.id.row_trailing).text = row.trailing

        val art = v.findViewById<ImageView>(R.id.row_art)
        art.visibility = if (isHeader) View.GONE else View.VISIBLE
        if (isHeader) {
            Artwork.clear(art)
            art.setImageResource(R.drawable.ic_music)
        } else if (row.iconRes != null && row.collageIds.isNotEmpty() && CollageStore.drawable(appContext, row.collageIds) != null) {
            // v7.1.0: playlists without a cover draw a cached 2 to 4 tile collage.
            art.background = null
            art.setPadding(0, 0, 0, 0)
            art.imageTintList = null
            art.scaleType = ImageView.ScaleType.CENTER_CROP
            art.setTag(R.id.tag_artwork_key, null)
            art.setImageDrawable(CollageStore.drawable(appContext, row.collageIds))
        } else if (row.iconRes != null) {
            // Collections keep their own icon (heart, clock, plus, star, moon, ban...).
            Artwork.clear(art)
            art.setImageResource(row.iconRes)
            art.imageTintList = ColorStateList.valueOf(android.graphics.Color.WHITE)
            // Glossy 3D sphere behind the collection icon.
            val sphere = paletteNow().let { p -> cachedSphere ?: SphereDrawable.accent(p.accent).also { cachedSphere = it } }
            art.background = sphere
            val pad = (11 * appContext.resources.displayMetrics.density).toInt()
            art.setPadding(pad, pad, pad, pad)
            art.scaleType = ImageView.ScaleType.CENTER_INSIDE
        } else {
            art.background = null
            art.setPadding(0, 0, 0, 0)
            art.imageTintList = null
            art.scaleType = ImageView.ScaleType.CENTER_CROP
            if (row.art == null) {
                // v2.4: gradient initial avatar for songs and collections without a cover.
                Artwork.clear(art)
                art.setImageDrawable(AvatarDrawable(row.title, paletteNow().accent))
            } else {
                Artwork.load(appContext, row.art, art)
            }
        }

        val palette = paletteNow()
        val songId = row.songId
        val isSelected = songId != null && selected.contains(songId)
        v.isSelected = isSelected
        if (isHeader) {
            v.background = null
            v.elevation = 0f
            ClayMotion.release(v)
        } else {
            v.background = cachedPanel
            v.alpha = if (isSelected) 1f else 0.97f
            v.elevation = palette.elevation * (if (isSelected) 0.55f else 0.28f) * appContext.resources.displayMetrics.density
        }
        // Tap and long-press are bound on the row view itself, never on the ListView item
        // listener, so the row opens every time even with the Unfav icon inside it.
        v.isClickable = true
        v.isFocusable = false
        v.setOnClickListener {
            if (!isHeader) onRowClick?.invoke(row)
        }
        val longPress = onRowLongClick
        if (longPress != null) {
            v.isLongClickable = true
            v.setOnLongClickListener { longPress(row, v) }
        } else {
            v.isLongClickable = false
            v.setOnLongClickListener(null)
        }
        // Recycled rows follow the user's text size and accent rules.
        ThemeManager.styleText(v, palette)

        // Unfav (block from autoplay) toggle on every song row.
        val unfavBtn = v.findViewById<ImageButton>(R.id.row_unfav)
        if (isHeader || songId == null) {
            unfavBtn.visibility = View.GONE
            unfavBtn.setOnClickListener(null)
        } else {
            unfavBtn.visibility = View.VISIBLE
            unfavBtn.isFocusable = false
            unfavBtn.isFocusableInTouchMode = false
            val blocked = try {
                UserData.isUnfav(appContext, songId)
            } catch (_: Throwable) {
                false
            }
            unfavBtn.imageTintList = ColorStateList.valueOf(if (blocked) palette.accent else palette.iconSecondary)
            unfavBtn.alpha = if (blocked) 1f else 0.55f
            unfavBtn.setOnClickListener {
                try {
                    val nowBlocked = UserData.toggleUnfav(appContext, songId)
                    Player.onUnfavChanged()
                    appContext.toast(
                        if (nowBlocked) "Added to Unfav. It will only play when you tap it."
                        else "Removed from Unfav"
                    )
                    onUnfavToggled?.invoke(songId, nowBlocked)
                    notifyDataSetChanged()
                } catch (t: Throwable) {
                    CrashLog.handled(appContext, t, "unfav toggle")
                }
            }
        }

        if (!recycled) {
            // Touch feedback and the entrance animation are installed once per recycled view.
            ClayMotion.install(v)
            ClayMotion.rowIn(v, position)
        } else {
            v.animate().cancel()
            v.translationY = 0f
            if (!isHeader) v.alpha = if (isSelected) 1f else 0.97f
        }
        // v5.0.0: swipe a song row left for Play next (blue) and Favorite (pink).
        if (!isHeader && songId != null) {
            val id = songId
            MotionEngine.installRowSwipe(v, {
                LibraryRepository.songById(id)?.let { Player.enqueueNext(appContext, it) }
            }, {
                UserData.toggleFavorite(appContext, id)
                notifyDataSetChanged()
            })
        } else {
            v.foreground = null
        }
        return v
    }
}
