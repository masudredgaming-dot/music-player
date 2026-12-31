package com.masud.musicplayer

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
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
import android.view.LayoutInflater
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

    /**
     * v7.2.0 render-time translation: re-checks the view tree on every layout pass, so a label
     * set after the theme apply is translated too. Installed once per root; no-op when the
     * text is already correct.
     */
    fun mount(root: View) {
        if (root.getTag(R.id.tag_localizer) != null) return
        root.setTag(R.id.tag_localizer, true)
        try {
            root.viewTreeObserver.addOnGlobalLayoutListener {
                try {
                    walk(root, Lang.isBangla(root.context))
                } catch (_: Throwable) {
                    // harmless: translation polish only
                }
            }
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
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
    private val cache = LruCache<String, Bitmap>(10)
    /** Per-track bloom colour: track key to colour, cached so the bitmap is built once. */
    private val trackColors = LruCache<String, Int>(48)
    private val pool = Executors.newFixedThreadPool(1)
    private val main = Handler(Looper.getMainLooper())

    /** Bloom bitmap for one colour, cached by colour key so each track keeps its own entry. */
    fun drawableFor(trackKey: String, color: Int, lowPower: Boolean): Drawable {
        val key = BloomColorMath.cacheKey(trackKey, color)
        var bm = cache.get(key)
        if (bm == null) {
            val size = BloomMath.bitmapSize(256)
            bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bm)
            val r = size / 2f
            val shader = RadialGradient(
                r, r, r,
                intArrayOf(
                    ThemeManager.withAlpha(color, 0.58f),
                    ThemeManager.withAlpha(ThemeManager.shiftHue(color, 42f), 0.30f),
                    ThemeManager.withAlpha(color, 0f)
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

    /** Theme accent fallback bloom (used when there is no cover yet). */
    fun drawable(ctx: Context, accent: Int, lowPower: Boolean): Drawable =
        drawableFor("accent", accent, lowPower)

    /**
     * v7.2.0 per-track bloom: shows the cached cover colour at once, or the accent fallback
     * while the cover bitmap is sampled once on a worker thread. The finished colour is cached
     * per track. No allocation happens in draw; the bitmap is small and static.
     */
    fun forTrack(view: View, artKey: String?, fallback: Int, lowPower: Boolean) {
        val tk = BloomColorMath.trackKey(artKey)
        val tag = tk + ":" + fallback + ":" + (if (lowPower) "1" else "0")
        if (view.getTag(R.id.tag_bloom) == tag) return
        view.setTag(R.id.tag_bloom, tag)
        val known = trackColors.get(tk)
        val color = BloomColorMath.colorFor(known, fallback)
        view.background = drawableFor(tk, color, lowPower)
        if (known != null || artKey.isNullOrBlank()) return
        val app = view.context.applicationContext
        pool.execute {
            var found: Int? = null
            try {
                val bm = Artwork.decode(app, Uri.parse(artKey), 32)
                if (bm != null && bm.width > 0 && bm.height > 0) {
                    val w = minOf(bm.width, 16)
                    val h = minOf(bm.height, 16)
                    val small = Bitmap.createScaledBitmap(bm, w, h, false)
                    val px = IntArray(w * h)
                    small.getPixels(px, 0, w, 0, 0, w, h)
                    if (small !== bm) small.recycle()
                    val c = BloomColorMath.dominant(px, 0)
                    if (c != 0) found = c
                }
            } catch (_: Throwable) {
                // harmless: fallback colour stays
            }
            main.post {
                val chosen = found
                trackColors.put(tk, chosen ?: fallback)
                if (chosen != null && view.getTag(R.id.tag_bloom) == tag) {
                    view.background = drawableFor(tk, chosen, lowPower)
                }
            }
        }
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

/**
 * v7.2.0 one glass dialog builder for the old AlertDialog call sites. It keeps the same
 * builder calls, translates title, message, buttons and item labels for the current
 * language, and re-applies the localizer when the dialog shows.
 */
class GlassDialog {
    class Builder(private val ctx: Context) {
        private val inner = AlertDialog.Builder(ctx)
        private var title: String? = null
        private var message: String? = null
        private var posText: String? = null
        private var posListener: DialogInterface.OnClickListener? = null
        private var negText: String? = null
        private var negListener: DialogInterface.OnClickListener? = null
        private var neuText: String? = null
        private var neuListener: DialogInterface.OnClickListener? = null
        private var items: Array<out CharSequence>? = null
        private var itemsListener: DialogInterface.OnClickListener? = null
        private var single: Array<out CharSequence>? = null
        private var singleChecked: Int = 0
        private var singleListener: DialogInterface.OnClickListener? = null
        private var view: View? = null
        private var cancelable: Boolean = true
        private var iconRes: Int = 0

        fun setTitle(t: CharSequence?): Builder { title = t?.toString(); return this }
        fun setTitle(resId: Int): Builder { title = ctx.getString(resId); return this }
        fun setMessage(m: CharSequence?): Builder { message = m?.toString(); return this }
        fun setMessage(resId: Int): Builder { message = ctx.getString(resId); return this }
        fun setView(v: View): Builder { view = v; return this }
        fun setView(resId: Int): Builder { view = LayoutInflater.from(ctx).inflate(resId, null); return this }
        fun setCancelable(flag: Boolean): Builder { cancelable = flag; return this }
        fun setIcon(resId: Int): Builder { iconRes = resId; return this }
        fun setPositiveButton(t: CharSequence?, l: DialogInterface.OnClickListener?): Builder { posText = t?.toString(); posListener = l; return this }
        fun setPositiveButton(resId: Int, l: DialogInterface.OnClickListener?): Builder { posText = ctx.getString(resId); posListener = l; return this }
        fun setNegativeButton(t: CharSequence?, l: DialogInterface.OnClickListener?): Builder { negText = t?.toString(); negListener = l; return this }
        fun setNegativeButton(resId: Int, l: DialogInterface.OnClickListener?): Builder { negText = ctx.getString(resId); negListener = l; return this }
        fun setNeutralButton(t: CharSequence?, l: DialogInterface.OnClickListener?): Builder { neuText = t?.toString(); neuListener = l; return this }
        fun setNeutralButton(resId: Int, l: DialogInterface.OnClickListener?): Builder { neuText = ctx.getString(resId); neuListener = l; return this }
        fun setItems(list: Array<out CharSequence>?, l: DialogInterface.OnClickListener?): Builder { items = list; itemsListener = l; return this }
        fun setSingleChoiceItems(list: Array<out CharSequence>?, checked: Int, l: DialogInterface.OnClickListener?): Builder {
            single = list; singleChecked = checked; singleListener = l; return this
        }

        fun create(): AlertDialog {
            try {
                val bangla = Lang.isBangla(ctx)
                val spec = GlassDialogSpec.resolve(
                    title ?: "", message ?: "", posText ?: "", negText ?: "", neuText ?: "", bangla
                )
                if (title != null) inner.setTitle(spec.title)
                if (message != null) inner.setMessage(spec.message)
                view?.let { inner.setView(it) }
                if (iconRes != 0) inner.setIcon(iconRes)
                if (posText != null || posListener != null) {
                    inner.setPositiveButton(spec.positive.ifBlank { GlassDialogSpec.defaultPositive(bangla) }, posListener)
                }
                if (negText != null || negListener != null) inner.setNegativeButton(spec.negative, negListener)
                if (neuText != null || neuListener != null) inner.setNeutralButton(spec.neutral, neuListener)
                items?.let { list ->
                    inner.setItems(list.map { LegacyBn.tr(it.toString(), bangla) }.toTypedArray(), itemsListener)
                }
                single?.let { list ->
                    inner.setSingleChoiceItems(list.map { LegacyBn.tr(it.toString(), bangla) }.toTypedArray(), singleChecked, singleListener)
                }
                inner.setCancelable(cancelable)
            } catch (_: Throwable) {
                // harmless: fall through to the plain dialog
            }
            return styled(inner.create())
        }

        fun show(): AlertDialog = create().also { it.show() }
    }

    companion object {
        /** Re-applies translations (and the glass window lookup) every time the dialog shows. */
        fun styled(dialog: AlertDialog): AlertDialog {
            try {
                dialog.setOnShowListener { d ->
                    try {
                        val decor = (d as? android.app.Dialog)?.window?.decorView
                        if (decor != null) Localizer.apply(decor)
                    } catch (_: Throwable) {
                        // harmless: optional call, failure is safe to ignore
                    }
                }
            } catch (_: Throwable) {
                // harmless: optional call, failure is safe to ignore
            }
            return dialog
        }
    }
}
