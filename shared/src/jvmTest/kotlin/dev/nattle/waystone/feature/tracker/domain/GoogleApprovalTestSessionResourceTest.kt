package dev.nattle.waystone.feature.tracker.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class GoogleApprovalTestSessionResourceTest {
    @Test
    fun bundledApprovalTestPackageLoadsBothMapImages() = runTest {
        val testPackage = loadGoogleApprovalTestPackage()
        try {

            assertEquals(
                setOf("overworld", "dungeon"),
                testPackage.loadedPackage.maps.map { it.name }.toSet(),
            )
            assertEquals(7, testPackage.loadedPackage.locations.size)
            assertEquals(
                setOf("lantern", "keys", "difficulty"),
                testPackage.loadedPackage.items.map { it.id }.toSet(),
            )
            assertEquals(
                listOf(listOf("difficulty")),
                testPackage.loadedPackage.packSettingsLayoutRows,
            )
            assertTrue(testPackage.mapImageAssets.values.all { it.isNotEmpty() })
        } finally {
            testPackage.luaSession?.close()
        }
    }

    @Test
    fun bundledItemsCanBeAcquiredAndRespectQuantityBounds() = runTest {
        assertApprovalItemControls()
    }

    @Test fun bundledSettingUpdatesChecksAndHistory() = runTest { assertApprovalSettingAndChecks() }

    @Test fun bundledProgressResetRestoresDefaults() = runTest { assertApprovalReset() }
}
