package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveEntry
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMap
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMapView
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.approval_test_antechamber
import waystone.shared.generated.resources.approval_test_arch
import waystone.shared.generated.resources.approval_test_check
import waystone.shared.generated.resources.approval_test_destination
import waystone.shared.generated.resources.approval_test_difficulty
import waystone.shared.generated.resources.approval_test_dungeon
import waystone.shared.generated.resources.approval_test_dungeon_center
import waystone.shared.generated.resources.approval_test_dungeon_depths
import waystone.shared.generated.resources.approval_test_dungeon_entry
import waystone.shared.generated.resources.approval_test_expert
import waystone.shared.generated.resources.approval_test_keys
import waystone.shared.generated.resources.approval_test_lantern
import waystone.shared.generated.resources.approval_test_overworld
import waystone.shared.generated.resources.approval_test_overworld_entrance
import waystone.shared.generated.resources.approval_test_overworld_north
import waystone.shared.generated.resources.approval_test_overworld_south
import waystone.shared.generated.resources.approval_test_small_key_cache
import waystone.shared.generated.resources.approval_test_standard
import waystone.shared.generated.resources.approval_test_tunnel

internal const val GOOGLE_APPROVAL_TEST_SLOT = "google-test"
internal const val GOOGLE_APPROVAL_TEST_PASSWORD = "google-?-test-42"
internal const val GOOGLE_APPROVAL_TEST_MESSAGE = "server item messages disabled"

internal fun TrackerDomainState.hasGoogleApprovalTestCredentials(): Boolean =
    slot == GOOGLE_APPROVAL_TEST_SLOT && password == GOOGLE_APPROVAL_TEST_PASSWORD

internal suspend fun loadGoogleApprovalTestPackage(): ImportedTrackerPackage {
    val pack =
        buildGoogleApprovalTestPackage(
            overworldBytes = Res.readBytes("drawable/testing_overworld.png"),
            dungeonBytes = Res.readBytes("drawable/testing_dungeon.png"),
            label = { getString(it) },
        )
    val runtime = createGoogleApprovalLuaRuntime() ?: return pack
    val session =
        LuaPackRuntimeLoader(runtimeFactory = { runtime })
            .load(GoogleApprovalArchive, loadedPackage = pack.loadedPackage)
            .getOrThrow()
    return pack.copy(luaSession = session)
}

internal expect fun createGoogleApprovalLuaRuntime(): LuaPackRuntime?

// The demo uses the same item definitions for PackSanity parsing and native registration.
private object GoogleApprovalArchive : PackageArchive {
    override val displayName = "GoogleApprovalTest.zip"

    private val files =
        mapOf(
            "manifest.json" to
                """{"name":"Google Approval Test","game_name":"Google Approval Test","package_uid":"google-approval-test","package_version":"1","variants":{"standard":{"display_name":"Standard"}}}""",
            "scripts/init.lua" to
                """
                assert(Tracker:AddItems("items/demo.json"))
                assert(Tracker:AddLocations("locations/demo.json"))
                """
                    .trimIndent(),
            "locations/demo.json" to
                """
                [
                    {"name":"overworld-north","sections":[{"name":"check","item_count":1,"clear_as_group":false,"access_rules":["lantern"]}],"map_locations":[{"map":"overworld","x":292,"y":214,"size":42}]},
                    {"name":"overworld-east","sections":[{"name":"check","item_count":1,"clear_as_group":false,"access_rules":["difficulty_expert"]}],"map_locations":[{"map":"overworld","x":954,"y":438,"size":42}]},
                    {"name":"overworld-south","sections":[{"name":"check","item_count":1,"clear_as_group":false}],"map_locations":[{"map":"overworld","x":614,"y":1002,"size":42}]},
                    {"name":"overworld-entrance","sections":[{"name":"check","item_count":1,"clear_as_group":false}],"map_locations":[{"map":"overworld","x":660,"y":320,"size":42}]},
                    {"name":"dungeon-entry","sections":[{"name":"check","item_count":1,"clear_as_group":false}],"map_locations":[{"map":"dungeon","x":260,"y":296,"size":42}]},
                    {"name":"dungeon-center","sections":[{"name":"check","item_count":1,"clear_as_group":false}],"map_locations":[{"map":"dungeon","x":646,"y":616,"size":42}]},
                    {"name":"dungeon-depths","sections":[{"name":"check","item_count":1,"clear_as_group":false,"access_rules":["keys:3"]}],"map_locations":[{"map":"dungeon","x":934,"y":936,"size":42}]}
                ]
                """
                    .trimIndent(),
            "items/demo.json" to
                """
                [
                    {"type":"toggle","codes":"lantern","name":"Lantern","initial_active_state":true},
                    {"type":"consumable","codes":"keys","name":"Small Keys","max_quantity":5,"initial_quantity":2},
                    {"type":"progressive","codes":"difficulty","name":"Difficulty","allow_disabled":false,
                     "stages":[{"name":"Standard","codes":"difficulty_standard"},
                               {"name":"Expert","codes":"difficulty_expert","inherit_codes":false}]}
                ]
                """
                    .trimIndent(),
        )

    override suspend fun listEntries() =
        files.keys.map { PackageArchiveEntry(it, isDirectory = false) }

    override suspend fun readText(path: String, variantUid: String?) = files[path]

