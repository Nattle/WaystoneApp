package dev.nattle.waystone.di

import androidx.lifecycle.viewModelScope
import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.core.logging.RedactingPopLogger
import dev.nattle.packsanity.feature.universaltracker.data.embeddedUniversalTrackerRuntimeFactory
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntimeFactory
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.archipelago.data.KtorArchipelagoClient
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoRepository
import dev.nattle.waystone.feature.tracker.domain.NoOpPackageUpdateRepository
import dev.nattle.waystone.feature.tracker.domain.NoOpTrackerRuntimeDiagnostics
import dev.nattle.waystone.feature.tracker.domain.PackageUpdateInteractor
import dev.nattle.waystone.feature.tracker.domain.PackageUpdateRepository
import dev.nattle.waystone.feature.tracker.domain.TrackerActionMapper
import dev.nattle.waystone.feature.tracker.domain.TrackerCombiner
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import dev.nattle.waystone.feature.tracker.domain.TrackerRuntimeDiagnostics
import dev.nattle.waystone.feature.tracker.domain.TrackerViewModel
import kotlinx.coroutines.cancel
import org.koin.dsl.bind
import org.koin.dsl.module
import org.koin.dsl.onClose

val appModule = module {
    single<PopLogger> { RedactingPopLogger(createPlatformLogger()) }
    single { KtorArchipelagoClient(logger = get()) }
        .onClose { it?.close() }
        .bind(ArchipelagoRepository::class)
    single { ArchipelagoInteractor(get()) }
    single {
        PackageUpdateInteractor(getOrNull<PackageUpdateRepository>() ?: NoOpPackageUpdateRepository)
    }
    factory { TrackerActionMapper() }
    factory { TrackerReducer() }
    factory {
        val logger = get<PopLogger>()
        val universalTrackerRuntimeFactory =
            getOrNull<UniversalTrackerJsonRuntimeFactory>()?.let { jsonFactory ->
                embeddedUniversalTrackerRuntimeFactory(logger, jsonFactory)
            }
        TrackerCombiner(
            logger,
            get(),
            get(),
            getOrNull<TrackerRuntimeDiagnostics>() ?: NoOpTrackerRuntimeDiagnostics,
            universalTrackerRuntimeFactory = universalTrackerRuntimeFactory,
        )
    }
    // This singleton belongs to the app's Koin scope, outside a ViewModelStore.
    single { TrackerViewModel(get(), get(), get(), get(), get()) }
        .onClose { it?.viewModelScope?.cancel() }
}
