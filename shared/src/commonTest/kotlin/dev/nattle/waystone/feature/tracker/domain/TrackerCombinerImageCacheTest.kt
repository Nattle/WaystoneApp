package dev.nattle.waystone.feature.tracker.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class TrackerCombinerImageCacheTest : TrackerCombinerTestFixture() {
    @Test
    fun cachesLoadedMapImages() = runTest {
        val bytes = byteArrayOf(7, 8, 9)
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(
                            fakeImportedPackage(mapImageAssets = emptyMap())
                        ),
                        TrackerAction.MapImageLoaded("maps/overworld.png", bytes),
                    )
                )
                .toList()

        assertEquals(bytes, states.last().loadedPackage?.mapImageAssets?.get("maps/overworld.png"))
        assertNull(states.last().visibleError)
    }

    @Test
    fun cachesPlayerMarkerImagesSeparatelyFromMapBackgrounds() = runTest {
        val mapBytes = byteArrayOf(7, 8, 9)
        val markerBytes = byteArrayOf(1, 2, 3)
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.MapImageLoaded("maps/overworld.png", mapBytes),
                        TrackerAction.MapOverlayImageLoaded("icons/player.png", markerBytes),
                    )
                )
                .toList()

        assertEquals(
            mapBytes,
            states.last().loadedPackage?.mapImageAssets?.get("maps/overworld.png"),
        )
        assertEquals(
            markerBytes,
            states.last().loadedPackage?.mapOverlayImageAssets?.get("icons/player.png"),
        )
    }

    @Test
    fun cachesLoadedItemImages() = runTest {
        val bytes = byteArrayOf(4, 5, 6)
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.ItemImageLoaded("images/dash.png", bytes),
                    )
                )
                .toList()

        assertEquals(bytes, states.last().loadedPackage?.itemImageAssets?.get("images/dash.png"))
    }

    @Test
    fun cachesBatchedItemImagesInOneStateUpdate() = runTest {
        val dash = byteArrayOf(4, 5, 6)
        val climb = byteArrayOf(7, 8, 9)
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.ItemImagesLoaded(
                            mapOf("images/dash.png" to dash, "images/climb.png" to climb)
                        ),
                    )
                )
                .toList()
                .filterNot { it.isPackageLoading }

        assertEquals(3, states.size)
        assertEquals(dash, states.last().loadedPackage?.itemImageAssets?.get("images/dash.png"))
        assertEquals(climb, states.last().loadedPackage?.itemImageAssets?.get("images/climb.png"))
    }

    @Test
    fun capsLoadedMapImageCache() = runTest {
        val imageBytes = ByteArray(8 * 1024 * 1024)
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(
                            fakeImportedPackage(mapImageAssets = emptyMap())
                        ),
                        TrackerAction.MapImageLoaded("maps/one.png", imageBytes),
                        TrackerAction.MapImageLoaded("maps/two.png", imageBytes),
                        TrackerAction.MapImageLoaded("maps/three.png", imageBytes),
                        TrackerAction.MapImageLoaded("maps/four.png", imageBytes),
                    )
                )
                .toList()

        val cachedPaths = states.last().loadedPackage?.mapImageAssets?.keys.orEmpty()
        assertEquals(2, cachedPaths.size)
        assertTrue("maps/one.png" !in cachedPaths)
        assertTrue("maps/two.png" !in cachedPaths)
        assertTrue("maps/three.png" in cachedPaths)
        assertTrue("maps/four.png" in cachedPaths)
    }
}
