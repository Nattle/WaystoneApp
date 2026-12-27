package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.packsanity.feature.packruntime.domain.model.PackUpdate
import dev.nattle.packsanity.feature.packruntime.domain.model.PackageLoadProgress
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMap
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMapView
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerPack
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerVariant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class TrackerCombinerPackageLifecycleTest : TrackerCombinerTestFixture() {
    @Test
    fun upstreamCancellationClosesTheOwnedLuaSessionWithoutAnErrorBanner() = runTest {
        val runtime = RecordingPackRuntime()
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        val cancellation = CancellationException("upstream stopped")
        val states = mutableListOf<TrackerDomainState>()

        val thrown =
            assertFailsWith<CancellationException> {
                combiner
                    .interact(
                        flow {
                            emit(TrackerAction.PackageImported(imported))
                            throw cancellation
                        }
                    )
                    .toList(states)
            }

        assertSame(cancellation, thrown)
        assertEquals(1, runtime.closeCount)
        assertTrue(states.all { it.visibleError == null })
    }

    @Test
    fun storesAndDismissesStartupError() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.SurfaceStartupError("Missing service"),
                        TrackerAction.DismissError,
                    )
                )
                .toList()

        assertEquals("Missing service", states[1].visibleError)
        assertNull(states.last().visibleError)
    }

    @Test
    fun reportsSavedPackageRecoveryBeforeConnecting() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.StartSavedSessionPackageDownload("Tunic"),
                        TrackerAction.SurfaceStartupError("Download failed"),
                    )
                )
                .toList()

        assertEquals(TrackerConnectionStatus.Connecting, states[1].connectionStatus)
        assertTrue(states[1].isRecoveringSavedPackage)
        assertTrue(states[1].connectionLog.single().contains("Downloading Tunic"))
        assertEquals(TrackerConnectionStatus.Disconnected, states.last().connectionStatus)
        assertFalse(states.last().isRecoveringSavedPackage)
        assertEquals("Download failed", states.last().visibleError)
    }

    @Test
    fun failedRecoveryImportClearsTheConnectionAndProgress() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.StartSavedSessionPackageDownload("Tracker"),
                        TrackerAction.UpdatePackageLoadProgress(
                            PackageLoadProgress("Initializing pack")
                        ),
                        TrackerAction.SurfacePackageImportError("Read failed"),
                    )
                )
                .toList()
        val loading = states[2]
        assertTrue(loading.isRecoveringSavedPackage)
        assertFalse(loading.isPackageLoading)
        assertEquals("Initializing pack", loading.packageLoad?.progress?.stage)
        assertEquals(TrackerConnectionStatus.Disconnected, states.last().connectionStatus)
        assertNull(states.last().connectionDetail)
        assertNull(states.last().packageLoad)
        assertEquals("Read failed", states.last().visibleError)
    }

    @Test
    fun cancellingSavedPackageRecoveryReturnsToDisconnectedState() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.StartSavedSessionPackageDownload("Tunic"),
                        TrackerAction.CancelPackageImport,
                    )
                )
                .toList()

        assertEquals(TrackerConnectionStatus.Disconnected, states.last().connectionStatus)
        assertFalse(states.last().isRecoveringSavedPackage)
        assertFalse(states.last().isPackageLoading)
        assertNull(states.last().connectionDetail)
    }

    @Test
    fun selectingAVariantLoadsOnceAndKeepsTheActiveVariantUntilImport() = runTest {
        val imported = packageWithVariants()
        val event = TrackerViewEvent.VariantSelected("alternate")
        val select = TrackerActionMapper().map(event)
        assertTrue(event.invalidatesPersistenceSession())
        val states =
            combiner
                .interact(
                    flowOf(
                        select,
                        TrackerAction.PackageImported(imported),
                        TrackerAction.SelectVariant("standard"),
                        TrackerAction.SelectVariant("unknown"),
                        select,
                        select,
                        TrackerAction.UpdatePackageLoadProgress(
                            PackageLoadProgress("Initializing pack")
                        ),
                        TrackerAction.PackageImported(
                            imported.copy(selectedVariantUid = "alternate")
                        ),
                        select,
                    )
                )
                .toList()
        val reducer = TrackerReducer()
        val loading = states.filter { it.pendingVariantUid != null }
        assertEquals(2, loading.size)
        assertEquals("Initializing pack", loading.last().packageLoad?.progress?.stage)
        for (state in loading) {
            val view = reducer.reduce(state).importState
            assertTrue(view.isLoading)
            assertFalse(view.isActionEnabled)
            assertEquals("standard", view.selectedVariantUid)
            assertEquals("alternate", view.pendingVariantUid)
        }
        val ready = reducer.reduce(states.last()).importState
        assertEquals("alternate", ready.selectedVariantUid)
        assertNull(ready.pendingVariantUid)
        assertFalse(ready.isLoading)
        assertEquals(0, ready.setupPackageLoadCount)
    }

    @Test
    fun interruptedVariantLoadsClearTheRequestAndAllowRetry() = runTest {
        val imported = packageWithVariants()
        val select = TrackerAction.SelectVariant("alternate")
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        select,
                        TrackerAction.CancelPackageImport,
                        select,
                        TrackerAction.SurfacePackageImportError("Read failed"),
                        select,
                        TrackerAction.ResetSavedSessionWorkspace,
                    )
                )
                .toList()
        val requests = states.withIndex().filter { it.value.pendingVariantUid != null }
        assertEquals(3, requests.size)
        val (cancelled, failed, reset) = requests.map { states[it.index + 1] }
        assertNull(cancelled.packageLoad)
        assertNull(cancelled.visibleError)
        assertEquals("standard", cancelled.loadedPackage?.selectedVariantUid)
        assertNull(failed.packageLoad)
        assertEquals("Read failed", failed.visibleError)
        assertEquals("standard", failed.loadedPackage?.selectedVariantUid)
        assertNull(reset.packageLoad)
        assertNull(reset.loadedPackage)
    }

    private fun packageWithVariants(): ImportedTrackerPackage {
        val imported = fakeImportedPackage()
        val loaded = imported.loadedPackage
        val variants = loaded.pack.variants + TrackerVariant("alternate", "Alternate", emptySet())
        return imported.copy(
            loadedPackage = loaded.copy(pack = loaded.pack.copy(variants = variants))
        )
    }

    @Test
    fun storesImportedPackageMetadata() = runTest {
        val importedPackage = fakeImportedPackage()
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.StartPackageImport("TunicTracker.zip"),
                        TrackerAction.PackageImported(importedPackage),
                    )
                )
                .toList()

        assertTrue(states[1].isPackageLoading)
        assertEquals("TunicTracker.zip", states.last().importedPackageName)
        assertEquals("/tmp/tunic.zip", states.last().importedPackagePath)
        assertEquals("overworld", states.last().selectedMapName)
        assertTrue(!states.last().isPackageLoading)
    }

    @Test
    fun onlyCompletedSetupLoadsAdvanceToServerSettings() = runTest {
        val imported = fakeImportedPackage()
        val setup = TrackerAction.PackageImported(imported, fromSetup = true)
        val states =
            combiner
                .interact(
                    flowOf(
                        setup,
                        TrackerAction.ResetSavedSessionWorkspace,
                        TrackerAction.PackageImported(imported),
                        TrackerAction.PackageImported(imported.copy(selectedVariantUid = "other")),
                        setup,
                    )
                )
                .toList()

        val reducer = TrackerReducer()
        val imports = states.map { reducer.reduce(it).importState }
        assertEquals(
            listOf(0, 1, 1, 1),
            imports.filter { it.isLoading }.map { it.setupPackageLoadCount },
        )
        assertEquals(
            listOf(0, 1, 1, 1, 1, 2),
            imports.filterNot { it.isLoading }.map { it.setupPackageLoadCount },
        )
    }

    @Test
    fun setupStaysOnTheGameListWhenInitialRefreshFails() = runTest {
        val runtime =
            object : LuaPackRuntime by RecordingPackRuntime() {
                override fun beginRefresh(instructionLimit: Long) = error("refresh failed")
            }
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        val states =
            combiner
                .interact(flowOf(TrackerAction.PackageImported(imported, fromSetup = true)))
                .toList()

        assertNotNull(states.last().visibleError)
        assertFalse(states.last().isPackageLoading)
        assertTrue(states.all { it.setupPackageLoadCount == 0 })
    }

    @Test
    fun importsAtTheFirstImageBearingMapInsteadOfAnEmbeddedLegend() = runTest {
        val basePackage = fakeImportedPackage()
        val importedPackage =
            basePackage.copy(
                loadedPackage =
                    basePackage.loadedPackage.copy(
                        maps = listOf(TrackerMap("legend", null)) + basePackage.loadedPackage.maps,
                        mapViews =
                            listOf(
                                TrackerMapView("Legend", mapNames = listOf("legend")),
                                TrackerMapView("Overworld", mapNames = listOf("overworld")),
                            ),
                    )
            )

        val states =
            combiner.interact(flowOf(TrackerAction.PackageImported(importedPackage))).toList()

        assertEquals("overworld", states.last().selectedMapName)
    }

    @Test
    fun cancellingPackageImportReturnsToTheLoadedPackage() = runTest {
        val importedPackage = fakeImportedPackage()
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(importedPackage),
                        TrackerAction.StartPackageImport("WrongPack.zip"),
                        TrackerAction.CancelPackageImport,
                    )
                )
                .toList()

        assertEquals("TunicTracker.zip", states.last().importedPackageName)
        assertTrue(!states.last().isPackageLoading)
        assertNull(states.last().packageLoad)
        assertNull(states.last().visibleError)
    }

    @Test
    fun finishesPackageLoadingBeforeCheckingForUpdates() = runTest {
        val checkStarted = CompletableDeferred<Unit>()
        val finishCheck = CompletableDeferred<Unit>()
        val repository =
            object : PackageUpdateRepository {
                override val isAvailable = true

                override fun isHostTrusted(host: String) = true

                override fun trustHost(host: String) = Unit

                override suspend fun checkForUpdate(pack: TrackerPack): Result<PackUpdate?> {
                    checkStarted.complete(Unit)
                    finishCheck.await()
                    return Result.success(null)
                }

                override suspend fun downloadUpdate(
                    update: PackUpdate
                ): Result<ImportedTrackerPackage> =
                    Result.failure(IllegalStateException("Unexpected update download"))
            }
        val states = mutableListOf<TrackerDomainState>()
        val collection = backgroundScope.launch {
            combinerWithPackageUpdates(repository)
                .interact(flowOf(TrackerAction.PackageImported(updateablePackage())))
                .toList(states)
        }

        checkStarted.await()

        val ready = states.last()
        assertTrue(ready.importedPackageName != null && !ready.isPackageLoading)
        assertNull(ready.packageLoad)
        assertNull(ready.visibleError)
        finishCheck.complete(Unit)
        collection.join()
    }

    @Test
    fun ownsLuaSessionAcrossPackageReplacementAndFlowShutdown() = runTest {
        val firstRuntime = RecordingPackRuntime()
        val secondRuntime = RecordingPackRuntime()
        val firstPackage = fakeImportedPackage().copy(luaSession = LuaPackSession(firstRuntime))
        val secondPackage = fakeImportedPackage().copy(luaSession = LuaPackSession(secondRuntime))

        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(firstPackage),
                    TrackerAction.PackageImported(secondPackage),
                )
            )
            .toList()

        assertEquals(1, firstRuntime.closeCount)
        assertEquals(1, secondRuntime.closeCount)
    }

    @Test
    fun asksBeforeContactingAnUntrustedPackUpdateHost() = runTest {
        val repository = RecordingPackageUpdateRepository()
        val updateCombiner = combinerWithPackageUpdates(repository)

        val states =
            updateCombiner
                .interact(flowOf(TrackerAction.PackageImported(updateablePackage())))
                .toList()

        val prompt = assertIs<PackageUpdatePrompt.TrustSource>(states.last().packageUpdatePrompt)
        assertEquals("updates.example.com", prompt.host)
        assertTrue(repository.checkedPacks.isEmpty())
    }

    @Test
    fun checksAfterTrustAndDownloadsConfirmedUpdate() = runTest {
        val update =
            PackUpdate(
                packageUid = "tunic",
                packName = "Tunic",
                currentVersion = "1.0.0",
                availableVersion = "2.0.0",
                downloadUrl = "https://updates.example.com/tunic-2.0.0.zip",
                sha256 = "a".repeat(64),
            )
        val updatedPackage = updateablePackage("2.0.0")
        val repository = RecordingPackageUpdateRepository(update, updatedPackage)
        val updateCombiner = combinerWithPackageUpdates(repository)

        val states =
            updateCombiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(updateablePackage()),
                        TrackerAction.ConfirmPackageUpdatePrompt,
                        TrackerAction.ConfirmPackageUpdatePrompt,
                    )
                )
                .toList()

        assertEquals(setOf("updates.example.com"), repository.trustedHosts)
        assertEquals(listOf("1.0.0", "2.0.0"), repository.checkedPacks.map { it.packageVersion })
        assertEquals(listOf(update), repository.downloadedUpdates)
        assertEquals("2.0.0", states.last().loadedPackage?.loadedPackage?.pack?.packageVersion)
        assertNull(states.last().packageUpdatePrompt)
    }

    @Test
    fun doesNotTurnCancelledUpdateChecksIntoFailedPrompts() = runTest {
        val interactor =
            PackageUpdateInteractor(
                object : PackageUpdateRepository {
                    override val isAvailable = true

                    override fun isHostTrusted(host: String) = true

                    override fun trustHost(host: String) = Unit

                    override suspend fun checkForUpdate(pack: TrackerPack) =
                        Result.failure<PackUpdate?>(CancellationException("request cancelled"))

                    override suspend fun downloadUpdate(update: PackUpdate) =
                        Result.failure<ImportedTrackerPackage>(
                            CancellationException("request cancelled")
                        )
                }
            )

        assertFailsWith<CancellationException> {
            interactor.execute(
                PackageUpdateInteractor.Request.Check(updateablePackage().loadedPackage.pack)
            )
        }
    }
}
