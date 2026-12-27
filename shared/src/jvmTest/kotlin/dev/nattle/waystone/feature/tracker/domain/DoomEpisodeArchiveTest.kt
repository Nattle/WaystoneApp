package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.packruntime.data.NativeBridgeLuaPackRuntime
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Assume.assumeNotNull

/** Explicit single-archive test; does not discover the local corpus. */
class DoomEpisodeArchiveTest : TrackerCombinerTestFixture() {
    @Test
    fun episodeControlsRefreshMapsAndItemsAcrossEveryCombination() = runBlocking {
        val archivePath = System.getenv("WAYSTONE_DOOM_ARCHIVE")
        assumeNotNull(archivePath)
        val runtimes = mutableListOf<NativeBridgeLuaPackRuntime>()
        try {
            val archive = JvmZipPackageArchive(File(checkNotNull(archivePath)))
            val episodeCodes =
                (1..4).associateWith { episode ->
                    val source =
                        assertNotNull(
                            archive.readText(
                                "layouts/Key and level/Episode $episode.json",
                                "standard",
                            )
                        )
                    Regex("e${episode}m[1-9]_(?:access|blue|yellow|red)")
                        .findAll(source)
                        .map { it.value }
                        .toSet()
                        .also {
                            assertEquals(
                                9,
                                it.count { code -> code.endsWith("_access") },
                                "episode $episode level count",
                            )
                        }
                }
            val loaded =
                LuaTrackerPackageLoader(
                        createWaystonePackParser(),
                        LuaPackRuntimeLoader {
                            NativeBridgeLuaPackRuntime().also { runtimes += it }
                        },
                    )
                    .load(archive, "standard")
                    .getOrThrow()
            val imported =
                ImportedTrackerPackage(
                    file = AppFileRef("doom.zip", "doom.zip", archivePath),
                    loadedPackage = loaded.loadedPackage,
                    selectedVariantUid = "standard",
                    luaSession = loaded.luaSession,
                    luaRegistrations = loaded.registrations,
                    luaPackageResolver = loaded.resolver,
                )
            val masks = (0..15).map { 15 xor (it xor (it shr 1)) }
            val actions = buildList {
                add(TrackerAction.PackageImported(imported))
                add(
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.Connected(1, 0, "offline-test", JsonObject(emptyMap()))
                    )
                )
                add(
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.ItemReceived(0, 350000, "Hangar", 1)
                    )
                )
                add(TrackerAction.SelectMap("e1m1"))
                masks.zipWithNext().forEach { (before, after) ->
                    val episode = Integer.numberOfTrailingZeros(before xor after) + 1
                    add(
                        TrackerAction.ChangeItemState(
                            "ep$episode",
                            TrackerInteractionAction.Primary,
                        )
                    )
                }
                add(TrackerAction.ChangeItemState("ep1", TrackerInteractionAction.Primary))
                add(TrackerAction.ChangeItemState("ep1", TrackerInteractionAction.Primary))
                add(TrackerAction.ArchipelagoEventReceived(ArchipelagoEvent.Connecting))
                add(
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.Connected(1, 0, "offline-test", JsonObject(emptyMap()))
                    )
                )
                add(
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.ItemReceived(0, 350000, "Hangar", 1)
                    )
                )
            }
            val states = combiner.interact(actions.asFlow()).toList()
            fun mask(state: TrackerDomainState): Int? {
                val stages =
                    (1..4).map { state.luaItemStates["ep$it"]?.currentStage ?: return null }
                return stages.foldIndexed(0) { index, value, stage -> value or (stage shl index) }
            }
            fun names(options: List<TrackerMapOptionViewState>): List<String> = options.flatMap {
                listOfNotNull(it.name) + names(it.children)
            }
            for (expectedMask in masks) {
                val state =
                    assertNotNull(
                        states.lastOrNull { mask(it) == expectedMask },
                        "mask $expectedMask",
                    )
                val view = TrackerReducer().reduce(state).contentState
                val expectedMaps =
                    listOf("overworld") +
                        (1..4).flatMap { ep ->
                            if (expectedMask and (1 shl (ep - 1)) == 0) emptyList()
                            else (1..9).map { level -> "e${ep}m$level" }
                        }
                assertEquals(
                    expectedMaps.toSet(),
                    names(view.mapOptions).toSet(),
                    "maps mask $expectedMask",
                )
                assertEquals(
                    true,
                    state.selectedMapName == null || state.selectedMapName in expectedMaps,
                    "selected map mask $expectedMask",
                )
                assertEquals(
                    names(view.mapOptions).size,
                    names(view.mapOptions).distinct().size,
                    "duplicate maps mask $expectedMask",
                )
                val codes =
                    view.itemGroups.flatMap { group ->
                        group.grid?.cells?.mapNotNull { it.item?.id }
                            ?: group.rows.flatten().map { it.id }
                    }
                for (ep in 1..4) {
                    val enabled = expectedMask and (1 shl (ep - 1)) != 0
                    for (code in episodeCodes.getValue(ep)) {
                        assertEquals(enabled, code in codes, "control $code mask $expectedMask")
                    }
                    assertEquals(
                        expectedMask and (1 shl (ep - 1)) != 0,
                        "e${ep}m1_access" in codes,
                        "items mask $expectedMask episode $ep",
                    )
                    val key = listOf("e1m3_blue", "e2m1_blue", "e3m2_blue", "e4m1_blue")[ep - 1]
                    assertEquals(
                        expectedMask and (1 shl (ep - 1)) != 0,
                        key in codes,
                        "key mask $expectedMask episode $ep",
                    )
                }
                assertEquals(
                    true,
                    state.luaItemStates["e1m1_access"]?.active,
                    "retained inventory mask $expectedMask",
                )
            }
        } finally {
            runtimes.forEach { it.close() }
        }
    }
}
