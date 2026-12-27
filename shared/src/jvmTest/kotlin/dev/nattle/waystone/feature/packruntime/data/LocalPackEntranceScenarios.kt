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
import dev.nattle.waystone.feature.tracker.domain.TrackerPackSettingControl
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

internal fun validateEntrancePackCorpus() =
    runTest(timeout = 2.minutes) {
        val cases =
            listOf(
                "ww-poptracker-1.3.0.zip" to "variant_entrance_rando",
                "LaMulana2AP-PopTracker.v1.5.2.zip" to "var_0er",
            )
        cases.forEach { (name, variant) ->
            val file = File(localPacksDirectory(), name)
            if (!file.isFile) return@forEach
            val loaded =
                LuaTrackerPackageLoader(
                        parser = createWaystonePackParser(),
                        runtimeLoader =
                            LuaPackRuntimeLoader {
                                NativeBridgeLuaPackRuntime()
                            },
                    )
                    .load(JvmZipPackageArchive(file), variant)
                    .getOrThrow()
            try {
                if (variant == "variant_entrance_rando") {
                    loaded.luaSession.updateArchipelagoIdentity(
                        playerNumber = 1,
                        teamNumber = 0,
                        seed = "local-entrance-test",
                        playerAliases = emptyMap(),
                        playerGames = emptyMap(),
                        missingLocationIds = null,
                        checkedLocationIds = null,
                    )
                    loaded.luaSession.dispatchClear(
                        Json.parseToJsonElement(
                            """{"randomize_secret_cave_entrances": 1, "entrances": {"Secret Cave Entrance on Outset Island": "Bomb Island Secret Cave"}}"""
                        )
                    )
                    assertTrue(
                        "Bomb Island Secret Cave" !in
                            loaded.luaSession
                                .hostedItems(setOf("Secret Cave Entrance on Outset Island"))
                                .getValue("Secret Cave Entrance on Outset Island")
                                .name
                    )
                    loaded.luaSession.dispatchRetrieved(
                        "tww_visited_stages_1",
                        Json.parseToJsonElement("""{"Cave01": true}"""),
                    )
                }
                val imported =
                    ImportedTrackerPackage(
                        AppFileRef(file.absolutePath, file.name, file.absolutePath),
                        loaded.loadedPackage,
                        selectedVariantUid = variant,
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
                val content = TrackerReducer().reduce(states.last()).contentState
                val entranceRows =
                    content.itemGroups
                        .flatMap { group -> group.rows.flatten() }
                        .filter { item ->
                            item.id.startsWith("er_") || item.label.contains("Entrance")
                        }
                assertTrue(states.last().visibleError == null)
                assertTrue(content.itemGroups.isNotEmpty() || content.mapOptions.isNotEmpty())
                if (variant == "variant_entrance_rando") {
                    val entranceGroup = content.mapOptions.single { it.label == "Entrances" }
                    assertTrue(entranceGroup.children.isNotEmpty())
                    val entranceMap =
                        TrackerReducer()
                            .reduce(states.last().copy(selectedMapName = "entrances"))
                            .contentState
                    assertTrue(entranceMap.mapImage?.path?.endsWith("entrances_chart.png") == true)
                    val hostedItems =
                        entranceMap.markers.flatMap { marker ->
                            marker.hostedItemGroups.flatMap { it.items }
                        }
                    assertEquals(44, hostedItems.size)
                    assertTrue(
                        hostedItems.any {
                            it.label ==
                                "Secret Cave Entrance on Outset Island -> Bomb Island Secret Cave" &&
                                it.overlayText?.contains("Bomb Island") == true
                        }
                    )
                    assertTrue(hostedItems.any { it.imagePath != null })
                } else {
                    assertTrue(entranceRows.size >= 100)
                    val revealEntrances =
                        content.itemGroups
                            .single { it.isPackSettings }
                            .rows
                            .flatten()
                            .single { it.id == "setting_reveal_entrances" }
                    assertEquals("Reveal Entrances", revealEntrances.label)
                    assertEquals(
                        TrackerPackSettingControl.Toggle,
                        revealEntrances.packSettingControl,
                    )
                    assertTrue(!content.itemGroups.first().isPackSettings)
                }
            } finally {
                loaded.luaSession.close()
            }
        }
    }
