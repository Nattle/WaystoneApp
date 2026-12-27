package dev.nattle.waystone.feature.tracker.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WaystoneThemeTest {
    @Test
    fun systemModeTracksSystemAppearance() {
        assertTrue(WaystoneThemeMode.System.resolveIsDark(systemIsDark = true))
        assertFalse(WaystoneThemeMode.System.resolveIsDark(systemIsDark = false))
    }

    @Test
    fun explicitModesOverrideSystemAppearance() {
        assertFalse(WaystoneThemeMode.Light.resolveIsDark(systemIsDark = true))
        assertTrue(WaystoneThemeMode.Dark.resolveIsDark(systemIsDark = false))
    }
}
