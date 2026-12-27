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
import dev.nattle.waystone.feature.tracker.domain.TrackerInteractionAction
import dev.nattle.waystone.feature.tracker.domain.TrackerPackSettingControl
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue

internal fun validateEmeraldInventoryCorpus() =
    runTest(timeout = 2.minutes) {
        val file = File(localPacksDirectory(), "Archipelago-Emerald-AP-Tracker-v.2.1.1.zip")
        assumeTrue("Original Emerald v2.1.1 archive is required: $file", file.isFile)
        val loaded =
            LuaTrackerPackageLoader(
                    parser = createWaystonePackParser(logger = NoOpPopLogger),
                    runtimeLoader = LuaPackRuntimeLoader { NativeBridgeLuaPackRuntime() },
                )
                .load(JvmZipPackageArchive(file), "standard")
                .getOrThrow()
        try {
            val groups = loaded.loadedPackage.itemLayoutGroups
            assertEquals(listOf("Items", "Events"), groups.take(2).map { it.title })
            assertTrue(groups.take(2).all { it.grid == null && it.tabGroupId == null })
            assertEquals(5, groups.first().rows.size)
            assertTrue(groups.first().rows.flatten().containsAll(listOf("hm01_cut", "super_rod")))
            val pages = groups.filter { it.grid != null }
            assertEquals(3, pages.size)
            assertEquals(151, pages.first().grid!!.cells.count { it.code.isNotBlank() })
            assertTrue(pages.first().grid!!.cells.any { it.code == "bulbasaur" })
            val imported =
                ImportedTrackerPackage(
                    file = AppFileRef(file.absolutePath, file.name, file.absolutePath),
                    loadedPackage = loaded.loadedPackage,
                    selectedVariantUid = "standard",
                    luaSession = loaded.luaSession,
                )
            val cave = loaded.loadedPackage.items.first { "terra_cave_setting" in it.codes }
            val marine = loaded.loadedPackage.items.first { "marine_cave_setting" in it.codes }
            val states =
                TrackerCombiner(
                        logger = NoOpPopLogger,
                        archipelagoInteractor = ArchipelagoInteractor(FakeArchipelagoRepository()),
                    )
                    .interact(
                        flowOf(
                            TrackerAction.PackageImported(imported),
                            TrackerAction.ChangeItemState(
                                cave.id,
                                TrackerInteractionAction.Primary,
                            ),
                            TrackerAction.ChangeItemState(
                                cave.id,
                                TrackerInteractionAction.Secondary,
                            ),
                            TrackerAction.ChangeItemState(
                                cave.id,
                                TrackerInteractionAction.Secondary,
                            ),
                        )
                    )
                    .toList()
            assertNull(states.firstOrNull { it.packProtection != null }?.packProtection)
            assertTrue(
                states.none { it.visibleError != null },
                "Tracker errors: ${states.mapNotNull { it.visibleError }}",
            )
            val content = TrackerReducer().reduce(states.last()).contentState
            val caveViews =
                states
                    .map {
                        TrackerReducer().reduce(it).contentState.itemRows.flatten().firstOrNull {
                            item ->
                            item.id == cave.id
                        }
                    }
                    .filterNotNull()
                    .map { it.label }
                    .distinct()
            assertTrue(
                caveViews.containsAll(
                    listOf(
                        "Terra Cave Location - Unknown",
                        "Terra Cave Location - Route 114",
                        "Terra Cave Location - Route 118",
                    )
                ),
                "Observed cave labels: $caveViews; states: ${states.map { Triple(it.lastActionLabel, it.visibleError, it.packProtection) }}",
            )
            assertTrue(
                states.none {
                    it.connectionStatus ==
                        dev.nattle.waystone.feature.tracker.domain.TrackerConnectionStatus.Connected
                }
            )
            for (id in listOf(cave.id, marine.id)) {
                val view = content.itemRows.flatten().first { it.id == id }
                assertEquals(TrackerPackSettingControl.Stage, view.packSettingControl)
                assertTrue(view.packSettingCanIncrease && view.packSettingCanDecrease)
            }
            assertEquals("hm01_cut", content.itemGroups.first().rows.first().first().id)
            assertTrue(
                content.itemGroups
                    .first()
                    .rows
                    .flatten()
                    .first { it.id == "hm01_cut" }
                    .canToggleActiveState
            )
            assertEquals(
                151,
                content.itemGroups.first { it.grid != null }.grid!!.cells.count { it.item != null },
            )
        } finally {
            loaded.luaSession.close()
        }
    }
