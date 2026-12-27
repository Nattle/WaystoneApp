package dev.nattle.waystone

import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSURL

class IosPackageLoaderTest {
    @Test
    fun selectingVariantReusesCachedArchiveAndChangesMapBytes() =
        withIosPackageFixture { loader, file ->
            val source =
                GameTrackerSource("Boundary game", "fixtures/${file.id.substringAfterLast('/')}")
            val storage = IosPackageStorage()
            val packages = mutableListOf<ImportedTrackerPackage>()
            storage.cacheGithubPackage(source, checkNotNull(file.platformPath), file.displayName)
            try {
                val original =
                    loader.downloadLatestGithubPackage(source).getOrThrow().also(packages::add)
                assertEquals("standard", original.selectedVariantUid)
                assertEquals(
                    "base map bytes",
                    loader.loadMapImage("images/map.bin").getOrThrow().decodeToString(),
                )

                loader.clearLoadedPackage()
                val restored =
                    loader
                        .restorePackage(original.file, original.selectedVariantUid, source)
                        .getOrThrow()
                        .also(packages::add)
                assertEquals(original.file, restored.file)
                assertEquals(source, loader.currentCatalogSource)
                val alternate = loader.selectVariant("alternate").getOrThrow().also(packages::add)
                assertEquals(original.file, alternate.file)
                assertEquals(source, loader.currentCatalogSource)
                assertSame(alternate.loadedPackage, loader.currentLoadedPackage)
                assertEquals("alternate", alternate.selectedVariantUid)
                assertEquals(
                    "alternate map bytes",
                    loader.loadMapImage("images/map.bin").getOrThrow().decodeToString(),
                )
            } finally {
                storage.clearCachedGithubPackage(source)
                packages.forEach { it.luaSession?.close() }
            }
        }

    @Test
    fun restoresNativeLuaPackageWithPreferredVariantAndVariantMapBytes() =
        withIosPackageFixture { loader, file ->
            val stages = mutableListOf<String>()
            loader.onPackageLoadProgress = { stages += it.stage }
            val loaded = loader.restorePackage(file, "alternate").getOrThrow()
            try {
                assertEquals("alternate", loaded.selectedVariantUid)
                assertEquals("Boundary.zip", loaded.file.displayName)
                assertEquals("Boundary game", loaded.loadedPackage.pack.gameName)
                assertEquals(setOf("item"), loaded.loadedPackage.items.single().codes)
                assertSame(loaded.loadedPackage, loader.currentLoadedPackage)
                assertEquals(
                    "alternate map bytes",
                    loader.loadMapImage("images/map.bin").getOrThrow().decodeToString(),
                )
                assertEquals("Preparing tracker package", stages.first())
                assertTrue("Reading package manifest" in stages)
                assertNull(loader.currentCatalogSource)
            } finally {
                loaded.luaSession?.close()
            }
        }

    @Test
    fun unknownVariantFallsBackAndClearingPackageInvalidatesMapReads() =
        withIosPackageFixture { loader, file ->
            val loaded = loader.restorePackage(file, "missing").getOrThrow()
            try {
                assertEquals("standard", loaded.selectedVariantUid)
                assertEquals(
                    "base map bytes",
                    loader.loadMapImage("images/map.bin").getOrThrow().decodeToString(),
                )
                loader.clearLoadedPackage()
                assertNull(loader.currentLoadedPackage)
                assertNull(loader.currentCatalogSource)
                assertTrue(loader.selectVariant("alternate").isFailure)
                assertEquals(
                    "No tracker package is loaded",
                    loader.loadMapImage("images/map.bin").exceptionOrNull()?.message,
                )
            } finally {
                loaded.luaSession?.close()
            }
        }

    @Test
    fun documentImportCopiesIntoAppStorageAndRetainsOriginalDisplayName() =
        withIosPackageFixture { loader, file ->
            val loaded =
                loader
                    .importPackage(NSURL.fileURLWithPath(checkNotNull(file.platformPath)))
                    .getOrThrow()
            try {
                assertTrue(loaded.file.platformPath != file.platformPath)
                assertTrue(checkNotNull(loaded.file.platformPath).contains("/imported-packages/"))
                assertEquals(
                    checkNotNull(file.platformPath).substringAfterLast('/'),
                    loaded.file.displayName,
                )
                assertTrue(
                    FileSystem.SYSTEM.exists(checkNotNull(loaded.file.platformPath).toPath())
                )
                assertEquals(setOf("item"), loaded.loadedPackage.items.single().codes)
            } finally {
                loaded.luaSession?.close()
                FileSystem.SYSTEM.delete(checkNotNull(loaded.file.platformPath).toPath())
            }
        }
}
