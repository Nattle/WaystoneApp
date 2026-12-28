package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.tracker_error_slot_rejected
import waystone.shared.generated.resources.tracker_error_version_incompatible
import waystone.shared.generated.resources.tracker_not_reported
import waystone.shared.generated.resources.tracker_refusal_details

class TrackerCombinerConnectionLifecycleTest : TrackerCombinerTestFixture() {
    @Test
    fun emitsConnectingBeforeRepositoryConnectCompletes() = runTest {
        val connectStarted = CompletableDeferred<Unit>()
        val finishConnect = CompletableDeferred<Unit>()
        val blockingRepository =
            object : ArchipelagoRepository {
                override fun events(): Flow<ArchipelagoEvent> = emptyFlow()

                override suspend fun connect(request: ArchipelagoConnectRequest) {
                    connectStarted.complete(Unit)
                    finishConnect.await()
                }

                override suspend fun disconnect() = Unit

                override suspend fun send(command: ArchipelagoCommand): Result<Unit> =
                    Result.success(Unit)
            }
        val blockingCombiner =
            TrackerCombiner(NoOpPopLogger, ArchipelagoInteractor(blockingRepository))
        val states = mutableListOf<TrackerDomainState>()
        val collection = launch {
            blockingCombiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.Connect,
                    )
                )
                .toList(states)
        }

        connectStarted.await()
        assertEquals(TrackerConnectionStatus.Connecting, states.last().connectionStatus)
        finishConnect.complete(Unit)
        collection.join()
    }

    @Test
    fun ignoresDuplicateConnectWhileConnectionIsStarting() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.UpdateServer("localhost:38281"),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.Connect,
                        TrackerAction.Connect,
                    )
                )
                .toList()

        assertEquals(1, archipelagoRepository.connectRequests.size)
        assertEquals(TrackerConnectionStatus.Connecting, states.last().connectionStatus)
    }

    @Test
    fun connectsAndDisconnectsArchipelagoSession() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.UpdateServer("localhost:38281"),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.Connect,
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(1, 0, "Seed", JsonObject(emptyMap()))
                        ),
                        TrackerAction.Disconnect,
                    )
                )
                .toList()

        val connectedState = states.first {
            it.connectionStatus == TrackerConnectionStatus.Connected
        }
        assertEquals("Seed", connectedState.connectionDetail)
        assertTrue("Connected" in connectedState.connectionLog)
        val connectionLog = connectedState.connectionLog.joinToString()
        assertFalse("localhost" in connectionLog)
        assertFalse("Player1" in connectionLog)
        assertFalse("Seed" in connectionLog)
        assertEquals(TrackerConnectionStatus.Disconnected, states.last().connectionStatus)
        assertTrue("Disconnected" in states.last().connectionLog)
    }

    @Test
    fun disconnectsSilentlyAndPromptsForReconnectAfterBackgroundTimeout() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.UpdateServer("wss://example.test"),
                        TrackerAction.UpdatePort("38281"),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.Connect,
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(1, 0, "Seed", JsonObject(emptyMap()))
                        ),
                        TrackerAction.AppBackgrounded,
                        TrackerAction.BackgroundConnectionTimeout,
                    )
                )
                .toList()

        val state = states.last()
        assertEquals(TrackerConnectionStatus.Disconnected, state.connectionStatus)
        assertTrue(state.backgroundReconnectPrompt)
        assertNull(state.visibleError)
        assertEquals("wss://", state.serverProtocol)
        assertEquals("example.test", state.server)
        assertEquals("38281", state.port)
        assertEquals("Player1", state.slot)
    }

    @Test
    fun ignoresBackgroundTimeoutBeforeAnyConnectionWasStarted() = runTest {
        val states = combiner.interact(flowOf(TrackerAction.BackgroundConnectionTimeout)).toList()

        val state = states.last()
        assertEquals(TrackerConnectionStatus.Disconnected, state.connectionStatus)
        assertFalse(state.backgroundReconnectPrompt)
    }

    @Test
    fun ignoresBackgroundTimeoutAfterTheAppReturnsToForeground() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(1, 0, "Seed", JsonObject(emptyMap()))
                        ),
                        TrackerAction.AppBackgrounded,
                        TrackerAction.AppForegrounded,
                        TrackerAction.BackgroundConnectionTimeout,
                    )
                )
                .toList()

        val state = states.last()
        assertEquals(TrackerConnectionStatus.Connected, state.connectionStatus)
        assertFalse(state.backgroundReconnectPrompt)
    }

    @Test
    fun backgroundReconnectChoicesReuseOrKeepEditableConnectionConfiguration() = runTest {
        val reconnectStates =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(1, 0, "Seed", JsonObject(emptyMap()))
                        ),
                        TrackerAction.AppBackgrounded,
                        TrackerAction.BackgroundConnectionTimeout,
                        TrackerAction.ConfirmBackgroundReconnect,
                    )
                )
                .toList()
        assertFalse(reconnectStates.last().backgroundReconnectPrompt)
        assertEquals("Player1", archipelagoRepository.connectRequests.single().slotName)

        val editStates =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(1, 0, "Seed", JsonObject(emptyMap()))
                        ),
                        TrackerAction.AppBackgrounded,
                        TrackerAction.BackgroundConnectionTimeout,
                        TrackerAction.EditBackgroundReconnect,
                    )
                )
                .toList()
        assertFalse(editStates.last().backgroundReconnectPrompt)
        assertEquals(TrackerConnectionStatus.Disconnected, editStates.last().connectionStatus)
    }

    @Test
    fun subscribesMovementStorageWhenPackageWasLoadedBeforeConnect() = runTest {
        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(fakeImportedPackage()),
                    TrackerAction.UpdateServer("localhost:38281"),
                    TrackerAction.UpdateSlot("Player1"),
                    TrackerAction.Connect,
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.Connected(1, 0, "Seed", JsonObject(emptyMap()))
                    ),
                )
            )
            .toList()

        assertTrue(
            archipelagoRepository.sentCommands.none { it is ArchipelagoCommand.GetDataPackage }
        )
        assertMovementStorageCommandsWereSent()
    }

    @Test
    fun connectsTextClientWhenPackageIsMissing() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.SelectTrackerMode(TrackerMode.TextClientOnly),
                        TrackerAction.UpdateServer("localhost:38281"),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.Connect,
                    )
                )
                .toList()

        assertEquals(1, archipelagoRepository.connectRequests.size)
        assertEquals(null, archipelagoRepository.connectRequests.single().game)
        assertEquals(null, states.last().visibleError)
        assertEquals(TrackerConnectionStatus.Connecting, states.last().connectionStatus)
    }

    @Test
    fun connectsAfterPackageFinishesLoading() = runTest {
        combiner
            .interact(
                flowOf(
                    TrackerAction.UpdateServer("localhost:38281"),
                    TrackerAction.UpdateSlot("Player1"),
                    TrackerAction.StartPackageImport("TunicTracker.zip"),
                    TrackerAction.Connect,
                    TrackerAction.PackageImported(fakeImportedPackage()),
                    TrackerAction.Connect,
                )
            )
            .toList()

        assertEquals(1, archipelagoRepository.connectRequests.size)
    }

    @Test
    fun doesNotResubscribeMovementStorageForSameLoadedPackage() = runTest {
        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(fakeImportedPackage()),
                    TrackerAction.UpdateServer("localhost:38281"),
                    TrackerAction.UpdateSlot("Player1"),
                    TrackerAction.Connect,
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.Connected(1, 0, "Seed", JsonObject(emptyMap()))
                    ),
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.Connected(1, 0, "Seed", JsonObject(emptyMap()))
                    ),
                )
            )
            .toList()

        assertEquals(
            1,
            archipelagoRepository.sentCommands
                .filterIsInstance<ArchipelagoCommand.SetNotify>()
                .size,
        )
        assertEquals(
            1,
            archipelagoRepository.sentCommands.filterIsInstance<ArchipelagoCommand.Get>().size,
        )
    }

    @Test
    fun requiresSlotBeforeConnecting() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.Connect,
                    )
                )
                .toList()

        assertEquals("Enter your slot name before connecting.", states.last().visibleError)
        assertTrue("Connect blocked: slot is required" in states.last().connectionLog)
    }

    @Test
    fun identifiesAnUnreachableHostFromConnectionError() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Error(
                                message = "Unknown host: offline.example",
                                retryable = true,
                            )
                        )
                    )
                )
                .toList()

        assertEquals(
            "Couldn’t reach that server. Check the host name and your network connection.",
            states.last().visibleError,
        )
        assertTrue("Connection error" in states.last().connectionLog)
    }

    @Test
    fun identifiesAClosedPortFromConnectionError() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Error("Connection refused", retryable = true)
                        )
                    )
                )
                .toList()

        assertEquals(
            "The server rejected the network connection. Check that the port is open and correct.",
            states.last().visibleError,
        )
    }

    @Test
    fun identifiesRejectedSlotAndPasswordSeparately() = runTest {
        val slotStates =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ConnectionRefused(listOf("InvalidSlot"))
                        )
                    )
                )
                .toList()
        val passwordStates =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ConnectionRefused(listOf("InvalidPassword"))
                        )
                    )
                )
                .toList()

        assertEquals(
            "Archipelago rejected the slot name. Check its spelling and capitalization, then try again.",
            slotStates.last().visibleError,
        )
        assertEquals(
            "Archipelago rejected the password. Check it and try again.",
            passwordStates.last().visibleError,
        )
    }

    @Test
    fun serverCodesSurviveCloseAndClearOnDismissal() = runTest {
        val refusal =
            ArchipelagoEvent.ConnectionRefused(
                listOf("InvalidSlot", "IncompatibleVersion", "CustomCode")
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.ArchipelagoEventReceived(refusal),
                        TrackerAction.ArchipelagoEventReceived(ArchipelagoEvent.Disconnected),
                        TrackerAction.DismissError,
                    )
                )
                .toList()
        val closed = states[states.lastIndex - 1]
        assertEquals(
            Res.string.tracker_refusal_details.asUiText(
                Res.string.tracker_error_slot_rejected.asUiText(),
                "InvalidSlot, IncompatibleVersion, CustomCode",
                "0.6.8",
                Res.string.tracker_not_reported.asUiText(),
            ),
            TrackerReducer().reduce(closed).visibleError,
        )
        assertNull(states.last().connectionRefusal)
        assertNull(TrackerReducer().reduce(states.last()).visibleError)
    }

    @Test
    fun reportsVersionRefusalWithoutSuggestingCredentialChanges() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ConnectionRefused(
                                listOf("IncompatibleVersion"),
                                "0.6.7",
                            )
                        )
                    )
                )
                .toList()
        assertEquals(
            "Archipelago rejected Waystone’s client version. Check the server’s version requirements and update Waystone if needed.",
            states.last().visibleError,
        )
        assertEquals(TrackerConnectionStatus.Disconnected, states.last().connectionStatus)
        assertEquals(
            Res.string.tracker_refusal_details.asUiText(
                Res.string.tracker_error_version_incompatible.asUiText(),
                "IncompatibleVersion",
                "0.6.8",
                "0.6.7",
            ),
            TrackerReducer().reduce(states.last()).visibleError,
        )
        assertEquals("Connection refused: IncompatibleVersion", states.last().connectionLog.last())
    }
}
