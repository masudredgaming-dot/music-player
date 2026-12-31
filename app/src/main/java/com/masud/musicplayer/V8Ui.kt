package com.masud.musicplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.EditText
import android.widget.TextView
import java.util.concurrent.Executors

/**
 * v7.1.0 bilingual glue: applies the LegacyBn English to Bangla table to a view tree (old
 * XML labels and code strings), keeps the English original in a keyed tag so switching the
 * language back restores it, and translates snack/toast text on the way out.
 */
object Localizer {
    fun apply(root: View) {
        val bangla = Lang.isBangla(root.context)
        walk(root, bangla)
    }

    private fun walk(v: View, bangla: Boolean) {
        if (v is TextView) {
            val cur = v.text?.toString() ?: ""
            if (cur.isNotEmpty()) {
                val stored = v.getTag(R.id.tag_text_en) as? String
                val en = if (stored != null && (cur == stored || cur == LegacyBn.tr(stored, true))) stored else cur
                if (stored == null || en != stored) v.setTag(R.id.tag_text_en, en)
                val out = LegacyBn.tr(en, bangla)
                if (cur != out) v.text = out
            }
            if (v is EditText) {
                val hint = v.hint?.toString() ?: ""
                if (hint.isNotEmpty()) {
                    val stored = v.getTag(R.id.tag_hint_en) as? String
                    val en = if (stored != null && (hint == stored || hint == LegacyBn.tr(stored, true))) stored else hint
                    if (stored == null || en != stored) v.setTag(R.id.tag_hint_en, en)
                    val out = LegacyBn.tr(en, bangla)
                    if (hint != out) v.hint = out
                }
            }
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) walk(v.getChildAt(i), bangla)
        }
    }

    /** Text helper for code-built labels (snacks, toasts, dialogs on the new screens). */
    fun text(context: Context?, text: String): String {
        if (context == null || !Lang.isBangla(context)) return text
        return LegacyBn.tr(text, true)
    }
}

/**
 * Cached 2 to 4 tile playlist cover. Tiles are drawn from the song artworks (decoded once on a
 * single background thread and kept in this small cache) with the layout from CollageUiMath.
 */
class CollageDrawable(private val ids: List<Long>, private val accent: Int) : Drawable() {
    private val bitmaps = arrayOfNulls<Bitmap>(CollageUiMath.MAX)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dst = RectF()
    private val src = Rect()
    private val round = RectF()
    private val clip = Path()
    private val slots = CollageUiMath.slots(CollageMath.pick(ids).size)
    private val colors = IntArray(slots.size) { i ->
        when (i) {
            0 -> accent
            1 -> ThemeManager.shiftHue(accent, 38f)
            2 -> ThemeManager.shiftHue(accent, -46f, 0.85f)
            else -> ThemeManager.shiftHue(accent, 82f, 0.90f)
        }
    }

    fun setBitmaps(list: List<Bitmap?>) {
        for (i in 0 until CollageUiMath.MAX) bitmaps[i] = list.getOrNull(i)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        val radius = w * 0.20f
        round.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        clip.reset()
        clip.addRoundRect(round, radius, radius, Path.Direction.CW)
        val gap = (w * 0.03f).coerceAtLeast(1f)
        canvas.save()
        canvas.clipPath(clip)
        slots.forEachIndexed { i, s ->
            dst.set(
                b.left + s[0] * w + gap / 2f, b.top + s[1] * h + gap / 2f,
                b.left + s[2] * w - gap / 2f, b.top + s[3] * h - gap / 2f
            )
            if (dst.width() <= 0f || dst.height() <= 0f) return@forEachIndexed
            canvas.save()
            canvas.clipRect(dst)
            val bm = bitmaps.getOrNull(i)
            if (bm != null && bm.width > 0 && bm.height > 0) {
                // Center crop the cover into the tile without allocating.
                val bw = bm.width.toFloat()
                val bh = bm.height.toFloat()
                val scale = maxOf(dst.width() / bw, dst.height() / bh)
                val sw = dst.width() / scale
                val sh = dst.height() / scale
                val sx = (bw - sw) / 2f
                val sy = (bh - sh) / 2f
                src.set(sx.toInt(), sy.toInt(), (sx + sw).toInt(), (sy + sh).toInt())
                canvas.drawBitmap(bm, src, dst, bitmapPaint)
            } else {
                fillPaint.color = ThemeManager.blend(colors[i], Color.BLACK, 0.35f)
                canvas.drawRect(dst, fillPaint)
                fillPaint.color = ThemeManager.withAlpha(colors[i], 0.55f)
                canvas.drawRect(dst.left, dst.top, dst.right, dst.top + dst.height() * 0.45f, fillPaint)
            }
            canvas.restore()
        }
        canvas.restore()
        linePaint.strokeWidth = maxOf(1f, w * 0.02f)
        linePaint.color = ThemeManager.withAlpha(accent, 0.45f)
        canvas.drawRoundRect(round, radius, radius, linePaint)
    }

    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    override fun setAlpha(alpha: Int) { bitmapPaint.alpha = alpha; fillPaint.alpha = alpha; linePaint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { bitmapPaint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getIntrinsicWidth(): Int = 96
    @Deprecated("Deprecated in Java")
    override fun getIntrinsicHeight(): Int = 96
    override fun isStateful(): Boolean = false
}

object CollageStore {
    private val cache = LruCache<String, CollageDrawable>(20)
    private val pool = Executors.newFixedThreadPool(1)
    private val main = Handler(Looper.getMainLooper())

    /** Drawable for a playlist with 2 or more songs; null when the default icon should stay. */
    fun drawable(ctx: Context, ids: List<Long>): Drawable? {
        val picked = CollageMath.pick(ids)
        if (picked.size < 2) return null
        val key = CollageUiMath.cacheKey(ids)
        cache.get(key)?.let { return it }
        val accent = ThemeManager.palette(ctx).accent
        val d = CollageDrawable(picked, accent)
        cache.put(key, d)
        // Artwork URIs are read on the main thread, bitmaps decoded on the single worker.
        val uris: List<Uri?> = picked.map { id -> LibraryRepository.songById(id)?.artworkUri }
        val app = ctx.applicationContext
        pool.execute {
            val bms = uris.map { uri -> try { Artwork.decode(app, uri, 128) } catch (_: Throwable) { null } }
            main.post {
                d.setBitmaps(bms)
                d.invalidateSelf()
            }
        }
        return d
    }

    fun clear() {
        cache.evictAll()
    }
}

/** Static cached colour bloom behind cover art: one small bitmap per accent, never per frame. */
class BloomDrawable(private val bitmap: Bitmap, private val alpha: Int) : Drawable() {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val src = Rect(0, 0, bitmap.width, bitmap.height)
    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        paint.alpha = alpha
        canvas.drawBitmap(bitmap, src, bounds, paint)
    }
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    override fun setAlpha(a: Int) { paint.alpha = (alpha * a / 255) }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
}

object AuroraBloom {
    private val cache = LruCache<String, Bitmap>(6)

