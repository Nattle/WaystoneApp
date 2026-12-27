package dev.nattle.waystone.feature.packageimport.data

import dev.nattle.packsanity.feature.packageimport.data.VariantFileResolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VariantFileResolverTest {
    @Test
    fun resolvesCaseInsensitiveArchiveAssetsLikePopTracker() {
        val resolver = VariantFileResolver(setOf("images/enemies/Column Label.png"))
        assertEquals(
            "images/enemies/Column Label.png",
            resolver.resolve("images/enemies/column label.png", "standard"),
        )
    }

    @Test
    fun prefersCaseInsensitiveVariantAssetOverExactRootAsset() {
        val resolver = VariantFileResolver(setOf("images/icon.png", "compact/images/Icon.png"))
        assertEquals("compact/images/Icon.png", resolver.resolve("images/icon.png", "compact"))
    }

    @Test
    fun exactSpellingWinsWhenArchiveContainsCaseCollisions() {
        val resolver = VariantFileResolver(setOf("images/Icon.png", "images/icon.png"))
        assertEquals("images/icon.png", resolver.resolve("images/icon.png", "standard"))
        assertEquals("images/Icon.png", resolver.resolve("images/Icon.png", "standard"))
    }

    @Test
    fun prefersVariantFileOverRootFile() {
        val resolver =
            VariantFileResolver(setOf("layouts/tracker.json", "var_minimal/layouts/tracker.json"))

        assertEquals(
            "var_minimal/layouts/tracker.json",
            resolver.resolve("layouts/tracker.json", "var_minimal"),
        )
    }

    @Test
    fun fallsBackToRootFile() {
        val resolver = VariantFileResolver(setOf("layouts/tracker.json"))

        assertEquals("layouts/tracker.json", resolver.resolve("layouts/tracker.json", "standard"))
    }

    @Test
    fun resolvesPopTrackerArchiveRootPaths() {
        val resolver = VariantFileResolver(setOf("images/maps/world.jpg"))

        assertEquals(
            "images/maps/world.jpg",
            resolver.resolve("/images/maps/world.jpg", "standard"),
        )
    }

    @Test
    fun stillRejectsUnsafeRootPaths() {
        val resolver = VariantFileResolver(setOf("manifest.json", "server/share/file"))

        assertNull(resolver.resolve("/../manifest.json", "standard"))
        assertNull(resolver.resolve("//server/share/file", "standard"))
    }
}
