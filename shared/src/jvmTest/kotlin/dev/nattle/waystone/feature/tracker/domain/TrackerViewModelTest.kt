package dev.nattle.waystone.feature.tracker.domain

import androidx.lifecycle.viewModelScope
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
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import waystone.shared.generated.resources.*

class TrackerViewModelTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun exposesConnectingStateBeforeRepositoryConnectCompletes() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val connectStarted = CompletableDeferred<Unit>()
        val finishConnect = CompletableDeferred<Unit>()
        val repository =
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
        val interactor = ArchipelagoInteractor(repository)
        val viewModel =
            TrackerViewModel(
                logger = NoOpPopLogger,
                actionMapper = TrackerActionMapper(),
                combiner = TrackerCombiner(NoOpPopLogger, interactor),
                reducer = TrackerReducer(),
                archipelagoInteractor = interactor,
            )

        try {
            viewModel.onEvent(TrackerViewEvent.PackageImportCompleted(fakeImportedPackage()))
            viewModel.onEvent(TrackerViewEvent.SlotChanged("Player1"))
            viewModel.onEvent(TrackerViewEvent.ConnectClicked)

            withContext(Dispatchers.Default) { withTimeout(10_000) { connectStarted.await() } }

            assertTrue(viewModel.viewState.value.connectionState.isConnecting)
            assertEquals(
                Res.string.connection_action_connecting.asUiText(),
                viewModel.viewState.value.connectionState.actionLabel,
            )
            assertFalse(viewModel.viewState.value.connectionState.isActionEnabled)
        } finally {
            finishConnect.complete(Unit)
            viewModel.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
            Dispatchers.resetMain()
        }
    }
}
