package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TrackerCombinerTextClientTest : TrackerCombinerTestFixture() {
    @Test
    fun googleApprovalTestSessionReturnsFixedMessageForTextInput() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.UpdateServer("wss://example.com"),
                        TrackerAction.UpdatePort("54321"),
                        TrackerAction.UpdateSlot(GOOGLE_APPROVAL_TEST_SLOT),
                        TrackerAction.UpdatePassword(GOOGLE_APPROVAL_TEST_PASSWORD),
                        TrackerAction.Connect,
                        TrackerAction.SendTextCommand("!hint anything"),
                    )
                )
                .toList()

        assertEquals(
            listOf("!hint anything", GOOGLE_APPROVAL_TEST_MESSAGE),
            states.last().textMessages.map { it.text },
        )
        assertTrue(archipelagoRepository.sentCommands.isEmpty())
    }

    @Test
    fun appliesEnabledSlotDataOptionsAndStoresTextMessages() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.UpdateServer("localhost:38281"),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.Connect,
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 1,
                                teamNumber = 0,
                                seed = "Seed",
                                slotData =
                                    buildJsonObject {
                                        put("breakable_shuffle", 1)
                                        put("maskless", 0)
                                        put("split_interactables", 3)
                                    },
                                seedLocationIds = setOf(100, 101),
                            )
                        ),
                        TrackerAction.SendTextCommand("!hint Laurels"),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Message("Laurels are at the Quarry", "CommandResult")
                        ),
                    )
                )
                .toList()

        assertTrue("breakable_shuffle" in states.last().slotDataCodes)
        assertTrue("maskless" !in states.last().slotDataCodes)
        assertEquals("3", states.last().slotDataValues["split_interactables"])
        assertEquals(setOf(100L, 101L), states.last().seedLocationIds)
        assertEquals(
            listOf("!hint Laurels", "Laurels are at the Quarry"),
            states.last().textMessages.map { it.text },
        )
        assertIs<ArchipelagoCommand.Say>(archipelagoRepository.sentCommands.last())
    }
}
