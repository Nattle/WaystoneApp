package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.packruntime.data.NativeBridgeLuaPackRuntime
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assume.assumeNotNull

class DarkSoulsArchiveNavigationTest : TrackerCombinerTestFixture() {
    @Test
    fun retrievedDlcMapSelectsSanctuaryInBothMapVariants() = runBlocking {
        val path = System.getenv("WAYSTONE_DARK_SOULS_ARCHIVE")
        assumeNotNull(path)
        for (variant in listOf("a_standard", "b_vertical")) {
            val runtimes = mutableListOf<NativeBridgeLuaPackRuntime>()
            try {
                val loaded =
                    LuaTrackerPackageLoader(
                            createWaystonePackParser(),
                            LuaPackRuntimeLoader {
                                NativeBridgeLuaPackRuntime().also { runtimes += it }
                            },
                        )
                        .load(JvmZipPackageArchive(File(checkNotNull(path))), variant)
                        .getOrThrow()
                val imported =
                    ImportedTrackerPackage(
                        file = AppFileRef("dsr.zip", "dsr.zip", path),
                        loadedPackage = loaded.loadedPackage,
                        selectedVariantUid = variant,
                        luaSession = loaded.luaSession,
                        luaRegistrations = loaded.registrations,
                        luaPackageResolver = loaded.resolver,
                    )
                val actions =
                    listOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                1,
                                0,
                                "offline-test",
                                JsonObject(mapOf("options" to JsonObject(emptyMap()))),
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Retrieved(
                                "DSR_current_map_0_1",
                                JsonPrimitive(30),
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Retrieved(
                                "DSR_current_map_0_1",
                                JsonPrimitive(31),
                            )
                        ),
                    )
                val states = combiner.interact(actions.asFlow()).toList()
                assertEquals(
                    true,
                    states.any { it.selectedMapName == "Oolacile Sanctuary" },
                    variant,
                )
                val state = states.last()
                assertEquals("Royal Wood", state.selectedMapName, variant)
                val view = TrackerReducer().reduce(state).contentState
                assertEquals("Royal Wood", view.selectedMapName, variant)
            } finally {
                runtimes.forEach { it.close() }
            }
        }
    }
}
