package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerEntrance
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerLocation
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerState
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerWorldPackage
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.universaltracker.domain.universalTrackerImportedPackage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EntranceReducerTest {
    @Test
    fun maplessApworldHidesUndiscoveredDestinationUntilReveal() {
        val imported =
            universalTrackerImportedPackage(
                AppFileRef("world", "world.apworld", "/world.apworld"),
                UniversalTrackerWorldPackage("world", "/world.apworld", "world"),
            )
        val state =
            UniversalTrackerState(
                game = "Example",
                slot = 1,
                slotName = "Player",
                locations =
                    listOf(
                        UniversalTrackerLocation(10, "Open chest", "Grove", false, true),
                        UniversalTrackerLocation(11, "Locked chest", "Grove", false, false),
                    ),
                inventory = emptyList(),
                regions = emptyList(),
                entrances =
                    listOf(
                        UniversalTrackerEntrance("Grove", "Grove", "Crypt", false, true),
                        UniversalTrackerEntrance("Tower", "Tower", "Hall", true, false),
                    ),
            )
        val base = TrackerDomainState(loadedPackage = imported, universalTrackerState = state)

        val hidden = TrackerReducer().reduce(base).contentState.entrances
        assertNull(hidden.links.first().destinationRegion)
        assertEquals(TrackerEntrancePairing.Hidden, hidden.links.first().pairing)
        assertEquals("Hall", hidden.links.last().destinationRegion)
        assertEquals(TrackerEntrancePairing.Known, hidden.links.last().pairing)
        assertEquals(TrackerEntranceAccess.Reachable, hidden.links.first().access)
        assertEquals(TrackerEntranceAccess.Blocked, hidden.links.last().access)
        val checks = TrackerReducer().reduce(base).contentState.checks
        assertEquals(2, checks.totalCheckCount)
        assertEquals(
            TrackerCheckStateViewState.Available,
            checks.mapGroups.single().checks.first().state,
        )
        assertEquals(
            TrackerCheckStateViewState.Unavailable,
            checks.mapGroups.single().checks.last().state,
        )

        val revealed =
            TrackerReducer()
                .reduce(base.copy(revealEntranceDestinations = true))
                .contentState
                .entrances
        assertEquals("Crypt", revealed.links.first().destinationRegion)
    }

    @Test
    fun apworldPreservesDirectedPairingsAndMissingExternalMapNotice() {
        val imported =
            universalTrackerImportedPackage(
                AppFileRef("world", "world.apworld", "/world.apworld"),
                UniversalTrackerWorldPackage("world", "/world.apworld", "world"),
            )
        val state =
            UniversalTrackerState(
                game = "Example",
                slot = 1,
                slotName = "Player",
                locations = emptyList(),
                inventory = emptyList(),
                regions = emptyList(),
                entrances =
                    listOf(
                        UniversalTrackerEntrance("North", "North", "South", true, null, "coupled"),
                        UniversalTrackerEntrance("South", "South", "North", true, null, "coupled"),
                        UniversalTrackerEntrance("Cave", "Cave", "Tower", false, null, "one_way"),
                    ),
                externalMapPackMissing = true,
            )

        val content =
            TrackerReducer()
                .reduce(TrackerDomainState(loadedPackage = imported, universalTrackerState = state))
                .contentState

        assertEquals(true, content.externalMapPackMissing)
        assertEquals("South", content.entrances.links[0].destinationEntranceId)
        assertEquals(TrackerEntranceDirection.Coupled, content.entrances.links[0].direction)
        assertEquals("North", content.entrances.links[1].destinationEntranceId)
        assertEquals(TrackerEntranceDirection.Coupled, content.entrances.links[1].direction)
        assertNull(content.entrances.links[2].destinationEntranceId)
        assertNull(content.entrances.links[2].destinationLabel)
        assertEquals(TrackerEntranceDirection.OneWay, content.entrances.links[2].direction)
    }
}
