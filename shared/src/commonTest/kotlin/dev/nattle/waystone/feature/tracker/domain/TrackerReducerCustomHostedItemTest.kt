package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaHostedItem
import dev.nattle.packsanity.feature.packruntime.data.LuaLocationState
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemLayoutGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrackerReducerCustomHostedItemTest {
    @Test
    fun projectsLuaItemsAlongsideStaticItemsInOrdinaryLayoutRows() {
        val base = fakeImportedPackage()
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        itemLayoutGroups =
                            listOf(
                                TrackerItemLayoutGroup(
                                    title = "Results",
                                    rows = listOf(listOf("dash", "custom", "missing")),
                                )
                            )
                    )
            )
        val state =
            TrackerDomainState(
                loadedPackage = imported,
                luaHostedItems =
                    mapOf("custom" to LuaHostedItem("Result", "icon.png", null, "Evolve", false)),
            )
        val row = TrackerReducer().reduce(state).contentState.itemGroups.single().rows.single()
        assertEquals(listOf("laurels", "custom"), row.map { it.id })
        assertEquals("Evolve", row.last().overlayText)
        assertEquals("icon.png", row.last().imagePath)
    }

    @Test
    fun followsCustomHostedItemCompletionWithoutSyntheticChecks() {
        val base = fakeImportedPackage()
        val location = base.loadedPackage.locations.single()
        val section =
            location.sections
                .single()
                .copy(itemCount = 0, hostedItems = listOf("door"), accessRules = emptyList())
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(sections = listOf(section), accessRules = emptyList())
                            )
                    )
            )
        val state =
            TrackerDomainState(
                loadedPackage = imported,
                selectedMapName = "overworld",
                luaLocationStates = mapOf(section.fullId to LuaLocationState(0, -1, 6)),
            )
        fun marker(active: Boolean) =
            TrackerReducer()
                .reduce(
                    state.copy(
                        luaHostedItems =
                            mapOf(
                                "door" to
                                    LuaHostedItem("Door destination", null, null, null, active)
                            )
                    )
                )
                .contentState
                .markers
                .single()

        assertEquals(TrackerCheckStateViewState.Complete, marker(true).state)
        assertEquals(TrackerCheckStateViewState.Available, marker(false).state)
        assertEquals(TrackerCheckStateViewState.Complete, marker(true).state)
        assertTrue(marker(true).segments.isEmpty())
        assertEquals(
            "Door destination",
            marker(true).hostedItemGroups.single().items.single().label,
        )
    }

    @Test
    fun requiresEveryCustomHostedItemAndRetainsAuthoritativeInventory() {
        val base = fakeImportedPackage()
        val location = base.loadedPackage.locations.single()
        val section =
            location.sections
                .single()
                .copy(
                    itemCount = 0,
                    hostedItems = listOf("door", "exit"),
                    accessRules = emptyList(),
                )
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(sections = listOf(section), accessRules = emptyList())
                            )
                    )
            )
        val state =
            TrackerDomainState(
                loadedPackage = imported,
                selectedMapName = "overworld",
                luaHostedItems =
                    mapOf(
                        "door" to LuaHostedItem("Door", null, null, null, true),
                        "exit" to LuaHostedItem("Exit", null, null, null, false),
                    ),
            )
        assertEquals(
            TrackerCheckStateViewState.Mixed,
            TrackerReducer().reduce(state).contentState.markers.single().state,
        )
        val withReceived = state.copy(receivedItemCounts = mapOf("exit" to 1))
        assertEquals(
            TrackerCheckStateViewState.Complete,
            TrackerReducer().reduce(withReceived).contentState.markers.single().state,
        )
        val withRuntime =
            withReceived.copy(
                loadedPackage = imported.copy(luaSession = LuaPackSession(RecordingPackRuntime()))
            )
        assertEquals(
            TrackerCheckStateViewState.Mixed,
            TrackerReducer().reduce(withRuntime).contentState.markers.single().state,
        )
    }
}
