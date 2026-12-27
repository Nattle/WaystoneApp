package dev.nattle.waystone

import androidx.test.platform.app.InstrumentationRegistry
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.tracker.domain.TrackerAction
import dev.nattle.waystone.feature.tracker.domain.TrackerCombiner
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Targeted real-archive diagnostic; not selected by the automatic suite or corpus checks. */
class PackLoadProbeInstrumentedTest {
    @Test
    fun initialOpenCompletesThroughProductionLoaderAndSharedStateRefresh() = runBlocking {
        val arguments = InstrumentationRegistry.getArguments()
        val path =
            requireNotNull(arguments.getString("packArchive")) { "Pass a staged packArchive" }
        val variant = arguments.getString("variantUid")
        val logger = createPlatformLogger()
        val started = TimeSource.Monotonic.markNow()
        val loader = AndroidTrackerPackageLoader()
        logger.info("Pack load probe started: archive=$path variant=$variant")
        val imported =
            loader.load(
                AppFileRef(path, path.substringAfterLast('/'), path),
                selectedVariantUid = variant,
            ) {
                logger.info(
                    "Pack load probe ${started.elapsedNow()}: ${it.stage} ${it.detail.orEmpty()}"
                )
            }
        try {
            logger.info(
                "Pack load probe loader completed in ${started.elapsedNow()}; starting shared state refresh"
            )
            val state =
                TrackerCombiner(logger, ArchipelagoInteractor(OfflinePackProbeRepository))
                    .interact(
                        flowOf(
                            TrackerAction.StartPackageImport(imported.file.displayName),
                            TrackerAction.PackageImported(imported),
                        )
                    )
                    .onEach {
                        logger.info(
                            "Pack load probe state ${started.elapsedNow()}: loading=${it.isPackageLoading}, stage=${it.packageLoad?.progress?.stage}"
                        )
                    }
                    .toList()
                    .last()
            assertFalse("Loading must finish", state.isPackageLoading)
            assertNull("Pack refresh must not fail", state.visibleError)
            assertNull(
                "Pack refresh must stay within runtime protection limits",
                state.packProtection,
            )
            val view = TrackerReducer().reduce(state)
            assertTrue(
                "The refreshed tracker must retain the selected package",
                state.loadedPackage?.file == imported.file,
            )
            assertTrue(
                "The refreshed tracker must have items or checks",
                view.contentState.itemGroups.isNotEmpty() ||
                    view.contentState.checks.totalCheckCount > 0,
            )
            logger.info(
                "Pack load probe completed in ${started.elapsedNow()}: uid=${imported.loadedPackage.pack.uid}, variant=${imported.selectedVariantUid}, items=${imported.loadedPackage.items.size}, locations=${imported.loadedPackage.locations.size}, markers=${view.contentState.markers.size}"
            )
        } finally {
            imported.luaSession?.close()
        }
    }
}