    fun drawable(ctx: Context, accent: Int, lowPower: Boolean): Drawable {
        val key = "b:" + Integer.toHexString(accent)
        var bm = cache.get(key)
        if (bm == null) {
            val size = BloomMath.bitmapSize(256)
            bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bm)
            val r = size / 2f
            val shader = RadialGradient(
                r, r, r,
                intArrayOf(
                    ThemeManager.withAlpha(accent, 0.58f),
                    ThemeManager.withAlpha(ThemeManager.shiftHue(accent, 42f), 0.30f),
                    ThemeManager.withAlpha(accent, 0f)
                ),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            p.shader = shader
            c.drawCircle(r, r, r, p)
            cache.put(key, bm)
        }
        return BloomDrawable(bm ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), BloomMath.alpha(lowPower))
    }
}

/** Aurora Glass chrome helpers: glass tab bar, collapsing titles and the bloom hook. */
object AuroraUi {
    private val main = Handler(Looper.getMainLooper())

    /** Translucent glass bottom bar: accent-tinted gradient, hairline rim and a top sheen. */
    fun glassTabBar(ctx: Context): Drawable {
        val p = ThemeManager.palette(ctx)
        val d = ctx.resources.displayMetrics.density
        val low = UserData.lowPower(ctx)
        val alpha = TabBarMath.barAlpha(p.dark, low)
        val r = (p.radiusDp + 4f) * d
        val body = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                ThemeManager.withAlpha(ThemeManager.blend(p.raisedTop, p.accent, 0.12f), alpha),
                ThemeManager.withAlpha(ThemeManager.blend(p.cardBottom, p.accent3, 0.10f), alpha)
            )
        ).apply {
            cornerRadius = r
            setStroke(maxOf(1, (1.2f * d).toInt()), ThemeManager.withAlpha(ThemeManager.blend(p.accent2, p.highlight, 0.4f), TabBarMath.hairlineAlpha(p.dark)))
        }
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(ThemeManager.withAlpha(Color.WHITE, if (p.dark) 0.10f else 0.22f), ThemeManager.withAlpha(Color.WHITE, 0f))
        ).apply { cornerRadius = r }
        val ld = LayerDrawable(arrayOf(body, sheen))
        ld.setLayerInset(1, 0, 0, 0, 0)
        return ld
    }

    /** Same collapsing title for a ScrollView (Settings), API 23+, minSdk 24. */
    fun attachCollapsingTitle(scroll: android.widget.ScrollView, title: TextView, expandedSp: Float = 26f, collapsedSp: Float = 18f, distanceDp: Float = 96f) {
        val density = title.resources.displayMetrics.density
        val distance = (distanceDp * density).toInt().coerceAtLeast(1)
        val baseAlpha = title.alpha
        scroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            try {
                val low = UserData.effectsOff(title.context)
                val prog = if (low) 0f else CollapseMath.progress(scrollY, distance)
                title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, CollapseMath.titleSize(expandedSp, collapsedSp, prog))
                title.alpha = baseAlpha * CollapseMath.titleAlpha(prog)
            } catch (_: Throwable) {
                // harmless: header polish only
            }
        }
    }

    /**
     * Collapsing title: text size and alpha follow scroll progress (CollapseMath). No per-frame
     * allocation; stays static when Low power is on or animations are off.
     */
    fun attachCollapsingTitle(scroll: AbsListView, title: TextView, expandedSp: Float = 26f, collapsedSp: Float = 18f, distanceDp: Float = 96f) {
        val density = title.resources.displayMetrics.density
        val distance = (distanceDp * density).toInt().coerceAtLeast(1)
        val baseAlpha = title.alpha
        scroll.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView?, scrollState: Int) {}
            override fun onScroll(view: AbsListView?, firstVisibleItem: Int, visibleItemCount: Int, totalItemCount: Int) {
                try {
                    val top = if (view != null && view.childCount > 0) view.getChildAt(0)?.top ?: 0 else 0
                    val y = (-top).coerceAtLeast(0)
                    val low = UserData.effectsOff(title.context)
                    val prog = if (low) 0f else CollapseMath.progress(y, distance)
                    val sp = CollapseMath.titleSize(expandedSp, collapsedSp, prog)
                    title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
                    title.alpha = baseAlpha * CollapseMath.titleAlpha(prog)
                } catch (_: Throwable) {
                    // harmless: header polish only
                }
            }
        })
    }
}
