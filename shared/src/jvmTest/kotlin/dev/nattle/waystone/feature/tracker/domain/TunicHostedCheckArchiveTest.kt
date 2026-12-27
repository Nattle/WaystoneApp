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
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assume.assumeNotNull

class TunicHostedCheckArchiveTest : TrackerCombinerTestFixture() {
    @Test
    fun scavengerQueenRequiresTheHostedFlagAndTheOpenCheck() = runBlocking {
        val path = System.getenv("WAYSTONE_TUNIC_ARCHIVE")
        assumeNotNull(path)
        val runtimes = mutableListOf<NativeBridgeLuaPackRuntime>()
        try {
            val loaded =
                LuaTrackerPackageLoader(
                        createWaystonePackParser(),
                        LuaPackRuntimeLoader { NativeBridgeLuaPackRuntime().also(runtimes::add) },
                    )
                    .load(JvmZipPackageArchive(File(checkNotNull(path))), "standard")
                    .getOrThrow()
            val boss =
                loaded.loadedPackage.locations.flattenLocationTree().single {
                    it.name == "Lower - Hexagon Blue"
                }
            val section = boss.sections.single { it.name == "Scavenger Queen" }
            assertEquals(listOf("scavboss"), section.hostedItems)
            assertEquals(1, section.itemCount)
            val locationId = section.mappedLocationIds.single()
            assertEquals(509342635L, locationId)
            val imported =
                ImportedTrackerPackage(
                    file = AppFileRef("tunic.zip", "tunic.zip", path),
                    loadedPackage = loaded.loadedPackage,
                    selectedVariantUid = "standard",
                    luaSession = loaded.luaSession,
                    luaRegistrations = loaded.registrations,
                    luaPackageResolver = loaded.resolver,
                )
            val states =
                combiner
                    .interact(
                        flowOf(
                            TrackerAction.PackageImported(imported),
                            TrackerAction.ArchipelagoEventReceived(
                                ArchipelagoEvent.Connected(
                                    playerNumber = 1,
                                    teamNumber = 0,
                                    seed = "hosted-check",
                                    slotData =
                                        buildJsonObject {
                                            put("ability_shuffling", 0)
                                            put("start_with_sword", 0)
                                            put("hexagon_quest", 0)
                                            put("ice_grappling", 0)
                                            put("ladder_storage", 0)
                                            put("entrance_rando", 0)
                                            put("shuffle_enemy_drops", 0)
                                        },
                                )
                            ),
                            TrackerAction.SelectMap("fullmap"),
                            TrackerAction.ArchipelagoEventReceived(
                                ArchipelagoEvent.SetReply(
                                    "Slot:1:Defeated Boss Scavenger",
                                    JsonPrimitive(true),
                                    null,
                                )
                            ),
                            TrackerAction.ArchipelagoEventReceived(
                                ArchipelagoEvent.LocationChecked(locationId, "Scavenger Queen")
                            ),
                            TrackerAction.ArchipelagoEventReceived(
                                ArchipelagoEvent.SetReply(
                                    "Slot:1:Defeated Boss Scavenger",
                                    JsonPrimitive(false),
                                    JsonPrimitive(true),
                                )
                            ),
                        )
                    )
                    .toList()
                    .takeLast(3)
            states.forEach {
                assertNull(it.visibleError)
                assertNull(it.packProtection)
            }
            assertEquals(listOf(1, 1, 0), states.map { it.luaItemCounts["scavboss"] })
            assertEquals(
                listOf(1, 0, 0),
                states.map {
                    it.luaLocationStates[section.fullId]?.availableChestCount
                },
            )
            val views = states.map { TrackerReducer().reduce(it).contentState }
            val markerStates = views.map { view ->
                view.markers
                    .single { it.id == boss.id }
                    .segments
                    .single { it.id == section.fullId }
                    .state
            }
            assertNotEquals(TrackerCheckStateViewState.Complete, markerStates.first())
            assertEquals(TrackerCheckStateViewState.Complete, markerStates[1])
            assertNotEquals(TrackerCheckStateViewState.Complete, markerStates.last())
            assertEquals(
                markerStates,
                views.map { view ->
                    view.checks.mapGroups
                        .flatMap { it.checks }
                        .filter { it.id == section.fullId }
                        .map { it.state }
                        .toSet()
                        .single()
                },
            )
        } finally {
            runtimes.forEach { it.close() }
        }
    }
}
