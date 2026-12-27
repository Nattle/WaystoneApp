package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TrackerCombinerLuaItemStateTest : TrackerCombinerTestFixture() {
    @Test
    fun refreshesLuaHostedEventItemsAfterDataStorageUpdates() = runTest {
        val runtime = RecordingPackRuntime().apply { providerBackedCodes += "EVENT_BEAT_BROCK" }
        val base = fakeImportedPackage()
        val eventItem =
            TrackerItem(
                id = "EVENT_BEAT_BROCK",
                displayName = "Beat Brock (Event)",
                codes = setOf("EVENT_BEAT_BROCK"),
                imagePath = null,
                kind = TrackerItemKind.Toggle,
                maxQuantity = null,
                initiallyActive = false,
            )
        val eventLocation =
            base.loadedPackage.locations
                .single()
                .copy(
                    name = "Pewter City",
                    sections =
                        listOf(
                            base.loadedPackage.locations
                                .single()
                                .sections
                                .single()
                                .copy(
                                    name = "Beat Brock (Event)",
                                    itemCount = 0,
                                    hostedItems = listOf("EVENT_BEAT_BROCK"),
                                )
                        ),
                )
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        items = base.loadedPackage.items + eventItem,
                        locations = listOf(eventLocation),
                    ),
                luaSession = LuaPackSession(runtime),
            )

        val states =
            combiner
                .interact(
                    flow {
                        emit(TrackerAction.PackageImported(imported))
                        emit(
                            TrackerAction.ArchipelagoEventReceived(
                                ArchipelagoEvent.Connected(
                                    playerNumber = 1,
                                    teamNumber = 0,
                                    seed = "Seed",
                                    slotData = JsonObject(emptyMap()),
                                )
                            )
                        )
                        // The Lua callback would set this after receiving the Get response.
                        runtime.providerCounts["EVENT_BEAT_BROCK"] = 1
                        emit(
                            TrackerAction.ArchipelagoEventReceived(
                                ArchipelagoEvent.Retrieved(
                                    "pokemon_rb_events_0_1",
                                    JsonPrimitive(1),
                                )
                            )
                        )
                    }
                )
                .toList()

        assertEquals(1, states.last().luaItemCounts["EVENT_BEAT_BROCK"])
        assertEquals(
            TrackerCheckStateViewState.Complete,
            TrackerReducer().reduce(states.last()).contentState.markers.single().state,
        )
    }

    @Test
    fun snapshotsLuaItemsActivatedFromNestedSlotData() = runTest {
        val runtime =
            RecordingPackRuntime().apply {
                integerResults["PackSanityProviderCountForRule" to "starting_recipe"] = 1
            }
        val base = fakeImportedPackage()
        val startingRecipe =
            TrackerItem(
                id = "starting_recipe",
                displayName = "Starting Recipe",
                codes = setOf("starting_recipe"),
                imagePath = null,
                kind = TrackerItemKind.Toggle,
                maxQuantity = null,
                initiallyActive = false,
            )
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        items = base.loadedPackage.items + startingRecipe,
                        itemLayoutRows = listOf(listOf("starting_recipe")),
                    ),
                luaSession = LuaPackSession(runtime),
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
                                seed = "Seed",
                                slotData =
                                    buildJsonObject {
                                        put(
                                            "Data",
                                            buildJsonObject {
                                                put(
                                                    "Options",
                                                    buildJsonObject {
                                                        put(
                                                            "StartingRecipies",
                                                            JsonArray(listOf(JsonPrimitive(42))),
                                                        )
                                                    },
                                                )
                                            },
                                        )
                                    },
                            )
                        ),
                    )
                )
                .toList()

        val state = states.last()
        assertEquals(1, state.luaItemCounts["starting_recipe"])
        val item =
            TrackerReducer()
                .reduce(state)
                .contentState
                .itemGroups
                .flatMap { group -> group.rows.flatten() }
                .single { it.id == "starting_recipe" }
        assertTrue(item.isActive)
    }
}
