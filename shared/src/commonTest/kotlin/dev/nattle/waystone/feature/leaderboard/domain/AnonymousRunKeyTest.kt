package dev.nattle.waystone.feature.leaderboard.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class AnonymousRunKeyTest {
    @Test
    fun derivesTheSameOpaqueKeyForTheSameArchipelagoSlot() {
        val firstDevice = anonymousRunKey("Mysterious Seed", teamNumber = 1, playerNumber = 4)
        val secondDevice = anonymousRunKey("Mysterious Seed", teamNumber = 1, playerNumber = 4)

        assertEquals(firstDevice, secondDevice)
        assertEquals(64, firstDevice?.length)
        assertNotEquals("Mysterious Seed", firstDevice)
    }

    @Test
    fun separatesSlotsAndRequiresTheServerSeedName() {
        assertNotEquals(
            anonymousRunKey("Mysterious Seed", teamNumber = 1, playerNumber = 4),
            anonymousRunKey("Mysterious Seed", teamNumber = 1, playerNumber = 5),
        )
        assertNull(anonymousRunKey(" ", teamNumber = 1, playerNumber = 4))
    }
}
