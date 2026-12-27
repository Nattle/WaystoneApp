package dev.nattle.waystone.feature.tracker.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class TrackerSessionIdentityTest {
    @Test
    fun storageKeyIsStableAcrossServerAndGameCase() {
        val first = TrackerSessionIdentity("WSS://ARCHIPELAGO.GG:1234/", "TUNIC", "Seed", 1, 2)
        val second = TrackerSessionIdentity("wss://archipelago.gg:1234", "tunic", "Seed", 1, 2)

        assertEquals(first.storageKey(), second.storageKey())
    }

    @Test
    fun storageKeySeparatesSeedTeamAndPlayer() {
        val base = TrackerSessionIdentity("wss://archipelago.gg:1234", "TUNIC", "Seed", 1, 2)

        assertNotEquals(base.storageKey(), base.copy(seed = "Other Seed").storageKey())
        assertNotEquals(base.storageKey(), base.copy(teamNumber = 2).storageKey())
        assertNotEquals(base.storageKey(), base.copy(playerNumber = 3).storageKey())
    }
}
