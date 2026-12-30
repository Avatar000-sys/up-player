package com.example.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * Shared LRU bitmap cache + off-main-thread downsampling decoder.
 * Eliminates synchronous BitmapFactory.decodeFile() jank in LazyColumn rows across all tabs.
 */
object ThumbnailCache {
    private const val MAX_CACHE_BYTES = 24 * 1024 * 1024 // 24 MB

    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            // RGB_565 ~2 bytes/px, ARGB_8888 ~4 bytes/px — use conservative 4 bytes/px estimate.
            return (value.width * value.height * 4).coerceAtLeast(1)
        }
    }

    fun get(path: String, maxDimPx: Int): ImageBitmap? = cache.get(cacheKey(path, maxDimPx))

    suspend fun load(path: String, maxDimPx: Int = 256): ImageBitmap? {
        val key = cacheKey(path, maxDimPx)
        cache.get(key)?.let { return it }

        val decoded = withContext(Dispatchers.IO) {
            decodeSampled(path, maxDimPx)?.asImageBitmap()
        } ?: return null

        cache.put(key, decoded)
        return decoded
    }

    private fun cacheKey(path: String, maxDimPx: Int): String = "$path@$maxDimPx"

    private fun decodeSampled(path: String, maxDimPx: Int): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return@runCatching null

            var sampleSize = 1
            val longest = max(rawW, rawH)
            while (longest / sampleSize > maxDimPx * 2) {
                sampleSize *= 2
            }

            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(path, options)
        }.getOrNull()
    }
}

/**
 * Returns a cached [ImageBitmap] synchronously on hit (zero flicker during fast scrolling),
 * or loads & downsamples it off the main thread on cache miss.
 */
@Composable
fun rememberCachedBitmap(
    path: String?,
    maxDimPx: Int = 224,
): ImageBitmap? {
    val cached = if (!path.isNullOrBlank()) ThumbnailCache.get(path, maxDimPx) else null
    val loaded by produceState<ImageBitmap?>(
        initialValue = cached,
        key1 = path,
        key2 = maxDimPx,
    ) {
        if (path.isNullOrBlank()) {
            value = null
            return@produceState
        }
        val hit = ThumbnailCache.get(path, maxDimPx)
        if (hit != null) {
            value = hit
            return@produceState
        }
        value = ThumbnailCache.load(path, maxDimPx)
    }
    return cached ?: loaded
}
