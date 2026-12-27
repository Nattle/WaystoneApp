package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveEntry
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocation
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerDomainState
import dev.nattle.waystone.feature.tracker.domain.TrackerMapOptionViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class PackRuntimeFixtureParseTest {
    private val fixture =
        File(
            checkNotNull(javaClass.getResource("/fixtures/pack-runtime-mini.zip")) {
                    "Missing bundled pack-runtime test fixture"
                }
                .toURI()
        )

    @Test
    fun keepsAuxiliaryTabsSeparateFromOrdinaryInventoryAndPackSettings() = runTest {
        val files =
            mapOf(
                "manifest.json" to
                    """{"name":"Tabbed fixture","game_name":"Fixture Game","package_uid":"tabbed"}""",
                "items/items.json" to
                    """
                    [
                      {"name":"Visible","type":"toggle","codes":"visible"},
                      {"name":"Hint helper","type":"toggle","codes":"hint_helper"},
                      {"name":"Pack setting","type":"toggle","codes":"pack_setting"}
                    ]
                    """
                        .trimIndent(),
                "layouts/tracker.json" to
                    """
                    {
                      "tracker_default": {
                        "type": "container",
                        "content": {
                          "type": "dock",
                          "content": [
                            {"type": "itemgrid", "rows": [["visible"]]},
                            {"type": "tabbed", "tabs": [
                              {"title": "Hints", "content": {"type": "layout", "key": "hints"}}
                            ]}
                          ]
                        }
                      },
                      "hints": {"type": "itemgrid", "rows": [["hint_helper"]]},
                      "settings_popup": {
                        "type": "tabbed",
                        "tabs": [
                          {"title": "Pack", "content": {"type": "layout", "key": "settings"}}
                        ]
                      },
                      "settings": {"type": "itemgrid", "rows": [["pack_setting"]]}
                    }
                    """
                        .trimIndent(),
            )
        val archive =
            object : PackageArchive {
                override val displayName = "tabbed-fixture.zip"

                override suspend fun listEntries() = files.map { (path, content) ->
                    PackageArchiveEntry(
                        path,
                        isDirectory = false,
                        sizeBytes = content.length.toLong(),
                    )
                }

                override suspend fun readText(path: String, variantUid: String?) = files[path]

                override suspend fun readBytes(path: String, variantUid: String?) =
                    files[path]?.encodeToByteArray()

                override suspend fun exists(path: String, variantUid: String?) = path in files
            }

        val loaded = createWaystonePackParser().load(archive).getOrThrow()

        assertEquals(listOf("visible"), loaded.itemLayoutRows.flatten())
        assertEquals(
            listOf("visible"),
            loaded.itemLayoutGroups.filter { it.grid == null }.flatMap { it.rows }.flatten(),
        )
        val page = loaded.itemLayoutGroups.single { it.grid != null }
        assertEquals("Hints", page.tabTitle)
        assertEquals(listOf("hint_helper"), page.grid!!.cells.map { it.code })
        assertEquals(listOf("pack_setting"), loaded.packSettingsLayoutRows.flatten())
    }

    @Test
    fun parsesSyntheticManifestAndFixtureData() = runTest {
        val loaded =
            createWaystonePackParser().load(JvmZipPackageArchive(fixture), "standard").getOrThrow()

        assertEquals("pack_runtime_fixture", loaded.pack.uid)
        assertEquals("Fixture Game", loaded.pack.gameName)
        assertTrue(loaded.pack.variants.any { it.uid == "standard" })
        assertTrue(loaded.maps.any { it.name == "world" && it.imagePath == "maps/world.png" })
        assertTrue(loaded.maps.any { it.name == "cavern" && it.imagePath == "maps/cavern.png" })
        assertTrue(loaded.items.any { "sun_key" in it.codes })
        assertTrue(loaded.items.any { "auto_tab" in it.codes })
        assertEquals(setOf("sun_key"), loaded.archipelagoItemCodesById[101L])
        assertEquals("auto_tab", loaded.itemLayoutRows.single().last())
        assertTrue(loaded.locations.flatMapTree().size > 1)
        assertTrue(
            loaded.locations
                .flatMapTree()
                .filter { it.name.contains("Bonus") }
                .all { it.visibilityRules.isNotEmpty() }
        )
        assertTrue(loaded.mapViews.any { "world" in it.mapNames })
        assertTrue(
            loaded.locations.flatMapTree().any { location ->
                location.sections.any { section ->
                    section.accessRules.isNotEmpty() ||
                        section.hostedItems.isNotEmpty() ||
                        section.mappedLocationIds.isNotEmpty()
                }
            }
        )
        assertTrue(loaded.diagnostics.none { it.contains("Lua runtime is not enabled") })
    }

    @Test
    fun reducerUsesFixtureMapNamesAndArchipelagoLocationIds() = runTest {
        val loaded =
            createWaystonePackParser().load(JvmZipPackageArchive(fixture), "standard").getOrThrow()
        val importedPackage =
            ImportedTrackerPackage(
                file = AppFileRef("fixture.zip", fixture.name, fixture.absolutePath),
                loadedPackage = loaded,
                mapImageAssets = emptyMap(),
            )
        val reducer = TrackerReducer()

        val cavern =
            reducer.reduce(
                TrackerDomainState(loadedPackage = importedPackage, selectedMapName = "cavern")
            )
        val world =
            reducer.reduce(
                TrackerDomainState(loadedPackage = importedPackage, selectedMapName = "world")
            )
        val checkedWorld =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = importedPackage,
                    selectedMapName = "world",
                    checkedLocationKeys = setOf("201"),
                )
            )
        val cavernWithBonus =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = importedPackage,
                    selectedMapName = "cavern",
                    slotDataCodes = setOf("show_bonus"),
                )
            )

        assertEquals("maps/cavern.png", cavern.contentState.mapImage?.path)
        assertTrue(cavern.contentState.markers.isEmpty())
        assertTrue(world.contentState.markers.isNotEmpty())
        assertTrue(
            cavern.contentState.mapOptions
                .flatMapOptions()
                .single { it.name == "cavern" }
                .isSelected
        )
        assertTrue(
            checkedWorld.contentState.markers.any {
                it.state == TrackerCheckStateViewState.Complete
            }
        )
        assertTrue(cavernWithBonus.contentState.markers.size > cavern.contentState.markers.size)
    }

    @Test
    fun resolvesVariantLayoutOverride() = runTest {
        val archive = JvmZipPackageArchive(fixture)

        assertTrue(archive.exists("layouts/tracker.json", variantUid = "var_itemsonly"))
        assertTrue(
            archive
                .readText("layouts/tracker.json", variantUid = "var_itemsonly")!!
                .contains("moon_key")
        )
    }
}

private fun List<TrackerLocation>.flatMapTree(): List<TrackerLocation> = flatMap { location ->
    listOf(location) + location.children.flatMapTree()
}

private fun List<TrackerMapOptionViewState>.flatMapOptions(): List<TrackerMapOptionViewState> =
    flatMap { option ->
        listOf(option) + option.children.flatMapOptions()
    }
