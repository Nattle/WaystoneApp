package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.runtime.mutableStateOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class PackProtectionNavigationTest {
    @Test
    fun acknowledgementClearsRuntimeAndPendingRestore() {
        val navigation =
            TrackerScreenNavigation(
                mutableStateOf(true),
                mutableStateOf(true),
                mutableStateOf(TrackerSetupDestination.Connection.name),
                mutableStateOf(TrackerSetupDestination.Tracker.name),
                mutableStateOf("slot"),
                mutableStateOf(4),
                mutableStateOf("pack"),
                mutableStateOf(true),
            )
        navigation.returnToSavedSlotsAfterProtection()
        navigation.returnToSavedSlotsAfterProtection()
        assertEquals(TrackerSetupDestination.SavedSlots, navigation.setupDestination)
        assertFalse(navigation.runtimeSessionStarted)
        assertFalse(navigation.runtimeStartedOffline)
        assertFalse(navigation.exitToSavedSlotsPending)
        assertNull(navigation.openingSavedSessionGeneration)
        assertNull(navigation.openingSavedSessionPackageName)
        assertNull(navigation.connectingSavedSessionId)
    }
}
