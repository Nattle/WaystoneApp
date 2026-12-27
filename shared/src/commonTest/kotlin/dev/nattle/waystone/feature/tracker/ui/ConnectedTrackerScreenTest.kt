package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.ui.UiText
import dev.nattle.waystone.feature.tracker.domain.TrackerContentViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGroupViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import kotlin.test.Test
import kotlin.test.assertEquals

class ConnectedTrackerScreenTest {
    @Test
    fun staleOfflineRuntimeFlagCannotOpenAnApworld() {
        assertEquals(
            false,
            shouldShowRuntimeScreen(
                runtimeSessionStarted = true,
                importedPackageName = "replacement.apworld",
                trackerMode = TrackerMode.UniversalTracker,
                runtimeStartedOffline = true,
            ),
        )
        assertEquals(
            true,
            shouldShowRuntimeScreen(
                runtimeSessionStarted = true,
                importedPackageName = "replacement.apworld",
                trackerMode = TrackerMode.UniversalTracker,
                runtimeStartedOffline = false,
            ),
        )
    }

    @Test
    fun emptyItemGroupsDoNotExposeTheItemsDestination() {
        assertEquals(
            false,
            hasDisplayableItems(
                TrackerContentViewState(
                    itemRows = listOf(listOf(itemViewState())),
                    itemGroups = emptyList(),
                )
            ),
        )
    }

    @Test
    fun nonEmptyItemGroupExposesTheItemsDestination() {
        assertEquals(
            true,
            hasDisplayableItems(
                TrackerContentViewState(
                    itemGroups =
                        listOf(
                            TrackerItemGroupViewState(
                                title = null,
                                rows = listOf(listOf(itemViewState())),
                            )
                        )
                )
            ),
        )
    }

    @Test
    fun mapIsDefaultDestinationWhenPackHasMaps() {
        assertEquals(RuntimeDestination.Map, defaultRuntimeDestination(hasMaps = true))
    }

    @Test
    fun itemsAreDefaultDestinationWhenPackHasNoMaps() {
        assertEquals(RuntimeDestination.Items, defaultRuntimeDestination(hasMaps = false))
    }

    @Test
    fun checksAreTheFallbackDestinationWhenTheyAreTheOnlyTrackerContent() {
        assertEquals(
            RuntimeDestination.Checks,
            defaultRuntimeDestination(
                hasMaps = false,
                hasItems = false,
                hasTracker = true,
                hasTextClient = false,
                hasChecks = true,
            ),
        )
    }

    @Test
    fun entrancesRemainAvailableWithoutMapsItemsOrChecks() {
        assertEquals(
            RuntimeDestination.Entrances,
            defaultRuntimeDestination(
                hasMaps = false,
                hasItems = false,
                hasChecks = false,
                hasEntrances = true,
                hasTextClient = false,
            ),
        )
        assertEquals(
            false,
            shouldShowUniversalTrackerLoading(
                trackerMode = TrackerMode.UniversalTracker,
                isConnected = true,
                hasMaps = false,
                hasItems = false,
                hasDiagnostic = false,
                hasEntrances = true,
            ),
        )
    }

    @Test
    fun textClientIsDefaultDestinationWhenPackHasNeitherMapsNorItems() {
        assertEquals(
            RuntimeDestination.TextClient,
            defaultRuntimeDestination(hasMaps = false, hasItems = false),
        )
    }

    @Test
    fun textClientIsDefaultDestinationWhenTrackingIsDisabled() {
        assertEquals(
            RuntimeDestination.TextClient,
            defaultRuntimeDestination(hasMaps = false, hasTracker = false),
        )
    }

    @Test
    fun offlineRuntimeDefaultsToSettingsWhenThereIsNoTrackerContent() {
        assertEquals(
            RuntimeDestination.Settings,
            defaultRuntimeDestination(
                hasMaps = false,
                hasItems = false,
                hasTracker = false,
                hasTextClient = false,
            ),
        )
    }

    @Test
    fun runtimeRemainsVisibleAfterAStartedSessionDisconnects() {
        assertEquals(
            true,
            shouldShowRuntimeScreen(
                runtimeSessionStarted = true,
                importedPackageName = "TUNIC",
            ),
        )
    }

    @Test
    fun importingAPackageDoesNotSkipTheInitialConnectionScreen() {
        assertEquals(
            false,
            shouldShowRuntimeScreen(
                runtimeSessionStarted = false,
                importedPackageName = "TUNIC",
            ),
        )
    }

    @Test
    fun textClientOnlyModeCanStartWithoutAPackage() {
        assertEquals(
            true,
            shouldShowRuntimeScreen(
                runtimeSessionStarted = true,
                importedPackageName = null,
                trackerMode = TrackerMode.TextClientOnly,
            ),
        )
    }

