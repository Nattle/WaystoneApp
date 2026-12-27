package dev.nattle.waystone.feature.tracker.domain

import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class IosGoogleApprovalRuntimeTest {
    @Test
    fun bundledItemsCanBeAcquiredAndRespectQuantityBounds() = runTest {
        assertApprovalItemControls()
    }

    @Test fun bundledSettingUpdatesChecksAndHistory() = runTest { assertApprovalSettingAndChecks() }

    @Test fun bundledProgressResetRestoresDefaults() = runTest { assertApprovalReset() }
}
