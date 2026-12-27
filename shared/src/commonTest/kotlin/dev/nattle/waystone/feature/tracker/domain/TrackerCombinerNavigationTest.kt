package dev.nattle.waystone.feature.tracker.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class TrackerCombinerNavigationTest : TrackerCombinerTestFixture() {
    @Test
    fun storesSelectedMap() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage(includeSecondMap = true)),
                        TrackerAction.SelectMap("frogs_domain"),
                    )
                )
                .toList()

        assertEquals("frogs_domain", states.last().selectedMapName)
        assertTrue("Map selected" in states.last().connectionLog)
    }

    @Test
    fun backReturnsToPreviouslySelectedMap() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage(includeSecondMap = true)),
                        TrackerAction.SelectMap("frogs_domain"),
                        TrackerAction.NavigateBack,
                    )
                )
                .toList()

        assertEquals("overworld", states.last().selectedMapName)
        assertTrue(states.last().mapBackStack.isEmpty())
        assertTrue("Map back selected" in states.last().connectionLog)
    }

    @Test
    fun backWithEmptyHistoryLeavesMapUnchanged() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage(includeSecondMap = true)),
                        TrackerAction.NavigateBack,
                    )
                )
                .toList()

        assertEquals("overworld", states.last().selectedMapName)
        assertTrue(states.last().mapBackStack.isEmpty())
    }

    @Test
    fun repeatedBackUnwindsMapSelectionHistory() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(
                            fakeImportedPackage(includeSecondMap = true, includeThirdMap = true)
                        ),
                        TrackerAction.SelectMap("frogs_domain"),
                        TrackerAction.SelectMap("east_forest"),
                        TrackerAction.NavigateBack,
                        TrackerAction.NavigateBack,
                    )
                )
                .toList()

        assertEquals("overworld", states.last().selectedMapName)
        assertTrue(states.last().mapBackStack.isEmpty())
    }

    @Test
    fun ignoresUnknownSelectedMapWithDiagnosticLog() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage(includeSecondMap = true)),
                        TrackerAction.SelectMap("other"),
                    )
                )
                .toList()

        assertEquals("overworld", states.last().selectedMapName)
        assertTrue("Map selection ignored" in states.last().connectionLog)
    }

    @Test
    fun navigatesStagesForwardAndBackward() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage(includeSecondMap = true)),
                        TrackerAction.SelectNextMap,
                        TrackerAction.SelectPreviousMap,
                    )
                )
                .toList()
                .filterNot { it.isPackageLoading }

        assertEquals("overworld", states[1].selectedMapName)
        assertEquals("frogs_domain", states[2].selectedMapName)
        assertEquals("overworld", states.last().selectedMapName)
    }

    @Test
    fun storesSelectedMarkerAndClearsItWhenMapChanges() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.SelectMarker("secret"),
                        TrackerAction.SelectMap("overworld"),
                    )
                )
                .toList()
                .filterNot { it.isPackageLoading }

        assertEquals("secret", states[2].selectedMarkerId)
        assertNull(states.last().selectedMarkerId)
    }

    @Test
    fun selectingTheSameMarkerAgainDismissesIt() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.SelectMarker("secret"),
                        TrackerAction.SelectMarker("secret"),
                    )
                )
                .toList()
                .filterNot { it.isPackageLoading }

        assertEquals("secret", states[2].selectedMarkerId)
        assertNull(states.last().selectedMarkerId)
    }
}
