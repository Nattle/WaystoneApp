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
import dev.nattle.waystone.feature.universaltracker.domain.universalTrackerImportedPackage
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

/**
 * Exercises locally downloaded packs without making them part of the test fixtures.
 *
 * ZIPs and APWorlds in the repository's ignored `packs/` directory are loaded when present. With no
 * local packs, including in CI, these tests intentionally have nothing to verify.
 */
class LocalPacksCorpusTest {
    @Test
    fun emeraldInventoryPrecedesPokedexAndKeepsOrdinaryRendering() =
        validateEmeraldInventoryCorpus()

    @Test fun entranceHeavyPacksBootTheirPackOwnedVariants() = validateEntrancePackCorpus()

    @Test fun alttpBetaAcceptsAnArchipelagoConnectionSnapshot() = validateAlttpConnectionCorpus()

    @Test fun paperMarioMapTrackerRegistersAllDetailedMapLocations() = validatePaperMarioMapCorpus()

    @Test
    fun everyLocalPackLoadsUsingItsActiveVariant() =
        runTest(timeout = 10.minutes) {
            val archives = localArchives()
            if (archives.isEmpty()) return@runTest

            val failures = buildList {
                archives.forEach { file ->
                    runCatching {
                        reportCurrentPack(file)
                        val archive = JvmZipPackageArchive(file)
                        val manifest = createWaystonePackParser().load(archive).getOrThrow()
                        val activeVariantUid =
                            manifest.pack.variants.firstOrNull { it.uid == "standard" }?.uid
                                ?: manifest.pack.variants.firstOrNull()?.uid
                                ?: "standard"
                        createWaystonePackParser()
                            .load(archive, variantUid = activeVariantUid)
                            .getOrThrow()
                    }
                        .also { reportCorpusResult(file, "parse", it.exceptionOrNull()) }
                        .onFailure { error ->
                            add("${file.name}: ${error.message ?: error::class.simpleName}")
                        }
                }
            }

            assertTrue(failures.isEmpty(), failures.joinToString(separator = "\n"))
        }

    @Test
    fun everyLocalPackBootsLuaAndSnapshotsRuntimeState() =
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
                        val imported =
                            ImportedTrackerPackage(
                                file = AppFileRef(file.absolutePath, file.name, file.absolutePath),
                                loadedPackage = loaded.loadedPackage,
                                selectedVariantUid = activeVariantUid,
                                luaSession = loaded.luaSession,
                            )
                        val states =
                            TrackerCombiner(
                                    logger = NoOpPopLogger,
                                    archipelagoInteractor =
                                        ArchipelagoInteractor(FakeArchipelagoRepository()),
                                )
                                .interact(flowOf(TrackerAction.PackageImported(imported)))
                                .toList()
                        check(states.last().visibleError == null) {
                            "Tracker import failed: ${states.last().visibleError}"
                        }
                        // Rule callbacks may legitimately need server slot data or a pack
                        // option before they can evaluate. The corpus contract is that a pack
                        // starts and produces runtime state, not that every optional rule is
                        // evaluable in the empty local test state.
                    }
                        .also { reportCorpusResult(file, "lua", it.exceptionOrNull()) }
                        .onFailure { error ->
                            add("${file.name}: ${error.message ?: error::class.simpleName}")
                        }
                }
            }

            assertTrue(failures.isEmpty(), failures.joinToString(separator = "\n"))
        }

    @Test
    fun everyLocalApWorldInspectsAndBuildsImportedPackage() = runTest {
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
                }
                    .also { reportCorpusResult(file, "import", it.exceptionOrNull()) }
                    .onFailure { error ->
                        add("${file.name}: ${error.message ?: error::class.simpleName}")
                    }
            }
        }

        assertTrue(failures.isEmpty(), failures.joinToString(separator = "\n"))
    }
}
