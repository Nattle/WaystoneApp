package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.connection_action_connecting
import waystone.shared.generated.resources.connection_action_disconnect
import waystone.shared.generated.resources.connection_status_connected
import waystone.shared.generated.resources.connection_status_connecting

class TrackerReducerConnectionTest : TrackerReducerTestFixture() {
    @Test
    fun enablesConnectionWithoutAPackageInTextClientOnlyMode() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    trackerMode = TrackerMode.TextClientOnly,
                    slot = "Player1",
                )
            )

        assertEquals(TrackerMode.TextClientOnly, viewState.importState.trackerMode)
        assertTrue(viewState.connectionState.isActionEnabled)
    }

    @Test
    fun enablesConnectionForGoogleApprovalCredentialsWithAnyServerAndPort() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    server = "wss://example.com",
                    port = "54321",
                    slot = GOOGLE_APPROVAL_TEST_SLOT,
                    password = GOOGLE_APPROVAL_TEST_PASSWORD,
                )
            )

        assertTrue(viewState.connectionState.isActionEnabled)
    }

    @Test
    fun googleApprovalSessionShowsEntranceExamplesWithoutChangingOrdinaryPacks() = runTest {
        val testPackage = googleApprovalTestPackage()
        val ordinary = reducer.reduce(TrackerDomainState(loadedPackage = testPackage)).contentState
        val approval =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = testPackage,
                        isGoogleApprovalTestSession = true,
                    )
                )
                .contentState

        assertTrue(ordinary.entrances.links.isEmpty())
        assertEquals(3, approval.entrances.links.size)
        assertEquals(TrackerEntrancePairing.Known, approval.entrances.links[0].pairing)
        assertEquals(TrackerEntrancePairing.Hidden, approval.entrances.links[1].pairing)
        assertEquals(TrackerEntrancePairing.Unknown, approval.entrances.links[2].pairing)
        assertFalse(approval.entrances.canRevealSeedPairings)
    }

    @Test
    fun requiresBothGoogleApprovalUsernameAndPasswordWithoutImportedPackage() {
        val wrongUsername =
            reducer.reduce(
                TrackerDomainState(
                    slot = "not-google-test",
                    password = GOOGLE_APPROVAL_TEST_PASSWORD,
                )
            )
        val wrongPassword =
            reducer.reduce(
                TrackerDomainState(slot = GOOGLE_APPROVAL_TEST_SLOT, password = "wrong-password")
            )

        assertFalse(wrongUsername.connectionState.isActionEnabled)
        assertFalse(wrongPassword.connectionState.isActionEnabled)
    }

    @Test
    fun reducesConnectionFieldState() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    server = "localhost:38281",
                    port = "38281",
                    slot = "Player1",
                    password = "secret",
                )
            )

        assertEquals("localhost:38281", viewState.connectionState.server)
        assertEquals("wss://", viewState.connectionState.serverProtocol)
        assertEquals("38281", viewState.connectionState.port)
        assertEquals("Player1", viewState.connectionState.slot)
        assertEquals("secret", viewState.connectionState.password)
    }

    @Test
    fun reducesConnectionStatusState() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    connectionStatus = TrackerConnectionStatus.Connected,
                    connectionDetail = "Seed",
                    connectionLog =
                        listOf(
                            "older",
                            "Opening WebSocket ws://localhost:38281",
                            "Connected to Seed",
                        ),
                )
            )

        assertEquals(
            Res.string.connection_status_connected.asUiText("Seed"),
            viewState.connectionState.body,
        )
        assertEquals(
            Res.string.connection_action_disconnect.asUiText(),
            viewState.connectionState.actionLabel,
        )
        assertTrue(viewState.connectionState.isConnected)
        assertEquals(
            listOf("older", "Opening WebSocket ws://localhost:38281", "Connected to Seed"),
            viewState.connectionState.logLines,
        )
    }

    @Test
    fun treatsConnectingStateAsActiveConnectionAction() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    connectionStatus = TrackerConnectionStatus.Connecting,
                    connectionDetail = "localhost:38281",
                )
            )

        assertEquals(
            Res.string.connection_status_connecting.asUiText("localhost:38281"),
            viewState.connectionState.body,
        )
        assertEquals(
            Res.string.connection_action_connecting.asUiText(),
            viewState.connectionState.actionLabel,
        )
        assertTrue(viewState.connectionState.isConnecting)
        assertFalse(viewState.connectionState.isActionEnabled)
        assertFalse(viewState.connectionState.areFieldsEnabled)
        assertTrue(!viewState.connectionState.isConnected)
    }

    @Test
    fun reducesTextClientHistoryAndConnectionState() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    connectionStatus = TrackerConnectionStatus.Connected,
                    textMessages =
                        listOf(
                            TrackerTextMessage("!hint Laurels", isOutgoing = true),
                            TrackerTextMessage("A hint result", isOutgoing = false),
                        ),
                )
            )

        assertTrue(viewState.textClientState.canSend)
        assertEquals(
            listOf("!hint Laurels", "A hint result"),
            viewState.textClientState.messages.map { it.text },
        )
    }
}
