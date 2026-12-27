package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.feature.packruntime.data.NativeBridgeLuaPackRuntime
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class TrackerLuaProviderAuthorityTest {
    @Test
    fun packOwnsProviderValuesAfterConnectAndFullSyncCanRetractAnItem() = runTest {
        assertPopTrackerProviderAuthority { NativeBridgeLuaPackRuntime() }
    }
}
