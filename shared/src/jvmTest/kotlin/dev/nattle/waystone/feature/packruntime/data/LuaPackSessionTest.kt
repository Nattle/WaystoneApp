package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.LuaArchipelagoCommand
import dev.nattle.packsanity.feature.packruntime.data.LuaItemState
import dev.nattle.packsanity.feature.packruntime.data.LuaLocationState
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class LuaPackSessionTest : LuaPackRuntimeTestFixture() {
    @Test
    fun failedStageDiscardsNotificationsAndClearsStaging() {
        val runtime = RecordingLuaPackRuntime()
        val session = LuaPackSession(runtime)
        runtime.stringResults["PackSanitySetLocationAccessibility"] = "section"
        runtime.stringResultsByCall["PackSanityLocationStates" to "section"] =
            "section\u001E1\u001E1\u001E6"
        assertFailsWith<IllegalStateException> {
            session.stageLocationAccessibility(emptySet()) {
                session.setLocationAccessibility(mapOf("section" to 6))
                error("failed stage")
            }
        }
        assertFalse(runtime.lastStringCall?.first == "PackSanityNotifyLocationAccessibility")
        session.stageLocationAccessibility(emptySet()) {}
    }

    @Test
    fun forwardsProviderCountsAndLuaAccessRulesToTheRuntime() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val session = LuaPackRuntimeLoader {
            runtime
        }
            .load(JvmZipPackageArchive(fixture))
            .getOrThrow()

        runtime.integerResult = 0
        session.setProviderCounts(mapOf("dash" to 0))
        assertFalse(session.evaluateAccessRule($$"^$CanAccess|Forsaken City A - Room 2 Strawberry"))
        assertEquals(0, runtime.providerCounts["dash"])
        assertEquals(
            "PackSanityEvaluateRule" to "CanAccess\u001FForsaken City A - Room 2 Strawberry",
            runtime.lastIntegerCall,
        )

        runtime.integerResult = 1
        session.setProviderCounts(mapOf("dash" to 1))
        assertTrue(session.evaluateAccessRule($$"$CanAccess|Forsaken City A - Room 2 Strawberry"))

        assertTrue(session.evaluateAccessRule($$"$canAccess|-1|-2|-3|5"))
        assertEquals(
            "PackSanityEvaluateRule" to "canAccess\u001F-1\u001F-2\u001F-3\u001F5",
            runtime.lastIntegerCall,
        )

        runtime.integerResult = 5
        assertEquals(5, session.evaluateAccessRuleValue($$"^$CurrentAccessibility"))
        assertEquals("PackSanityEvaluateRule" to "CurrentAccessibility", runtime.lastIntegerCall)

        runtime.integerResult = 3
        assertEquals(3, session.providerCountForCode("TreesTotal"))
        assertEquals("PackSanityProviderCountForRule" to "TreesTotal", runtime.lastIntegerCall)
    }

    @Test
    fun drainsArchipelagoCommandsUiHintsAndCallbackErrors() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val session = LuaPackRuntimeLoader {
            runtime
        }
            .load(JvmZipPackageArchive(fixture))
            .getOrThrow()

        runtime.stringResults["PackSanityDrainArchipelagoCommands"] =
            "notify\u001ESlot:1:Current Map\u001Fget\u001ESlot:1:Current Map\u001F" +
                "checks\u001E1,2\u001Fscouts\u001E0,3,4\u001Fscouts\u001E2,5\u001Fstatus\u001E30"
        runtime.stringResults["PackSanityDrainUiHints"] = "ActivateTab\u001EForsaken City"
        runtime.stringResults["PackSanityDrainCallbackErrors"] =
            "first callback failed\u001Fsecond callback failed"

        assertEquals(
            listOf(
                LuaArchipelagoCommand.Notify("Slot:1:Current Map"),
                LuaArchipelagoCommand.Get("Slot:1:Current Map"),
                LuaArchipelagoCommand.LocationChecks(setOf(1, 2)),
                LuaArchipelagoCommand.LocationScouts(setOf(3, 4), createAsHint = 0),
                LuaArchipelagoCommand.LocationScouts(setOf(5), createAsHint = 2),
                LuaArchipelagoCommand.StatusUpdate(30),
            ),
            session.drainArchipelagoCommands(),
        )
        assertEquals(listOf("ActivateTab" to "Forsaken City"), session.drainUiHints())
        assertEquals(
            listOf("first callback failed", "second callback failed"),
            session.drainCallbackErrors(),
        )
    }

    @Test
    fun defersFramesAndNativeDrainsAcrossAnArchipelagoBatch() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val session = LuaPackRuntimeLoader {
            runtime
        }
            .load(JvmZipPackageArchive(fixture))
            .getOrThrow()
        runtime.stringResults["PackSanityDrainCallbackErrors"] = "late error"

        session.beginArchipelagoEventBatch()
        session.dispatchItem(0, 100, "First", 1)
        session.dispatchItem(1, 101, "Second", 1)

        assertEquals(emptyList(), session.drainCallbackErrors())
        val batchCallbacks =
            runtime.executedChunks.filter { (_, chunk) ->
                chunk == "@packsanity/archipelago_event.lua"
            }
        assertEquals(2, batchCallbacks.size)
        assertTrue(batchCallbacks.none { (source, _) -> "PackSanityRunFrame" in source })

        session.finishArchipelagoEventBatch()

        assertEquals("@packsanity/frame.lua", runtime.executedChunks.last().second)
        assertEquals(listOf("late error"), session.drainCallbackErrors())
    }

    @Test
    fun readsLuaAndProviderRuleValuesAcrossOneNativeBoundary() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val session = LuaPackRuntimeLoader {
            runtime
        }
            .load(JvmZipPackageArchive(fixture))
            .getOrThrow()
        runtime.stringResults["PackSanityRuleValues"] =
            $$"$CanAccess|Room\u001C1\u001DTreesTotal\u001C3"

        assertEquals(
            mapOf($$"$CanAccess|Room" to 1, "TreesTotal" to 3),
            session.ruleValues(setOf($$"$CanAccess|Room"), setOf("TreesTotal")),
        )
        assertEquals(
            "PackSanityRuleValues" to
                "lua\u001C\$CanAccess|Room\u001CCanAccess\u001FRoom\u001D" +
                    "provider\u001CTreesTotal\u001CTreesTotal",
            runtime.lastStringCall,
        )
    }

    @Test
    fun readsRuntimeArchipelagoItemCodes() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val session = LuaPackRuntimeLoader {
            runtime
        }
            .load(JvmZipPackageArchive(fixture))
            .getOrThrow()
        runtime.stringResults["PackSanityArchipelagoItemCodes"] = "dash\u001Fcross\u001Fmanual"

        assertEquals(setOf("dash", "cross", "manual"), session.archipelagoItemCodes())
    }

    @Test
    fun readsLocationHighlightsFromLuaRuntime() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val session = LuaPackRuntimeLoader {
            runtime
        }
            .load(JvmZipPackageArchive(fixture))
            .getOrThrow()
        runtime.stringResults["PackSanityLocationHighlights"] =
            "overworld/check-a\u001E3\u001Foverworld/check-b\u001E-1"

        assertEquals(
            mapOf("overworld/check-a" to 3, "overworld/check-b" to -1),
            session.locationHighlights(),
        )
    }

    @Test
    fun readsCanonicalItemAndLocationStatesFromLuaRuntime() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val session = LuaPackRuntimeLoader {
            runtime
        }
            .load(JvmZipPackageArchive(fixture))
            .getOrThrow()
        runtime.stringResults["PackSanityItemStates"] = "goldens\u001E1\u001E2\u001E0"
        runtime.stringResults["PackSanityLocationStates"] = "city/boss\u001E2\u001E1\u001E6"

        assertEquals(
            mapOf("goldens" to LuaItemState(active = true, currentStage = 2, acquiredCount = 0)),
            session.itemStates(setOf("goldens")),
        )
        assertEquals(
            mapOf(
                "city/boss" to
                    LuaLocationState(
                        chestCount = 2,
                        availableChestCount = 1,
                        accessibilityLevel = 6,
                    )
            ),
            session.locationStates(setOf("city/boss")),
        )
    }

    @Test
    fun exposesPlayerGamesToArchipelagoLuaCallbacks() = runTest {
        val runtime = RecordingLuaPackRuntime()
        val session = LuaPackRuntimeLoader {
            runtime
        }
            .load(JvmZipPackageArchive(fixture))
            .getOrThrow()

        session.updateArchipelagoIdentity(
            playerNumber = 1,
            teamNumber = 0,
            seed = "Seed",
            playerAliases = mapOf(1 to "Player"),
            playerGames = mapOf(1 to "Satisfactory", 2 to "TUNIC"),
            missingLocationIds = setOf(10),
            checkedLocationIds = setOf(20),
        )

        assertTrue(
            runtime.executedChunks
                .first()
                .first
                .contains("function Archipelago:GetPlayerGame(number)")
        )
        assertTrue(
            runtime.executedChunks
                .last()
                .first
                .contains("Archipelago.__player_games={[1]=\"Satisfactory\", [2]=\"TUNIC\"}")
        )
        assertTrue(
            runtime.executedChunks.last().first.contains("Archipelago.MissingLocations={10}")
        )
        assertTrue(
            runtime.executedChunks.last().first.contains("Archipelago.CheckedLocations={20}")
        )
        assertTrue(runtime.executedChunks.last().first.contains("Archipelago.__connected=true"))

        session.updateArchipelagoNames(
            itemNamesByGame = mapOf("Satisfactory" to mapOf(1L to "Portable Miner")),
            locationNamesByGame = mapOf("Satisfactory" to mapOf(2L to "Grass Fields")),
        )

        assertTrue(
            runtime.executedChunks
                .last()
                .first
                .contains("[\"Satisfactory\"]={[1]=\"Portable Miner\"}")
        )
        assertTrue(
            runtime.executedChunks
                .last()
                .first
                .contains("[\"Satisfactory\"]={[2]=\"Grass Fields\"}")
        )
        session.clearArchipelagoIdentity()

        assertTrue(runtime.executedChunks.last().first.contains("Archipelago.PlayerNumber=-1"))
        assertTrue(runtime.executedChunks.last().first.contains("Archipelago.TeamNumber=-1"))
        assertTrue(runtime.executedChunks.last().first.contains("Archipelago.Seed=nil"))
        assertTrue(runtime.executedChunks.last().first.contains("Archipelago.__connected=false"))
    }
}
