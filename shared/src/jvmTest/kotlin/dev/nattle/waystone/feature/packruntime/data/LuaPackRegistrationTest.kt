package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveEntry
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class LuaPackRegistrationTest : LuaPackRuntimeTestFixture() {
    @Test
    fun discoversOnlyPathsRegisteredByTheLuaEntrypoint() = runTest {
        val runtime =
            RecordingLuaPackRuntime().apply {
                stringResults["PackSanityRegisteredLoadEvents"] =
                    "items\u001Eitems/items.json\u001F" +
                        "maps\u001Emaps/maps.json\u001F" +
                        "locations\u001Elocations/factory.json\u001F" +
                        "locations\u001Elocations/factory.json\u001F" +
                        "layouts\u001Elayouts/tracker.json"
            }
        val archive = JvmZipPackageArchive(fixture)
        val provisionalPackage = createWaystonePackParser().load(archive).getOrThrow()

        val registrations = LuaPackRuntimeLoader {
            runtime
        }
            .discoverRegistrations(archive, provisionalPackage = provisionalPackage)
            .getOrThrow()

        assertEquals(listOf("items/items.json"), registrations.items)
        assertEquals(listOf("maps/maps.json"), registrations.maps)
        assertEquals(
            listOf("locations/factory.json", "locations/factory.json"),
            registrations.locations,
        )
        assertEquals(listOf("layouts/tracker.json"), registrations.layouts)
        assertTrue(runtime.closed)
        assertTrue(
            runtime.executedChunks
                .first()
                .first
                .contains("function PackSanityRegisteredLoadEvents(_)")
        )
    }

    @Test
    fun leavesParsedItemDefaultsUnderLuaControl() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val archive = JvmZipPackageArchive(packRuntimeFixture)
        val loadedPackage = createWaystonePackParser().load(archive).getOrThrow()

        LuaPackRuntimeLoader { runtime }
            .load(archive, loadedPackage = loadedPackage)
            .getOrThrow()
            .close()

        assertFalse("sun_key" in runtime.providerCounts)
        assertFalse("moon_key" in runtime.providerCounts)
    }

    @Test
    fun discoversSupportFilesRegisteredByAScriptModule() = runTest {
        val files =
            mapOf(
                "manifest.json" to
                    """{"name":"Support items","game_name":"Celeste","package_uid":"support-items"}""",
                "scripts/init.lua" to "require(\"scripts.recent_items\")",
                "scripts/recent_items.lua" to
                    """
                    Tracker:AddItems("lib/recent_items/items.json")
                    Tracker:AddLocations("lib/recent_items/locations.json")
                    Tracker:AddMaps("lib/recent_items/maps.json")
                    Tracker:AddLayouts("lib/recent_items/layout.json")
                    Tracker:AddClasses("lib/recent_items/classes.json")
                    assert(Tracker:FindObjectForCode("recent-item-1"))
                    """
                        .trimIndent(),
                "items/base.json" to """[{"name":"Base","type":"toggle","codes":"base-item"}]""",
                "lib/recent_items/items.json" to
                    """[{"name":"Recent","type":"static","codes":"recent-item-1"}]""",
                "lib/recent_items/locations.json" to "[]",
                "lib/recent_items/maps.json" to "[]",
                "lib/recent_items/layout.json" to "{}",
                "lib/recent_items/classes.json" to "{}",
            )
        val archive =
            object : PackageArchive {
                override val displayName = "support-items.zip"

                override suspend fun listEntries() = files.map { (path, content) ->
                    PackageArchiveEntry(
                        path,
                        isDirectory = false,
                        sizeBytes = content.length.toLong(),
                    )
                }

                override suspend fun readText(path: String, variantUid: String?) = files[path]

                override suspend fun readBytes(path: String, variantUid: String?) =
                    files[path]?.encodeToByteArray()

                override suspend fun exists(path: String, variantUid: String?) = path in files
            }
        val loaded =
            LuaTrackerPackageLoader(
                    createWaystonePackParser(),
                    LuaPackRuntimeLoader { NativeBridgeLuaPackRuntime() },
                )
                .load(archive, "standard")
                .getOrThrow()
        try {
            val registrations = loaded.registrations
            assertEquals(listOf("lib/recent_items/items.json"), registrations.items)
            assertEquals(listOf("lib/recent_items/locations.json"), registrations.locations)
            assertEquals(listOf("lib/recent_items/maps.json"), registrations.maps)
            assertEquals(listOf("lib/recent_items/layout.json"), registrations.layouts)
            assertEquals(listOf("lib/recent_items/classes.json"), registrations.classes)
            assertTrue(loaded.loadedPackage.items.any { "recent-item-1" in it.codes })
            assertEquals(emptyList(), loaded.luaSession.drainCallbackErrors())
        } finally {
            loaded.luaSession.close()
        }
    }

    @Test
    fun keepsSharedCodeProvidersAddressableAndRegistersOnlyLoadedFiles() = runTest {
        assertPopTrackerRegistrationContract { NativeBridgeLuaPackRuntime() }
    }

    @Test
    fun registeredLocationsResolveByAuthoredPathsAndExposeStableSnapshotIds() = runTest {
        val archive =
            ParserTestArchive(
                mapOf(
                    "manifest.json" to """{"package_uid":"lookup"}""",
                    "locations/area.json" to
                        """
                        [{"name":"Main Area","children":[{"name":"Station","sections":[{"name":"Time Piece"}]}]}]
                        """
                            .trimIndent(),
                    "scripts/init.lua" to
                        """
                        assert(Tracker:AddLocations('locations/area.json'))
                        local check = assert(Tracker:FindObjectForCode('@Main Area/Station/Time Piece'))
                        assert(check.FullID == 'Main Area/Station/Time Piece')
                        check.AvailableChestCount = 0
                        assert(Tracker:FindObjectForCode('@Station/Time Piece').AvailableChestCount == 0)
                        """
                            .trimIndent(),
                )
            )
        val loaded =
            LuaTrackerPackageLoader(
                    createWaystonePackParser(),
                    LuaPackRuntimeLoader { NativeBridgeLuaPackRuntime() },
                )
                .load(archive, "standard")
                .getOrThrow()
        try {
            val id =
                loaded.loadedPackage.locations.single().children.single().sections.single().fullId
            assertEquals("main-area/station/time-piece", id)
            assertEquals(
                0,
                loaded.luaSession.locationStates(setOf(id)).getValue(id).availableChestCount,
            )
        } finally {
            loaded.luaSession.close()
        }
    }
}
