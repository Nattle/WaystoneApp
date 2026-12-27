package dev.nattle.waystone.feature.tracker.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class TrackerCombinerConnectionConfigurationTest : TrackerCombinerTestFixture() {
    @Test
    fun storesConnectionFields() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.UpdateServer("localhost:38281"),
                        TrackerAction.UpdatePort("38281"),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.UpdatePassword("secret"),
                    )
                )
                .toList()

        assertEquals("localhost:38281", states.last().server)
        assertEquals("38281", states.last().port)
        assertEquals("Player1", states.last().slot)
        assertEquals("secret", states.last().password)
    }

    @Test
    fun connectsWithSeparateServerAndPort() = runTest {
        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(fakeImportedPackage()),
                    TrackerAction.UpdateServer("wss://archipelago.gg"),
                    TrackerAction.UpdatePort("60636"),
                    TrackerAction.UpdateSlot("Player1"),
                    TrackerAction.Connect,
                )
            )
            .toList()

        assertEquals(
            "wss://archipelago.gg:60636",
            archipelagoRepository.connectRequests.single().serverUri,
        )
    }

    @Test
    fun requiresExplicitConfirmationBeforeSendingPasswordOverUnencryptedWebSocket() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.UpdateServer("ws://192.168.1.50"),
                        TrackerAction.UpdatePort("38281"),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.UpdatePassword("secret"),
                        TrackerAction.Connect,
                        TrackerAction.ConfirmInsecureConnection,
                    )
                )
                .toList()

        val warningState = states.first { it.insecureConnectionPrompt != null }
        assertEquals("ws://192.168.1.50:38281", warningState.insecureConnectionPrompt?.serverUri)

        assertEquals(1, archipelagoRepository.connectRequests.size)
        assertEquals("secret", archipelagoRepository.connectRequests.single().password)
    }

    @Test
    fun connectsSecureWebSocketWithoutInsecureConnectionPrompt() = runTest {
        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(fakeImportedPackage()),
                    TrackerAction.UpdateServer("wss://archipelago.gg"),
                    TrackerAction.UpdateSlot("Player1"),
                    TrackerAction.UpdatePassword("secret"),
                    TrackerAction.Connect,
                )
            )
            .toList()

        assertEquals(1, archipelagoRepository.connectRequests.size)
    }

    @Test
    fun trimsConnectionFieldsBeforeConnecting() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.UpdateServer("  wss://archipelago.gg  "),
                        TrackerAction.UpdatePort(" 60636 "),
                        TrackerAction.UpdateSlot(" Player1 "),
                        TrackerAction.UpdatePassword(" secret "),
                        TrackerAction.Connect,
                    )
                )
                .toList()

        val request = archipelagoRepository.connectRequests.single()
        assertEquals("wss://archipelago.gg:60636", request.serverUri)
        assertEquals("Player1", request.slotName)
        assertEquals("secret", request.password)
        assertEquals("Player1", states.last().slot)
    }

    @Test
    fun appliesTheSelectedProtocolAndTrimsConnectionFieldsBeforeConnecting() = runTest {
        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(fakeImportedPackage()),
                    TrackerAction.UpdateServerProtocol("ws://"),
                    TrackerAction.UpdateServer(" localhost "),
                    TrackerAction.UpdatePort(" 38281 "),
                    TrackerAction.UpdateSlot(" Player1 "),
                    TrackerAction.UpdatePassword(" secret "),
                    TrackerAction.Connect,
                    TrackerAction.ConfirmInsecureConnection,
                )
            )
            .toList()

        val request = archipelagoRepository.connectRequests.single()
        assertEquals("ws://localhost:38281", request.serverUri)
        assertEquals("Player1", request.slotName)
        assertEquals("secret", request.password)
    }

    @Test
    fun usesDefaultArchipelagoServerWhenServerIsBlank() = runTest {
        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(fakeImportedPackage()),
                    TrackerAction.UpdateSlot("Player1"),
                    TrackerAction.Connect,
                )
            )
            .toList()

        assertEquals(
            "${DEFAULT_ARCHIPELAGO_PROTOCOL}$DEFAULT_ARCHIPELAGO_SERVER",
            archipelagoRepository.connectRequests.single().serverUri,
        )
    }

    @Test
    fun normalizesPastedProtocolCaseWithoutDuplicatingTheScheme() = runTest {
        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(fakeImportedPackage()),
                    TrackerAction.UpdateServer("WSS://example.test"),
                    TrackerAction.UpdateSlot("Player1"),
                    TrackerAction.Connect,
                )
            )
            .toList()

        assertEquals(
            "wss://example.test",
            archipelagoRepository.connectRequests.single().serverUri,
        )
    }

    @Test
    fun googleApprovalCredentialsStartLocalTestSessionForAnyServerAndPort() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.UpdateServer("wss://example.com"),
                        TrackerAction.UpdatePort("54321"),
                        TrackerAction.UpdateSlot(GOOGLE_APPROVAL_TEST_SLOT),
                        TrackerAction.UpdatePassword(GOOGLE_APPROVAL_TEST_PASSWORD),
                        TrackerAction.Connect,
                    )
                )
                .toList()

        val state = states.last()
        assertEquals(TrackerConnectionStatus.Connected, state.connectionStatus)
        assertTrue(state.isGoogleApprovalTestSession)
        assertEquals(
            listOf("overworld", "dungeon"),
            state.loadedPackage?.loadedPackage?.maps?.map { it.name },
        )
        val content = TrackerReducer().reduce(state).contentState
        assertEquals(3, content.entrances.links.size)
        val entranceCheck = content.markers.single { it.id == "overworld-entrance" }
        assertEquals("North trail gate", entranceCheck.label)
        assertEquals("Leads to Dungeon antechamber", entranceCheck.segments.single().label)
        assertFalse(entranceCheck.segments.single().canManuallyChangeState)
        assertTrue(archipelagoRepository.connectRequests.isEmpty())
    }
}
