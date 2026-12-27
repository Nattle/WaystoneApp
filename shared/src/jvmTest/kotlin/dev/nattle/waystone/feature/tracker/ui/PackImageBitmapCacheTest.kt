package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

class PackImageBitmapCacheTest {
    @Test
    fun pauseClearsEntriesAndRejectsLateWritesUntilResumed() {
        val cache = PackImageBitmapCache(1024)
        val bytes = byteArrayOf(1)
        val bitmap = ImageBitmap(2, 2)
        cache["image", bytes] = bitmap
        assertSame(bitmap, cache["image", bytes])

        cache.pause()
        assertNull(cache["image", bytes])
        cache["image", bytes] = bitmap
        assertNull(cache["image", bytes])

        cache.resume()
        cache["image", bytes] = bitmap
        assertSame(bitmap, cache["image", bytes])
    }
}
