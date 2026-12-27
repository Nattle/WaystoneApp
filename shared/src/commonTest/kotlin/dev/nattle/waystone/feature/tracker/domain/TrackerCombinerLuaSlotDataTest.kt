package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemStage
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleTerm
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TrackerCombinerLuaSlotDataTest : TrackerCombinerTestFixture() {
    @Test
    fun luaAccessRefreshUsesSelectedSlotDataStage() = runTest {
        val runtime = RecordingPackRuntime().apply { providerCounts["dash_shuffle_none"] = 1 }
        val base = fakeImportedPackage()
        val section =
            base.loadedPackage.locations
                .single()
                .sections
                .single()
                .copy(
                    accessRules =
                        listOf(
                            RuleExpression.And(listOf(RuleTerm("^${'$'}CanAccess|Secret Chest")))
                        )
                )
        val dashShuffle =
            TrackerItem(
                id = "dash_shuffle",
                displayName = "Dash Shuffle",
                codes = setOf("dash_shuffle", "dash_shuffle_none", "dash_shuffle_unified"),
                imagePath = null,
                kind = TrackerItemKind.Progressive,
                maxQuantity = null,
                initiallyActive = false,
                stages =
                    listOf(
                        TrackerItemStage("None", setOf("dash_shuffle", "dash_shuffle_none"), null),
                        TrackerItemStage(
                            "Unified",
                            setOf("dash_shuffle", "dash_shuffle_unified"),
                            null,
                        ),
                    ),
            )
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        items = base.loadedPackage.items + dashShuffle,
                        locations =
                            listOf(
                                base.loadedPackage.locations
                                    .single()
                                    .copy(sections = listOf(section))
                            ),
                    ),
                luaSession = LuaPackSession(runtime),
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 1,
                                teamNumber = 0,
                                seed = "Seed",
                                slotData = buildJsonObject { put("dash_shuffle", 1) },
                            )
                        ),
                    )
                )
                .toList()

        assertEquals(1, runtime.providerCounts["dash_shuffle_none"])
        assertEquals(null, runtime.providerCounts["dash_shuffle_unified"])
        assertTrue(
            runtime.executedChunks.any {
                it.contains("PackSanityDispatchClear({[\"dash_shuffle\"]=1})")
            }
        )
        assertTrue("^${'$'}CanAccess|Secret Chest" in states.last().luaAccessibleRuleCodes)
    }

    @Test
    fun rawSlotDataIsDeliveredToLuaInsteadOfBeingProjectedOntoSettingsItems() = runTest {
        val runtime =
            RecordingPackRuntime().apply {
                providerBackedCodes += "include_goldens"
                stringResults["PackSanityArchipelagoItemCodes"] = "include_goldens"
            }
        val base = fakeImportedPackage()
        val includeGoldens =
            TrackerItem(
                id = "include_goldens",
                displayName = "Include Goldens",
                codes = setOf("include_goldens"),
                imagePath = null,
                kind = TrackerItemKind.Toggle,
                maxQuantity = null,
                initiallyActive = false,
                baseCodes = setOf("include_goldens"),
            )
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        items = base.loadedPackage.items + includeGoldens,
                        locations =
                            listOf(
                                base.loadedPackage.locations
                                    .single()
                                    .copy(
                                        visibilityRules =
                                            listOf(
                                                RuleExpression.And(
                                                    listOf(RuleTerm("include_goldens"))
                                                )
                                            )
                                    )
                            ),
                        packSettingsLayoutRows = listOf(listOf("include_goldens")),
                    ),
                luaSession = LuaPackSession(runtime),
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 1,
                                teamNumber = 0,
                                seed = "Seed",
                                slotData = buildJsonObject { put("include_goldens", 0) },
                            )
                        ),
                    )
                )
                .toList()
        val content = TrackerReducer().reduce(states.last()).contentState
        val goldenSetting =
            content.itemGroups
                .flatMap { it.rows.flatten() }
                .single {
                    it.id == "include_goldens"
                }

        assertEquals(0, runtime.providerCounts["include_goldens"])
        assertTrue(content.markers.isEmpty())
        assertTrue(goldenSetting.isPackSetting)
        assertTrue(
            runtime.executedChunks.any {
                it.contains("PackSanityDispatchClear({[\"include_goldens\"]=0})")
            }
        )
    }

    @Test
    fun routesMarioAndLuigiNonmatchingSlotDataKeyThroughLuaClearHandler() = runTest {
        val runtime =
            RecordingPackRuntime().apply {
                providerBackedCodes += "bowsers_skip_on"
                stringResults["PackSanityArchipelagoItemCodes"] = "bowsers_skip_on"
                stringResults["PackSanityItemStates"] = "castle_skip\u001E1\u001E1\u001E0"
            }
        val base = fakeImportedPackage()
        val localSetting =
            TrackerItem(
                id = "castle_skip",
                displayName = "Bowser's Castle",
                codes = setOf("castle_skip", "bowsers_skip_off", "bowsers_skip_on"),
                imagePath = null,
                kind = TrackerItemKind.Progressive,
                maxQuantity = null,
                initiallyActive = false,
                stages =
                    listOf(
                        TrackerItemStage("Not skipped", setOf("bowsers_skip_off"), null),
                        TrackerItemStage("Skipped", setOf("bowsers_skip_on"), null),
                    ),
            )
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        items = base.loadedPackage.items + localSetting,
                        packSettingsLayoutRows = listOf(listOf("castle_skip")),
                    ),
                luaSession = LuaPackSession(runtime),
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 1,
                                teamNumber = 0,
                                seed = "Seed",
                                slotData = buildJsonObject { put("CastleSkip", 1) },
                            )
                        ),
                        TrackerAction.AdvancePackSetting("castle_skip"),
                    )
                )
                .toList()
        val setting =
            TrackerReducer()
                .reduce(states.last())
                .contentState
                .itemGroups
                .flatMap { it.rows.flatten() }
                .single { it.id == "castle_skip" }

        assertEquals(0, runtime.providerCounts["bowsers_skip_on"])
        assertTrue(setting.isPackSetting)
        assertTrue(setting.isActive)
        assertTrue(
            runtime.executedChunks.any {
                it.contains("PackSanityDispatchClear({[\"CastleSkip\"]=1})")
            }
        )
        assertTrue(
            runtime.executedChunks.any { it.contains("PackSanityChangeItemState(\"castle_skip\"") }
        )
    }

    @Test
    fun luaAccessRefreshDoesNotMaskMutablePackDefaultsWithHostProviders() = runTest {
        val runtime = RecordingPackRuntime()
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))

        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(imported),
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.ItemReceived(0, 1, "Laurels", 1)
                    ),
                )
            )
            .toList()

        assertEquals(1, runtime.providerCounts["dash"])
        assertEquals(
            listOf("dash" to 1),
            runtime.providerCountUpdates.filter { it.first == "dash" },
        )
    }
}
