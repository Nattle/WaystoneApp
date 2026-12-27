package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import dev.nattle.waystone.core.logging.createPlatformLogger
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/** Shares decoded pack images across map, item, and settings destinations. */
internal class PackImageBitmapCache(private val maxBytes: Long) {
    private val entries = LinkedHashMap<String, CacheEntry>()
    private var usedBytes = 0L
    private var acceptingEntries = true

    fun resume() {
        acceptingEntries = true
    }

    fun pause() {
        acceptingEntries = false
        entries.clear()
        usedBytes = 0L
        packImageLogger.debug("Cleared decoded pack image cache while tracker is hidden")
    }

    operator fun get(path: String, bytes: ByteArray): ImageBitmap? {
        val entry = entries.remove(path) ?: return null
        if (entry.sourceBytes !== bytes) {
            usedBytes -= entry.byteSize
            return null
        }
        entries[path] = entry
        return entry.bitmap
    }

    operator fun set(path: String, bytes: ByteArray, bitmap: ImageBitmap) {
        if (!acceptingEntries) return
        entries.remove(path)?.let { usedBytes -= it.byteSize }
        val byteSize = bitmap.estimatedByteSize() + bytes.size
        if (byteSize > maxBytes) return
        entries[path] = CacheEntry(bytes, bitmap, byteSize)
        usedBytes += byteSize
        while (usedBytes > maxBytes && entries.isNotEmpty()) {
            val eldest = entries.entries.iterator().next()
            usedBytes -= eldest.value.byteSize
            entries.remove(eldest.key)
        }
    }

    private data class CacheEntry(
        val sourceBytes: ByteArray,
        val bitmap: ImageBitmap,
        val byteSize: Long,
    )
}

internal val LocalPackImageBitmapCache = staticCompositionLocalOf {
    PackImageBitmapCache(PACK_IMAGE_BITMAP_CACHE_BYTES)
}

private val packImageLogger = createPlatformLogger()

internal suspend fun decodePackImage(path: String, bytes: ByteArray): ImageBitmap? {
    val startedAt = TimeSource.Monotonic.markNow()
    val image =
        withContext(Dispatchers.Default) {
            runCatching { bytes.decodeToImageBitmap() }.getOrNull()
        }
    val elapsedMs = startedAt.elapsedNow().inWholeMilliseconds
    if (elapsedMs >= SLOW_IMAGE_DECODE_LOG_THRESHOLD_MS) {
        packImageLogger.debug(
            "Pack image decoded in ${elapsedMs}ms: $path (${bytes.size} bytes, " +
                "${image?.width ?: 0}x${image?.height ?: 0})"
        )
    }
    return image
}

@androidx.compose.runtime.Composable
internal fun rememberPackImageBitmap(path: String?, bytes: ByteArray?): ImageBitmap? {
    val cache = LocalPackImageBitmapCache.current
    val image by
        produceState<ImageBitmap?>(null, path, bytes) {
            if (path == null || bytes == null) {
                value = null
                return@produceState
            }
            cache[path, bytes]?.let {
                value = it
                return@produceState
            }
            val decoded = decodePackImage(path, bytes)
            if (decoded != null) cache[path, bytes] = decoded
            value = decoded
        }
    return image
}

@androidx.compose.runtime.Composable
internal fun rememberPackImageBitmaps(assets: Map<String, ByteArray>): Map<String, ImageBitmap> {
    val cache = LocalPackImageBitmapCache.current
    val images by
        produceState<Map<String, ImageBitmap>>(emptyMap(), assets) {
            val cached =
                assets
                    .mapNotNull { (path, bytes) -> cache[path, bytes]?.let { path to it } }
                    .toMap()
            val pending = assets.filterKeys { it !in cached }
            val decoded = pending.mapNotNull { (path, bytes) ->
                decodePackImage(path, bytes)?.let { path to it }
            }
            decoded.forEach { (path, bitmap) -> cache[path, assets.getValue(path)] = bitmap }
            value = cached + decoded
        }
    return images
}

private fun ImageBitmap.estimatedByteSize(): Long = width.toLong() * height.toLong() * 4L

private const val PACK_IMAGE_BITMAP_CACHE_BYTES = 48L * 1024L * 1024L
private const val SLOW_IMAGE_DECODE_LOG_THRESHOLD_MS = 50L
