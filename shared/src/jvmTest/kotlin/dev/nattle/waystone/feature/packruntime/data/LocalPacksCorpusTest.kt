package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.feature.universaltracker.data.InspectionResult
import dev.nattle.packsanity.feature.universaltracker.data.UniversalTrackerApWorldInspector
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerPackage
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import dev.nattle.waystone.feature.archipelago.data.FakeArchipelagoRepository
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerAction
import dev.nattle.waystone.feature.tracker.domain.TrackerCombiner
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.universaltracker.domain.universalTrackerImportedPackage
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.runTest

/**
 * Exercises locally downloaded packs without making them part of the test fixtures.
 *
 * ZIPs and APWorlds in the repository's ignored `packs/` directory are loaded when present. With no
 * local packs, including in CI, these tests intentionally have nothing to verify.
 */
class LocalPacksCorpusTest {
    @Test fun packEmeraldInventoryPrecedesPokedex() = validateEmeraldInventoryCorpus()

    @Test fun packEntranceVariantsShowEntranceControls() = validateEntrancePackCorpus()

    @Test fun packAlttpShowsInventoryAfterConnection() = validateAlttpConnectionCorpus()

    @Test fun packPaperMarioShowsDetailedMapMarkers() = validatePaperMarioMapCorpus()

    @Test
    fun packArchiveImportsIntoTracker() =
        runTest(timeout = 10.minutes) {
            val archives = localArchives()
            if (archives.isEmpty()) return@runTest

            val failures = buildList {
                archives.forEach { file ->
                    runCatching {
                        reportCurrentPack(file)

                        val archive = JvmZipPackageArchive(file)
                        val manifest = createWaystonePackParser().load(archive).getOrThrow()
                        val activeVariantUid = manifest.activeVariantUid()
                        val loaded =
                            LuaTrackerPackageLoader(
                                    parser = createWaystonePackParser(),
                                    runtimeLoader =
                                        LuaPackRuntimeLoader {
                                            NativeBridgeLuaPackRuntime()
                                        },
                                )
                                .load(archive, activeVariantUid)
                                .getOrThrow()
                        try {
                            val imported =
                                ImportedTrackerPackage(
                                    file =
                                        AppFileRef(file.absolutePath, file.name, file.absolutePath),
                                    loadedPackage = loaded.loadedPackage,
                                    selectedVariantUid = activeVariantUid,
                                    luaSession = loaded.luaSession,
                                )
                            verifyImport(imported, TrackerMode.PopTracker)
                        } finally {
                            loaded.luaSession.close()
                        }
                    }
                        .also { reportCorpusResult(file, "import", it.exceptionOrNull()) }
                        .onFailure { error ->
                            add("${file.name}: ${error.message ?: error::class.simpleName}")
                        }
                }
            }

            assertTrue(failures.isEmpty(), failures.joinToString(separator = "\n"))
        }

    @Test
    fun worldArchiveImportsIntoTracker() = runTest {
        val archives = localApWorldArchives()
        if (archives.isEmpty()) return@runTest

        val inspector =
            UniversalTrackerApWorldInspector(
                logger = NoOpPopLogger,
                runtimeArchipelagoVersion = UniversalTrackerPackage.RUNTIME_ARCHIPELAGO_VERSION,
                supportedContainerVersion =
                    UniversalTrackerPackage.SUPPORTED_APWORLD_CONTAINER_VERSION,
            )
        val failures = buildList {
            archives.forEach { file ->
                runCatching {
                    reportCurrentPack(file)
                    val fileRef = AppFileRef(file.absolutePath, file.name, file.absolutePath)
                    val inspected =
                        inspector.inspect(
                            archive = corpusWorldArchive(file),
                            packageId = fileRef.id,
                            packagePath = file.absolutePath,
                        )
                    val world =
                        when (inspected) {
                            is InspectionResult.Ready -> inspected.world
                            is InspectionResult.Incompatible -> error(inspected.diagnostic.message)
                        }
                    val imported = universalTrackerImportedPackage(fileRef, world)
                    check(imported.universalTrackerWorld == world)
                    check(imported.selectedVariantUid == "standard")
                    verifyImport(imported, TrackerMode.UniversalTracker)
                }
                    .also { reportCorpusResult(file, "import", it.exceptionOrNull()) }
                    .onFailure { error ->
                        add("${file.name}: ${error.message ?: error::class.simpleName}")
                    }
            }
        }

        assertTrue(failures.isEmpty(), failures.joinToString(separator = "\n"))
    }

    private suspend fun verifyImport(imported: ImportedTrackerPackage, expectedMode: TrackerMode) {
        val state =
            TrackerCombiner(
                    logger = NoOpPopLogger,
                    archipelagoInteractor = ArchipelagoInteractor(FakeArchipelagoRepository()),
                )
                .interact(flowOf(TrackerAction.PackageImported(imported)))
                .last()
        check(state.visibleError == null) { "Tracker import failed: ${state.visibleError}" }
        check(state.trackerMode == expectedMode) {
            "Expected $expectedMode, got ${state.trackerMode}"
        }
        val retained = checkNotNull(state.loadedPackage) { "Tracker lost the imported package" }
        check(
            retained.file == imported.file &&
                retained.selectedVariantUid == imported.selectedVariantUid
        ) {
            "Tracker changed the imported archive or variant"
        }
    }
}