    @Test
    fun offlineRuntimeSuppressesReconnect() {
        assertEquals(
            false,
            shouldShowRuntimeReconnect(isConnected = false, allowReconnect = false),
        )
        assertEquals(
            true,
            shouldShowRuntimeReconnect(isConnected = false, allowReconnect = true),
        )
    }

    @Test
    fun textClientInputIsHiddenWhenRuntimeReconnectIsVisible() {
        assertEquals(
            false,
            shouldShowRuntimeTextClientInput(isConnected = false, allowReconnect = true),
        )
        assertEquals(
            true,
            shouldShowRuntimeTextClientInput(isConnected = true, allowReconnect = true),
        )
        assertEquals(
            true,
            shouldShowRuntimeTextClientInput(isConnected = false, allowReconnect = false),
        )
    }

    @Test
    fun textClientIsHiddenOnlyForSessionsStartedOffline() {
        assertEquals(false, shouldShowRuntimeTextClient(runtimeStartedOffline = true))
        assertEquals(true, shouldShowRuntimeTextClient(runtimeStartedOffline = false))
    }

    @Test
    fun universalTrackerLoadingStopsWhenInitializationReportsADiagnostic() {
        assertEquals(
            true,
            shouldShowUniversalTrackerLoading(
                trackerMode = TrackerMode.UniversalTracker,
                isConnected = true,
                hasMaps = false,
                hasItems = false,
                hasDiagnostic = false,
            ),
        )
        assertEquals(
            false,
            shouldShowUniversalTrackerLoading(
                trackerMode = TrackerMode.UniversalTracker,
                isConnected = true,
                hasMaps = false,
                hasItems = false,
                hasDiagnostic = true,
            ),
        )
    }

    @Test
    fun runtimeNavigationPullHandleFadesFurtherWhenMinimized() {
        assertEquals(0.66f, RuntimeNavigationExpandedPullHandleAlpha)
        assertEquals(0.33f, RuntimeNavigationMinimizedPullHandleAlpha)
    }

    @Test
    fun onlyTheMapDestinationCanMinimizeRuntimeNavigation() {
        assertEquals(true, canMinimizeRuntimeNavigation(RuntimeDestination.Map))
        assertEquals(false, canMinimizeRuntimeNavigation(RuntimeDestination.Items))
        assertEquals(false, canMinimizeRuntimeNavigation(RuntimeDestination.TextClient))
        assertEquals(false, canMinimizeRuntimeNavigation(RuntimeDestination.Settings))
    }

    @Test
    fun nonMapDestinationsReserveOnlyTheNavigationBarHeight() {
        assertEquals(96.dp, runtimeNavigationHeight(RuntimeDestination.Map))
        assertEquals(72.dp, runtimeNavigationHeight(RuntimeDestination.TextClient))
    }

    @Test
    fun narrowNavigationKeepsOnlyTheSelectedLabelVisible() {
        assertEquals(
            true,
            shouldUseCompactRuntimeNavigationLabels(RuntimeDestination.Map, 360.dp),
        )
        assertEquals(
            false,
            shouldUseCompactRuntimeNavigationLabels(RuntimeDestination.Checks, 360.dp),
        )
        assertEquals(
            false,
            shouldUseCompactRuntimeNavigationLabels(RuntimeDestination.Map, 500.dp),
        )
        assertEquals(
            true,
            shouldUseCompactRuntimeNavigationLabels(
                RuntimeDestination.Checks,
                480.dp,
                hasEntrances = true,
            ),
        )
        assertEquals(
            false,
            shouldUseCompactRuntimeNavigationLabels(
                RuntimeDestination.Checks,
                560.dp,
                hasEntrances = true,
            ),
        )
        assertEquals(true, shouldShowRuntimeNavigationLabel(selected = true, compactLabels = true))
        assertEquals(
            false,
            shouldShowRuntimeNavigationLabel(selected = false, compactLabels = true),
        )
        assertEquals(
            true,
            shouldShowRuntimeNavigationLabel(selected = false, compactLabels = false),
        )
        assertEquals(1.8f, runtimeNavigationButtonWeight(selected = true, compactLabels = true))
        assertEquals(1f, runtimeNavigationButtonWeight(selected = false, compactLabels = true))
    }

    private fun itemViewState() =
        TrackerItemViewState(
            id = "item",
            label = "Item",
            status = UiText.Raw("Not acquired"),
            imagePath = null,
            imageBytes = null,
            isActive = false,
            applyDisabledImageFilter = true,
        )
}
