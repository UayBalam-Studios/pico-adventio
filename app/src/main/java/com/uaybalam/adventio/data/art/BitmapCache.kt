package com.uaybalam.adventio.data.art

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.uaybalam.adventio.config.ArtConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Decoded asset images, art and clip thumbnails (§6.10). Each is decoded off Main with `inSampleSize`, so it is no
 * larger than the size it is drawn at needs, and the last [ArtConfig.CACHE_ENTRIES] stay in memory.
 */
class BitmapCache(private val assets: AssetManager) {
    private val cache = LruCache<String, ImageBitmap>(ArtConfig.CACHE_ENTRIES)

    /** Each file's size in pixels, read once from its header. */
    private val sizes = ConcurrentHashMap<String, Pair<Int, Int>>()

    /** The image at [path] for a [widthPx] × [heightPx] area (0 = unknown), or null when it can't be read. */
    suspend fun load(path: String, widthPx: Int, heightPx: Int): ImageBitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val (width, height) = sizes.getOrPut(path) { bounds(path) }
                val sample = ArtSampling.inSampleSize(width, height, widthPx, heightPx)
                val key = "$path@$sample"
                cache.get(key) ?: assets.open(path).use { stream ->
                    BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = sample })
                }?.asImageBitmap()?.also { cache.put(key, it) }
            }.getOrNull()
        }

    private fun bounds(path: String): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        assets.open(path).use { BitmapFactory.decodeStream(it, null, options) }
        return options.outWidth to options.outHeight
    }
}