    override suspend fun readBytes(path: String, variantUid: String?) =
        files[path]?.encodeToByteArray()

    override suspend fun exists(path: String, variantUid: String?) = path in files
}

internal suspend fun buildGoogleApprovalTestPackage(
    overworldBytes: ByteArray,
    dungeonBytes: ByteArray,
    label: suspend (StringResource) -> String,
): ImportedTrackerPackage {
    val maps =
        listOf(
            TrackerMap(name = "overworld", imagePath = "maps/testing-overworld.png"),
            TrackerMap(name = "dungeon", imagePath = "maps/testing-dungeon.png"),
        )
    val parsed = createWaystonePackParser().load(GoogleApprovalArchive, "standard").getOrThrow()
    // Keep native section IDs stable across locales.
    val labels =
        mapOf(
            "overworld-north" to label(Res.string.approval_test_overworld_north),
            "overworld-east" to label(Res.string.approval_test_small_key_cache),
            "overworld-south" to label(Res.string.approval_test_overworld_south),
            "overworld-entrance" to label(Res.string.approval_test_overworld_entrance),
            "dungeon-entry" to label(Res.string.approval_test_dungeon_entry),
            "dungeon-center" to label(Res.string.approval_test_dungeon_center),
            "dungeon-depths" to label(Res.string.approval_test_dungeon_depths),
        )
    return ImportedTrackerPackage(
        file = AppFileRef(id = "google-approval-test-pack", displayName = "GoogleApprovalTest.zip"),
        loadedPackage =
            parsed.copy(
                maps = maps,
                items =
                    parsed.items.map { item ->
                        val title =
                            when (item.id) {
                                "lantern" -> Res.string.approval_test_lantern
                                "keys" -> Res.string.approval_test_keys
                                "difficulty" -> Res.string.approval_test_difficulty
                                else -> error("Unknown demo item ${item.id}")
                            }
                        item.copy(
                            displayName = label(title),
                            stages =
                                item.stages.map { stage ->
                                    val stageTitle =
                                        if ("difficulty_expert" in stage.codes)
                                            Res.string.approval_test_expert
                                        else Res.string.approval_test_standard
                                    stage.copy(displayName = label(stageTitle))
                                },
                        )
                    },
                locations =
                    parsed.locations.map { location ->
                        val locationName = labels.getValue(location.id)
                        val sectionLabel =
                            when (location.id) {
                                "overworld-east" -> label(Res.string.approval_test_small_key_cache)
                                "overworld-entrance" -> label(Res.string.approval_test_destination)
                                else -> label(Res.string.approval_test_check)
                            }
                        location.copy(
                            name = locationName,
                            sections = location.sections.map { it.copy(name = sectionLabel) },
                        )
                    },
                mapViews =
                    listOf(
                        TrackerMapView(
                            title = label(Res.string.approval_test_overworld),
                            mapNames = listOf("overworld"),
                        ),
                        TrackerMapView(
                            title = label(Res.string.approval_test_dungeon),
                            mapNames = listOf("dungeon"),
                        ),
                    ),
                itemLayoutRows = listOf(listOf("lantern", "keys")),
                packSettingsLayoutRows = listOf(listOf("difficulty")),
                diagnostics = emptyList(),
            ),
        previewEntrances = googleApprovalTestEntrances(label),
        mapImageAssets =
            mapOf(
                maps[0].imagePath!! to overworldBytes,
                maps[1].imagePath!! to dungeonBytes,
            ),
    )
}

/** Static entrance examples for the local Google approval test session. */
private suspend fun googleApprovalTestEntrances(
    label: suspend (StringResource) -> String
): TrackerEntrancesViewState =
    TrackerEntrancesViewState(
        links =
            listOf(
                TrackerEntranceViewState(
                    id = "test-north-trail",
                    label = label(Res.string.approval_test_overworld_entrance),
                    sourceRegion = label(Res.string.approval_test_overworld),
                    destinationLabel = label(Res.string.approval_test_antechamber),
                    destinationRegion = label(Res.string.approval_test_dungeon),
                    pairing = TrackerEntrancePairing.Known,
                    discovery = TrackerEntranceDiscovery.Discovered,
                    access = TrackerEntranceAccess.Reachable,
                    eligibility = TrackerEntranceEligibility.Active,
                    direction = TrackerEntranceDirection.Coupled,
                ),
                TrackerEntranceViewState(
                    id = "test-lakeside-tunnel",
                    label = label(Res.string.approval_test_tunnel),
                    sourceRegion = label(Res.string.approval_test_overworld),
                    pairing = TrackerEntrancePairing.Hidden,
                    discovery = TrackerEntranceDiscovery.Undiscovered,
                    access = TrackerEntranceAccess.Reachable,
                    eligibility = TrackerEntranceEligibility.Active,
                ),
                TrackerEntranceViewState(
                    id = "test-lower-arch",
                    label = label(Res.string.approval_test_arch),
                    sourceRegion = label(Res.string.approval_test_dungeon),
                    pairing = TrackerEntrancePairing.Unknown,
                    discovery = TrackerEntranceDiscovery.Unknown,
                    access = TrackerEntranceAccess.Blocked,
                    eligibility = TrackerEntranceEligibility.Active,
                    direction = TrackerEntranceDirection.OneWay,
                ),
            )
    )
