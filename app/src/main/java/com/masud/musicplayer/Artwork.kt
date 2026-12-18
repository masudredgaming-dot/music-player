package com.masud.musicplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.util.concurrent.Executors

/**
 * Album art loader.
 *
 *  - decoding happens on two background threads, never on the UI thread;
 *  - bitmaps are sampled to 256 px and decoded as RGB_565 (about half the memory of ARGB_8888);
 *  - the memory cache is sized from the app heap and is cleared by the LRU itself;
 *  - a recycled row that already shows the same cover is not decoded again.
 */
object Artwork {

    private const val TARGET_PX = 256

    private val cache = object : LruCache<String, Bitmap>(
        // ~1/12 of the heap, expressed in KB, matches sizeOf() below.
        (Runtime.getRuntime().maxMemory() / 1024 / 12).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private val pool = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    fun load(context: Context, uri: Uri?, view: ImageView) {
        if (uri == null) {
            view.setTag(R.id.tag_artwork_key, null)
            view.setImageResource(R.drawable.ic_music)
            return
        }
        val key = uri.toString()
        // Same cover already requested for this view: nothing to do (keeps scrolling cheap).
        if (key == view.getTag(R.id.tag_artwork_key)) return
        view.setTag(R.id.tag_artwork_key, key)

        val hit = cache.get(key)
        if (hit != null) {
            view.setImageBitmap(hit)
            return
        }
        // v2.4: soft shimmer while the cover loads from storage.
        view.setImageDrawable(ShimmerDrawable.create(view.context))
        val app = context.applicationContext
        pool.execute {
            val bitmap = decodeInternal(app, uri, TARGET_PX)
            if (bitmap != null) cache.put(key, bitmap)
            main.post {
                if (view.getTag(R.id.tag_artwork_key) == key && bitmap != null) {
                    view.setImageBitmap(bitmap)
                }
            }
        }
    }

    /** Drops a queued request so a recycled row never shows the previous cover. */
    fun clear(view: ImageView) {
        view.setTag(R.id.tag_artwork_key, null)
        view.setImageResource(R.drawable.ic_music)
    }

    /** Decodes a sampled bitmap on the calling thread; call it from a background worker. */
    fun decode(context: Context, uri: Uri?, targetPx: Int = TARGET_PX): Bitmap? {
        if (uri == null) return null
        return try {
            decodeInternal(context.applicationContext, uri, targetPx)
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeInternal(context: Context, uri: Uri, targetPx: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetPx) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (e: Exception) {
        null
    } catch (oom: OutOfMemoryError) {
        cache.evictAll()
        null
    }
}
