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
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerCombiner
import dev.nattle.waystone.feature.tracker.domain.TrackerDomainState
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import java.io.File
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assume.assumeNotNull
import org.junit.Test

/**
 * Explicit original-archive regression: WAYSTONE_POPTRACKER_ARCHIVE points to ww-poptracker v1.3.0.
 * Not a corpus run.
 */
class ExternalPopTracker036ArchiveTest {
    @Test
    fun visitedAndVanillaEntrancesAndExitsFollowPackCompletion() = runBlocking {
        val archivePath = System.getenv("WAYSTONE_POPTRACKER_ARCHIVE")
        assumeNotNull(archivePath)
        val path = checkNotNull(archivePath)
        val logger = NoOpPopLogger
        val archive = JvmZipPackageArchive(File(path))
        val loaded =
            LuaTrackerPackageLoader(
                    createWaystonePackParser(logger = logger),
                    LuaPackRuntimeLoader { NativeBridgeLuaPackRuntime() },
                )
                .load(archive, "variant_entrance_rando")
                .getOrThrow()
        val imported =
            ImportedTrackerPackage(
                file = AppFileRef(path, File(path).name, path),
                loadedPackage = loaded.loadedPackage,
                selectedVariantUid = "variant_entrance_rando",
                luaSession = loaded.luaSession,
                luaPackageResolver = loaded.resolver,
            )
        try {
            val slotData =
                Json.parseToJsonElement(
                    """{
                "randomize_dungeon_entrances":0,"randomize_miniboss_entrances":0,
                "randomize_boss_entrances":0,"randomize_secret_cave_inner_entrances":0,
                "randomize_fairy_fountain_entrances":0,"randomize_secret_cave_entrances":1,
                "entrances":{"Secret Cave Entrance on Outset Island":"Bomb Island Secret Cave"}
            }"""
                )
            val connected = ArchipelagoEvent.Connected(1, 0, "entrance-probe", slotData)
            val visited =
                ArchipelagoEvent.Retrieved(
                    "tww_visited_stages_1",
                    Json.parseToJsonElement("""{"Cave01":true}"""),
                )
            val events =
                listOf(
                    connected,
                    visited,
                    ArchipelagoEvent.Clear(slotData),
                    visited,
                    ArchipelagoEvent.Disconnected,
                    connected,
                    visited,
                )
            val phases =
                listOf(
                    "connected",
                    "visited",
                    "reset",
                    "revisited",
                    "disconnected",
                    "reconnected",
                    "restored",
                )
            val states = mutableMapOf<String, TrackerDomainState>()
            var phase = "import"
            // Flow emissions are processed in order. Keep the final snapshot for each action;
            // Connected may also emit an intermediate preview before the Lua refresh.
            TrackerCombiner(logger, ArchipelagoInteractor(FakeArchipelagoRepository()))
                .interact(
                    flow {
                        emit(TrackerAction.PackageImported(imported))
                        phases.zip(events).forEach { (name, event) ->
                            phase = name
                            emit(TrackerAction.ArchipelagoEventReceived(event))
                        }
                    }
                )
                .onEach { states[phase] = it }
                .toList()
            assertEquals(phases.toSet() + "import", states.keys)
            fun marker(phase: String, map: String, label: String) =
                TrackerReducer()
                    .reduce(states.getValue(phase).copy(selectedMapName = map))
                    .contentState
                    .markers
                    .single { it.label == label }
            val entrance = "Secret Cave Entrance on Outset Island"
            val exit = "Bomb Island Secret Cave"
            for (phaseName in
                listOf("connected", "visited", "reset", "revisited", "reconnected", "restored")) {
                assertNull(states.getValue(phaseName).visibleError)
                val assigned = phaseName in setOf("visited", "revisited", "restored")
                assertEquals(
                    assigned,
                    marker(phaseName, "entrances", entrance).state ==
                        TrackerCheckStateViewState.Complete,
                )
                assertEquals(
                    assigned,
                    marker(phaseName, "exits", exit).state == TrackerCheckStateViewState.Complete,
                )
                assertEquals(
                    TrackerCheckStateViewState.Complete,
                    marker(phaseName, "entrances", "Dungeon Entrance on Dragon Roost Island").state,
                )
                assertFalse(
                    marker(phaseName, "entrances", "Secret Cave Entrance on Dragon Roost Island")
                        .state == TrackerCheckStateViewState.Complete
                )
                logger.info(
                    "Wind Waker entrance probe: phase=$phaseName, assigned=$assigned; entrance, exit, vanilla and unvisited markers verified"
                )
            }
        } finally {
            imported.luaSession?.close()
        }
    }
}
