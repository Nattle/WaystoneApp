package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import dev.nattle.waystone.feature.archipelago.data.FakeArchipelagoRepository
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerAction
import dev.nattle.waystone.feature.tracker.domain.TrackerCombiner
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import java.io.File
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

internal fun validatePaperMarioMapCorpus() =
    runTest(timeout = 10.minutes) {
        val file = File(localPacksDirectory(), "pmr-tracker-1.2.31.zip")
        if (!file.isFile) return@runTest

        val loaded =
            LuaTrackerPackageLoader(
                    parser = createWaystonePackParser(),
                    runtimeLoader =
                        LuaPackRuntimeLoader {
                            NativeBridgeLuaPackRuntime()
                        },
                )
                .load(JvmZipPackageArchive(file), "Map_Tracker_S")
                .getOrThrow()
        try {
            check(
                loaded.loadedPackage.locations.any {
                    it.sourcePath == "locations/DryDryDesert.json"
                }
            )
            check(
                loaded.loadedPackage.locations.any {
                    it.sourcePath == "locations/FlowerFields.json"
                }
            )
            check(loaded.loadedPackage.maps.any { it.name == "dry_dry_desert" })
            check(loaded.loadedPackage.maps.any { it.name == "flower_fields" })
            check(loaded.loadedPackage.items.any { "spirit_requirements" in it.baseCodes })
            check(loaded.luaSession.providerCountForCode("ch2_lcl") == 1)
            val chapterTwoVisibility = loaded.luaSession.evaluateAccessRuleValue("\$ch2Required")
            check(chapterTwoVisibility == 1) {
                "Expected \$ch2Required to be visible initially; errors=" +
                    loaded.luaSession.drainCallbackErrors()
            }

            val imported =
                ImportedTrackerPackage(
                    file = AppFileRef(file.absolutePath, file.name, file.absolutePath),
                    loadedPackage = loaded.loadedPackage,
                    selectedVariantUid = "Map_Tracker_S",
                    luaSession = loaded.luaSession,
                )
            val state =
                TrackerCombiner(
                        logger = NoOpPopLogger,
                        archipelagoInteractor = ArchipelagoInteractor(FakeArchipelagoRepository()),
                    )
                    .interact(flowOf(TrackerAction.PackageImported(imported)))
                    .toList()
                    .last()
            check(state.luaRuleValues["\$ch2Required"] == 1) {
                "Expected \$ch2Required to be visible initially; values=${state.luaRuleValues}"
            }
            val reducer = TrackerReducer()
            check(
                reducer
                    .reduce(state.copy(selectedMapName = "dry_dry_desert"))
                    .contentState
                    .markers
                    .isNotEmpty()
            ) {
                "Dry Dry Desert should render its registered checks."
            }
            check(
                reducer
                    .reduce(state.copy(selectedMapName = "flower_fields"))
                    .contentState
                    .markers
                    .isNotEmpty()
            ) {
                "Flower Fields should render its registered checks."
            }
        } finally {
            loaded.luaSession.close()
        }
    }
