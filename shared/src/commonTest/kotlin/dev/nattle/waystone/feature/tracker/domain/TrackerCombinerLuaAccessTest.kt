package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerVariant
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleTerm
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TrackerCombinerLuaAccessTest : TrackerCombinerTestFixture() {
    @Test
    fun evaluatesApLuaAccessRulesBeforeConnection() = runTest {
        val runtime = RecordingPackRuntime()
        val base = fakeImportedPackage()
        val luaRule = RuleExpression.And(listOf(RuleTerm("^${'$'}CanAccess|Secret Chest")))
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        pack =
                            base.loadedPackage.pack.copy(
                                variants =
                                    listOf(TrackerVariant("standard", "Standard", setOf("ap")))
                            ),
                        locations =
                            listOf(
                                base.loadedPackage.locations
                                    .single()
                                    .copy(
                                        sections =
                                            listOf(
                                                base.loadedPackage.locations
                                                    .single()
                                                    .sections
                                                    .single()
                                                    .copy(accessRules = listOf(luaRule))
                                            )
                                    )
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
                            ArchipelagoEvent.ItemReceived(0, 1, "Laurels", 1)
                        ),
                    )
                )
                .toList()
                .filterNot { it.isPackageLoading }

        assertTrue("^${'$'}CanAccess|Secret Chest" in states[1].luaRuleValues)
        assertTrue("^${'$'}CanAccess|Secret Chest" in states.last().luaRuleValues)
        assertTrue(runtime.integerCalls.any { it.first == "PackSanityEvaluateRule" })
    }

    @Test
    fun tunicHolyCrossStaysUnavailableUntilShuffledPagesAreReceived() = runTest {
        val runtime = RecordingPackRuntime().apply { providerBackedCodes += "cross" }
        val base = fakeImportedPackage()
        val crossRule = RuleExpression.And(listOf(RuleTerm("cross")))
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        items =
                            listOf(
                                TrackerItem(
                                    "cross",
                                    "Holy Cross",
                                    setOf("cross"),
                                    null,
                                    TrackerItemKind.Toggle,
                                    null,
                                    true,
                                )
                            ),
                        locations =
                            listOf(
                                base.loadedPackage.locations
                                    .single()
                                    .copy(
                                        sections =
                                            listOf(
                                                base.loadedPackage.locations
                                                    .single()
                                                    .sections
                                                    .single()
                                                    .copy(accessRules = listOf(crossRule))
                                            )
                                    )
                            ),
                        archipelagoItemCodesById = mapOf(509342523L to setOf("cross")),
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
                                playerNumber = 4,
                                teamNumber = 0,
                                seed = "Seed",
                                slotData = buildJsonObject { put("ability_shuffling", 1) },
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(
                                0,
                                509342523,
                                "Pages 42-43 (Holy Cross)",
                                4,
                            )
                        ),
                    )
                )
                .toList()

        assertFalse("cross" in states[1].luaAccessibleRuleCodes)
        assertFalse("cross" in states[2].luaAccessibleRuleCodes)
        assertTrue("cross" in states.last().luaAccessibleRuleCodes)
        assertEquals(
            TrackerCheckStateViewState.Unavailable,
            TrackerReducer()
                .reduce(states[2])
                .contentState
                .markers
                .single()
                .segments
                .single()
                .state,
        )
        assertEquals(
            TrackerCheckStateViewState.Available,
            TrackerReducer()
                .reduce(states.last())
                .contentState
                .markers
                .single()
                .segments
                .single()
                .state,
        )
        assertEquals(
            listOf("cross" to 0, "cross" to 1),
            runtime.providerCountUpdates.filter { it.first == "cross" },
        )
    }

    @Test
    fun runtimeArchipelagoMappingsStartInactiveWithoutMaskingPackOnlyDefaults() = runTest {
        val runtime =
            RecordingPackRuntime().apply {
                providerBackedCodes += setOf("server_item", "pack_default")
                providerCounts["server_item"] = 1
                providerCounts["pack_default"] = 1
                stringResults["PackSanityArchipelagoItemCodes"] = "server_item"
            }
        val base = fakeImportedPackage()
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        locations =
                            listOf(
                                base.loadedPackage.locations
                                    .single()
                                    .copy(
                                        sections =
                                            listOf(
                                                base.loadedPackage.locations
                                                    .single()
                                                    .sections
                                                    .single()
                                                    .copy(
                                                        accessRules =
                                                            listOf(
                                                                RuleExpression.And(
                                                                    listOf(
                                                                        RuleTerm("server_item"),
                                                                        RuleTerm("pack_default"),
                                                                    )
                                                                )
                                                            )
                                                    )
                                            )
                                    )
                            ),
                        archipelagoItemCodesById = emptyMap(),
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
                                slotData = buildJsonObject {},
                            )
                        ),
                    )
                )
                .toList()
                .filterNot { it.isPackageLoading }

        assertEquals(1, states[1].luaRuleValues["server_item"])
        assertEquals(0, states.last().luaRuleValues["server_item"])
        assertEquals(1, states.last().luaRuleValues["pack_default"])
        assertEquals(listOf("server_item" to 0), runtime.providerCountUpdates)
    }

    @Test
    fun luaAccessRefreshIncludesDerivedProviderCodesUsedByJsonRules() = runTest {
        val runtime =
            RecordingPackRuntime().apply {
                integerResults["PackSanityProviderCountForRule" to "TreesTotal"] = 3
            }
        val base = fakeImportedPackage()
        val section =
            base.loadedPackage.locations
                .single()
                .sections
                .single()
                .copy(
                    accessRules =
                        listOf(
                            RuleExpression.And(listOf(RuleTerm("TreesTotal", requiredQuantity = 2)))
                        )
                )
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        locations =
                            listOf(
                                base.loadedPackage.locations
                                    .single()
                                    .copy(sections = listOf(section))
                            )
                    ),
                luaSession = LuaPackSession(runtime),
            )

        val states = combiner.interact(flowOf(TrackerAction.PackageImported(imported))).toList()

        assertEquals(3, states.last().luaRuleValues["TreesTotal"])
        assertTrue("PackSanityProviderCountForRule" to "TreesTotal" in runtime.integerCalls)
    }
}
