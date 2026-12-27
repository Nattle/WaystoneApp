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
import kotlin.test.assertNull
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assume.assumeNotNull

class CelesteArchiveReachabilityTest : TrackerCombinerTestFixture() {
    @Test
    fun vanillaMovementWithoutDashShuffleKeepsForsakenCityHeartInLogicAfterConnecting() =
        runBlocking {
            val path = System.getenv("WAYSTONE_CELESTE_ARCHIVE")
            assumeNotNull(path)
            val runtimes = mutableListOf<NativeBridgeLuaPackRuntime>()
            try {
                val variant = System.getenv("WAYSTONE_CELESTE_VARIANT") ?: "map_tracker"
                val loaded =
                    LuaTrackerPackageLoader(
                            createWaystonePackParser(),
                            LuaPackRuntimeLoader {
                                NativeBridgeLuaPackRuntime().also(runtimes::add)
                            },
                        )
                        .load(JvmZipPackageArchive(File(checkNotNull(path))), variant)
                        .getOrThrow()
                val imported =
                    ImportedTrackerPackage(
                        file = AppFileRef("celeste.zip", "celeste.zip", path),
                        loadedPackage = loaded.loadedPackage,
                        selectedVariantUid = variant,
                        luaSession = loaded.luaSession,
                        luaRegistrations = loaded.registrations,
                        luaPackageResolver = loaded.resolver,
                    )
                val connected =
                    ArchipelagoEvent.Connected(
                        playerNumber = 1,
                        teamNumber = 0,
                        seed = "celeste-reachability",
                        slotData =
                            buildJsonObject {
                                put("logic_difficulty", 1)
                                put("dash_shuffle", 0)
                                put("climb_shuffle", 0)
                                put("split_interactables", 0)
                                put("roomsanity", 1)
                                put("goal_area", "7a")
                                put("madeline_hair_length", 4)
                                put("madeline_no_dash_hair_color", 0x44B7FF)
                                put("madeline_one_dash_hair_color", 0xAC3232)
                                put("madeline_two_dash_hair_color", 0xFF6DEF)
                                put("madeline_feather_hair_color", 0xFFD65C)
                            },
                        missingLocationIds = setOf(0xCA13000L, 0xCA18014L, 0xCA18015L),
                        playerGamesById = mapOf(1 to "Celeste (Open World)"),
                    )
                val routeInventory =
                    listOf(
                        ArchipelagoEvent.ReceivedItemsSync(0, 2),
                        ArchipelagoEvent.ItemReceived(0, 0xCA12018L, "Dash Refills", 1),
                        ArchipelagoEvent.ItemReceived(1, 0xCA12001L, "Traffic Blocks", 1),
                    )
                val steps =
                    listOf(
                        TrackerAction.SelectMap("1_a_1"),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.RoomUpdated(
                                slotData = buildJsonObject { put("dash_shuffle", 1) }
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(2, 0xCA10080L, "Dash", 1)
                        ),
                        TrackerAction.ArchipelagoEventsReceived(routeInventory),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.RoomUpdated(
                                slotData = buildJsonObject { put("dash_shuffle", 0) }
                            )
                        ),
                    )
                val actions =
                    listOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.ArchipelagoEventsReceived(listOf(connected) + routeInventory),
                    ) + steps
                val states = combiner.interact(actions.asFlow()).toList().takeLast(steps.size)
                states.forEach { state ->
                    assertNull(state.visibleError)
                    assertNull(state.packProtection)
                    assertEquals(TrackerConnectionStatus.Connected, state.connectionStatus)
                    assertEquals("1_a_1", state.selectedMapName)
                }
                val initial = states.first()
                assertEquals(setOf(0, 1), initial.receivedItemIndexes)
                assertEquals(1, initial.luaItemCounts["logic_difficulty_vanilla"])
                assertEquals(1, initial.luaItemCounts["dash_shuffle_none"])
                assertEquals(1, initial.luaItemCounts["l_climb"])
                assertEquals(listOf(1, 0, 1, 0, 1), states.map { it.luaItemCounts["u_dash"] })
                val heart = "Forsaken City A - Crystal Heart"
                assertEquals(
                    listOf(1, 0, 1, 0, 1),
                    states.map { it.luaRuleValues["^\$CanAccess|$heart"] },
                    "Vanilla, shuffled, dash received, dash removed by full sync, vanilla",
                )
                val expectedAvailability =
                    listOf(
                        TrackerCheckStateViewState.Available,
                        TrackerCheckStateViewState.Unavailable,
                        TrackerCheckStateViewState.Available,
                        TrackerCheckStateViewState.Unavailable,
                        TrackerCheckStateViewState.Available,
                    )
                val views = states.map { TrackerReducer().reduce(it).contentState }
                assertEquals(
                    expectedAvailability,
                    views.map { view ->
                        view.markers.single { it.label == heart }.segments.single().state
                    },
                )
                val rooms = listOf("Forsaken City A - Room s0", "Forsaken City A - Room s1")
                rooms.forEach { room ->
                    assertEquals(
                        TrackerCheckStateViewState.Available,
                        views.first().markers.single { it.label == room }.segments.single().state,
                    )
                }
            } finally {
                runtimes.forEach { it.close() }
            }
        }
}
