package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import dev.nattle.waystone.feature.archipelago.data.FakeArchipelagoRepository
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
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
import kotlinx.serialization.json.JsonObject

internal fun validateAlttpConnectionCorpus() =
    runTest(timeout = 10.minutes) {
        val file =
            System.getenv("ALTTP_BETA_PACK_PATH")?.let(::File)
                ?: File(localPacksDirectory(), "alttp-ap-tracker-v0.5.2-beta-10.zip")
        if (!file.isFile) return@runTest
        val archive = JvmZipPackageArchive(file)
        val variant = "Map Tracker - AP"
        val loaded =
            LuaTrackerPackageLoader(
                    parser = createWaystonePackParser(),
                    runtimeLoader =
                        LuaPackRuntimeLoader {
                            NativeBridgeLuaPackRuntime()
                        },
                )
                .load(archive, variant)
                .getOrThrow()
        try {
            val imported =
                ImportedTrackerPackage(
                    file = AppFileRef(file.absolutePath, file.name, file.absolutePath),
                    loadedPackage = loaded.loadedPackage,
                    selectedVariantUid = variant,
                    luaSession = loaded.luaSession,
                )
            val states =
                TrackerCombiner(
                        logger = NoOpPopLogger,
                        archipelagoInteractor = ArchipelagoInteractor(FakeArchipelagoRepository()),
                    )
                    .interact(
                        flowOf(
                            TrackerAction.PackageImported(imported),
                            TrackerAction.ArchipelagoEventReceived(
                                ArchipelagoEvent.Connected(
                                    playerNumber = 1,
                                    teamNumber = 0,
                                    seed = "test",
                                    slotData = JsonObject(emptyMap()),
                                    missingLocationIds = (1L..10L).toSet(),
                                )
                            ),
                        )
                    )
                    .toList()
            check(states.last().visibleError == null) { states.last().visibleError.orEmpty() }
            val content = TrackerReducer().reduce(states.last()).contentState
            check(content.mapOptions.none { it.label == "Tracker" })
            check(content.itemGroups.first().grid == null) {
                "Ordinary ALttP inventory must use the inventory renderer."
            }
            if (loaded.loadedPackage.pack.packageVersion == "0.5.2-beta10") {
                val table = content.itemGroups.first { it.tabTitle == "Row 1&2" }.grid!!
                check(table.cells.any { it.item?.id == "enemy_0" && it.item.imagePath != null }) {
                    "The damage table's Lua-created enemy header must resolve to its pack icon."
                }
                val header = table.cells.first { it.item?.id == "enemy_0" }.item!!
                check(archive.readBytes(checkNotNull(header.imagePath), variant) != null) {
                    "The enemy header asset must load from the real archive, including path case."
                }
                check(table.cells.any { it.item == null }) {
                    "Blank table cells must retain their positions."
                }
                check(table.frozenColumnsWidth > 0 && table.frozenRowsHeight > 0)
            }
        } finally {
            loaded.luaSession.close()
        }
    }
