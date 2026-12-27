package dev.nattle.waystone.feature.tracker.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RuntimeContentAvailabilityTest {
    private val emptyOffline =
        RuntimeContentAvailability(
            hasMaps = false,
            hasItems = false,
            hasChecks = false,
            hasEntrances = false,
            hasTracker = true,
            hasTextClient = false,
        )

    @Test
    fun availableSelectionIsPreservedEvenWhenMapsAreTheDefault() {
        val available = emptyOffline.copy(hasMaps = true, hasChecks = true, hasEntrances = true)
        assertEquals(RuntimeDestination.Map, available.defaultDestination)
        for (selected in
            listOf(
                RuntimeDestination.Checks,
                RuntimeDestination.Entrances,
                RuntimeDestination.Settings,
            )) {
            assertEquals(
                selected,
                available.resolveDestination(selected, isUniversalTrackerLoading = false),
            )
        }
    }

    @Test
    fun missingSelectedPanelsFallBackToEntrancesWhenThatIsTheOnlyContent() {
        val available = emptyOffline.copy(hasEntrances = true)
        for (selected in
            listOf(
                RuntimeDestination.Map,
                RuntimeDestination.Items,
                RuntimeDestination.Checks,
                RuntimeDestination.TextClient,
            )) {
            assertEquals(
                RuntimeDestination.Entrances,
                available.resolveDestination(selected, isUniversalTrackerLoading = false),
            )
        }
    }

    @Test
    fun disabledTrackerFallsBackFromItemsToTheTextClient() {
        val available = emptyOffline.copy(hasItems = true, hasTracker = false, hasTextClient = true)
        assertEquals(
            RuntimeDestination.TextClient,
            available.resolveDestination(
                RuntimeDestination.Items,
                isUniversalTrackerLoading = false,
            ),
        )
        assertTrue(available.hasTrackerContent)
    }

    @Test
    fun universalTrackerLoadingKeepsTheMapSurfaceAheadOfSelectedPanels() {
        val available = emptyOffline.copy(hasChecks = true, hasTextClient = true)
        for (selected in
            listOf(
                RuntimeDestination.Settings,
                RuntimeDestination.Checks,
                RuntimeDestination.TextClient,
            )) {
            assertEquals(
                RuntimeDestination.Map,
                available.resolveDestination(selected, isUniversalTrackerLoading = true),
            )
        }
    }

    @Test
    fun emptyOfflineRuntimeFallsBackToSettingsAndTextAloneIsNotTrackerContent() {
        assertFalse(emptyOffline.hasTrackerContent)
        assertEquals(
            RuntimeDestination.Settings,
            emptyOffline.resolveDestination(
                RuntimeDestination.Map,
                isUniversalTrackerLoading = false,
            ),
        )
        val textOnly = emptyOffline.copy(hasTextClient = true)
        assertFalse(textOnly.hasTrackerContent)
        assertEquals(RuntimeDestination.TextClient, textOnly.defaultDestination)
    }
}
