package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveEntry
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class LuaPackRuntimeLoaderTest : LuaPackRuntimeTestFixture() {
    @Test
    fun registersPackModulesAndExecutesTheEntrypoint() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val archive = JvmZipPackageArchive(fixture)
        val loadedPackage = createWaystonePackParser().load(archive).getOrThrow()

        val session = LuaPackRuntimeLoader {
            runtime
        }
            .load(archive, loadedPackage = loadedPackage)
            .getOrThrow()

        assertEquals("@packsanity/poptracker_host.lua", runtime.executedChunks.first().second)
        assertEquals(
            1,
            runtime.executedChunks.count { it.second == "@packsanity/poptracker_host.lua" },
        )
        assertTrue(runtime.executedChunks.any { it.second == "@scripts/init.lua" })
        assertEquals("@packsanity/initial_frame.lua", runtime.executedChunks.last().second)
        assertFalse("logic_difficulty_standard" in runtime.providerCounts)
        assertFalse("show_map" in runtime.providerCounts)
        assertFalse("dash" in runtime.providerCounts)
        val initIndex = runtime.executedChunks.indexOfFirst { it.second == "@scripts/init.lua" }
        val setup = runtime.executedChunks.take(initIndex).map { it.first }
        assertTrue(setup.any { it.contains("scripts/logic/generate_access.lua") })
        assertTrue(setup.any { it.contains("scripts/imports/locations_import.lua") })
        assertTrue(
            runtime.executedChunks.any { (source, chunk) ->
                chunk == "@packsanity/pack_objects.lua" && source.contains("images/dash.png")
            }
        )
        session.close()
        assertTrue(runtime.closed)
    }

    @Test
    fun registersPackFilesForSandboxedLuaIo() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val archive = JvmZipPackageArchive(fixture)
        val loadedPackage = createWaystonePackParser().load(archive).getOrThrow()

        LuaPackRuntimeLoader { runtime }
            .load(archive, loadedPackage = loadedPackage)
            .getOrThrow()
            .close()

        assertTrue(
            runtime.executedChunks.any { (source, chunk) ->
                chunk == "@packsanity/pack_file.lua" &&
                    source.contains("PackSanityRegisterPackFile(\"manifest.json\"")
            }
        )
    }

    @Test
    fun appliesProcessingSettingsBeforeThePackEntrypoint() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val archive =
            object : PackageArchive {
                override val displayName = "settings.zip"

                override suspend fun listEntries() =
                    listOf(
                        PackageArchiveEntry(
                            "scripts/init.lua",
                            isDirectory = false,
                            sizeBytes = 11,
                        ),
                        PackageArchiveEntry("settings.json", isDirectory = false, sizeBytes = 37),
                    )

                override suspend fun readText(path: String, variantUid: String?) =
                    when (path) {
                        "scripts/init.lua" -> "return true"
                        "settings.json" -> "{\"allow_deferred_logic_update\":true}"
                        else -> null
                    }

                override suspend fun readBytes(path: String, variantUid: String?) =
                    readText(path, variantUid)?.encodeToByteArray()

                override suspend fun exists(path: String, variantUid: String?) =
                    readText(path, variantUid) != null
            }

        LuaPackRuntimeLoader { runtime }.load(archive).getOrThrow().close()

        assertTrue(
            runtime.executedChunks.any { (source, chunk) ->
                chunk == "@packsanity/tracker_settings.lua" &&
                    source == "Tracker.AllowDeferredLogicUpdate=true"
            }
        )
    }

    @Test
    fun doesNotCopyHostRenderedAssetsIntoTheBoundedLuaHeap() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val archive =
            object : PackageArchive {
                override val displayName = "asset-heavy.zip"

                override suspend fun listEntries() =
                    listOf(
                        PackageArchiveEntry("scripts/init.lua", isDirectory = false, sizeBytes = 8),
                        PackageArchiveEntry("settings.json", isDirectory = false, sizeBytes = 2),
                        PackageArchiveEntry(
                            "images/maps/large-map.png",
                            isDirectory = false,
                            sizeBytes = 200L * 1024L * 1024L,
                        ),
                        PackageArchiveEntry(
                            "data/oversized.json",
                            isDirectory = false,
                            sizeBytes = 21L * 1024L * 1024L,
                        ),
                    )

                override suspend fun readText(path: String, variantUid: String?) =
                    when (path) {
                        "scripts/init.lua" -> "return true"
                        "settings.json" -> "{}"
                        else -> null
                    }

                override suspend fun readBytes(path: String, variantUid: String?) =
                    readText(path, variantUid)?.encodeToByteArray()

                override suspend fun exists(path: String, variantUid: String?) =
                    readText(path, variantUid) != null ||
                        path == "images/maps/large-map.png" ||
                        path == "data/oversized.json"
            }

        LuaPackRuntimeLoader { runtime }.load(archive).getOrThrow().close()

        val registeredFiles =
            runtime.executedChunks
                .filter { (_, chunk) -> chunk == "@packsanity/pack_file.lua" }
                .map { (source, _) -> source }
        assertTrue(
            registeredFiles.any { it.contains("PackSanityRegisterPackFile(\"settings.json\"") }
        )
        assertFalse(registeredFiles.any { it.contains("large-map.png") })
        assertFalse(registeredFiles.any { it.contains("oversized.json") })
    }

    @Test
    fun setsTheRequestedPackVariantBeforeExecutingInit() = runTest {
        val runtime = RecordingLuaPackRuntime()

        LuaPackRuntimeLoader { runtime }
            .load(JvmZipPackageArchive(fixture), activeVariantUid = "map_tracker")
            .getOrThrow()
            .close()

        assertTrue(
            runtime.executedChunks.any { (source, chunk) ->
                chunk == "@packsanity/active_variant.lua" && source.contains("map_tracker")
            }
        )
    }
}
