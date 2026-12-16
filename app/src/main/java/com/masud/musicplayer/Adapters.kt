package com.masud.musicplayer

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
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
    val playlistId: String? = null
)

fun songRow(song: Song, contextIds: List<Long>): Row = Row(
    key = "s:${song.id}",
    title = song.title,
    subtitle = "${song.artist} • ${song.album}",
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

    override fun getCount(): Int = rows.size

    override fun getItem(position: Int): Row = rows[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val recycled = convertView != null
        val v = convertView ?: inflater.inflate(R.layout.item_row, parent, false)
        val row = rows[position]
        val isHeader = row.key.startsWith("h:")

        val title = v.findViewById<TextView>(R.id.row_title)
        title.text = row.title
        title.setTypeface(null, if (isHeader) Typeface.BOLD else Typeface.NORMAL)
        // Section headers are accent text on a transparent strip, not a clay card.
        title.isSelected = isHeader
        if (isHeader) {
            title.textSize = 17f
            v.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            v.elevation = 0f
        }

        val subtitle = v.findViewById<TextView>(R.id.row_subtitle)
        subtitle.text = row.subtitle
        subtitle.visibility = if (row.subtitle.isEmpty()) View.GONE else View.VISIBLE

        v.findViewById<TextView>(R.id.row_trailing).text = row.trailing

        val art = v.findViewById<ImageView>(R.id.row_art)
        art.visibility = if (isHeader) View.GONE else View.VISIBLE
        if (isHeader) Artwork.clear(art) else Artwork.load(appContext, row.art, art)

        val songId = row.songId
        val isSelected = songId != null && selected.contains(songId)
        v.isSelected = isSelected
        if (!isHeader) {
            val p0 = ThemeManager.palette(appContext)
            v.background = ThemeManager.clayPanelDrawable(appContext)
            v.alpha = if (isSelected) 1f else 0.97f
            v.elevation = p0.elevation * (if (isSelected) 0.55f else 0.28f) * appContext.resources.displayMetrics.density
        }
        // Recycled rows follow the user's text size and accent rules.
        ThemeManager.styleText(v)

        // Unfav (block from autoplay) toggle on every song row.
        val unfavBtn = v.findViewById<ImageButton>(R.id.row_unfav)
        val palette = ThemeManager.palette(appContext)
        if (isHeader || songId == null) {
            unfavBtn.visibility = View.GONE
            unfavBtn.setOnClickListener(null)
        } else {
            unfavBtn.visibility = View.VISIBLE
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
            v.alpha = 0.94f
            v.translationY = 0f
        }
        return v
    }
}
