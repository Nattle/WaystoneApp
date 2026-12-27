package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.waystone.feature.archipelago.data.FakeArchipelagoRepository
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.packruntime.data.ParserTestArchive
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal suspend fun assertPopTrackerProviderAuthority(runtimeFactory: () -> LuaPackRuntime) {
    val combiner =
        TrackerCombiner(NoOpPopLogger, ArchipelagoInteractor(FakeArchipelagoRepository()))
    val archive =
        ParserTestArchive(
            mapOf(
                "manifest.json" to
                    """{"name":"Provider test","game_name":"Test","package_uid":"providers"}""",
                "items/items.json" to """[{"name":"Gate","type":"toggle","codes":"gate"}]""",
                "locations/locations.json" to
                    """[{"name":"Route","access_rules":["^${'$'}GateLevel"],"sections":[{"name":"Check"}]}]""",
                "scripts/init.lua" to
                    """
                    Tracker:AddItems("items/items.json")
                    Tracker:AddLocations("locations/locations.json")
                    ITEM_MAPPING = { [100] = { "gate" } }
                    local gate = Tracker:FindObjectForCode("gate")
                    local accept_item
                    local check = Tracker:FindObjectForCode("@Route/Check")
                    Archipelago:AddClearHandler("clear", function(slot)
                        gate.Active = slot.free_gate == true
                        accept_item = slot.accept_item == true
                        check.AvailableChestCount = check.ChestCount
                    end)
                    Archipelago:AddItemHandler("item", function(_, id)
                        if id == 100 and accept_item then gate.Active = true end
                    end)
                    Archipelago:AddLocationHandler("location", function(id)
                        if id == 200 then check.AvailableChestCount = 0 end
                    end)
                    function GateLevel()
                        return Tracker:ProviderCountForCode("gate")
                    end
                    """
                        .trimIndent(),
            )
        )
    val runtimes = mutableListOf<LuaPackRuntime>()
    try {
        val loaded =
            LuaTrackerPackageLoader(
                    createWaystonePackParser(),
                    LuaPackRuntimeLoader { runtimeFactory().also(runtimes::add) },
                )
                .load(archive, "standard")
                .getOrThrow()
        val imported =
            fakeImportedPackage()
                .copy(loadedPackage = loaded.loadedPackage, luaSession = loaded.luaSession)
        val received = ArchipelagoEvent.ItemReceived(0, 100, "Gate", 1)
        val connected =
            ArchipelagoEvent.Connected(
                playerNumber = 1,
                teamNumber = 0,
                seed = "provider-test",
                slotData = buildJsonObject { put("free_gate", true) },
                checkedLocationIds = setOf(200L),
            )
        val events =
            listOf(
                ArchipelagoEvent.Connecting,
                connected,
                ArchipelagoEvent.LocationChecked(200, "Route"),
                ArchipelagoEvent.RoomUpdated(
                    slotData = buildJsonObject { put("free_gate", false) }
                ),
                received,
                ArchipelagoEvent.RoomUpdated(
                    slotData = buildJsonObject { put("accept_item", true) }
                ),
                ArchipelagoEvent.ReceivedItemsSync(0, 0),
            )
        val states =
            combiner
                .interact(
                    (listOf(
                            TrackerAction.PackageImported(imported),
                            TrackerAction.RestoreSession(
                                TrackerSessionSnapshot(receivedItemCounts = mapOf("gate" to 1))
                            ),
                        ) + events.map { TrackerAction.ArchipelagoEventReceived(it) })
                        .asFlow()
                )
                .toList()
                .takeLast(events.size)
        states.forEach {
            assertNull(it.visibleError)
            assertNull(it.packProtection)
        }
        assertEquals(
            listOf(0, 1, 1, 0, 0, 1, 0),
            states.map { it.luaRuleValues["^\$GateLevel"] },
        )
        val section = loaded.loadedPackage.locations.single().sections.single().fullId
        assertEquals(
            listOf(0, 0, 0, 0, 0),
            states.takeLast(5).map {
                it.luaLocationStates[section]?.availableChestCount
            },
        )
        assertEquals(emptySet(), states.last().receivedItemIndexes)
    } finally {
        runtimes.forEach { it.close() }
    }
}
