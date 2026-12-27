package dev.nattle.waystone.di

import androidx.lifecycle.viewModelScope
import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.waystone.feature.archipelago.data.KtorArchipelagoClient
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoRepository
import dev.nattle.waystone.feature.tracker.domain.TrackerActionMapper
import dev.nattle.waystone.feature.tracker.domain.TrackerCombiner
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import dev.nattle.waystone.feature.tracker.domain.TrackerViewModel
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class AppModuleTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun resolvesSharedServicesAndCancelsTrackerWhenTheAppCloses() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val app = koinApplication { modules(appModule) }
            val trackerJob =
                try {
                    assertNotNull(app.koin.get<PopLogger>())
                    // Verify the production binding, then keep platform logging out of host tests.
                    app.koin.loadModules(listOf(module { single<PopLogger> { NoOpPopLogger } }))
                    val viewModel = app.koin.get<TrackerViewModel>()
                    assertIs<KtorArchipelagoClient>(app.koin.get<ArchipelagoRepository>())
                    assertNotNull(app.koin.get<ArchipelagoInteractor>())
                    assertNotNull(app.koin.get<TrackerActionMapper>())
                    assertNotNull(app.koin.get<TrackerCombiner>())
                    assertNotNull(app.koin.get<TrackerReducer>())
                    assertSame(viewModel, app.koin.get<TrackerViewModel>())
                    assertNotNull(viewModel.viewModelScope.coroutineContext[Job])
                } finally {
                    app.close()
                }
            assertTrue(trackerJob.isCancelled)
            trackerJob.join()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
