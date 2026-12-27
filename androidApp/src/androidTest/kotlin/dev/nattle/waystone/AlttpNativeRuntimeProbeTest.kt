package dev.nattle.waystone

import android.Manifest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.runtime.NativeLuaPackRuntime
import dev.nattle.waystone.core.files.AndroidZipPackageArchive
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerAction
import dev.nattle.waystone.feature.tracker.domain.TrackerCombiner
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Ignore
import org.junit.Rule

class AlttpNativeRuntimeProbeTest {
    // may need to do:
    // adb shell appops set dev.nattle.waystone.dev MANAGE_EXTERNAL_STORAGE allow
    @get:Rule
    val storagePermissionRule =
        GrantPermissionRule.grant(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )

    @Ignore("requires manual file upload")
    @Test
    fun cleanImportKeepsLockedDungeonChecksUnavailable() = runBlocking {
        val archive =
            AndroidZipPackageArchive(
                File(
                    InstrumentationRegistry.getArguments().getString("packArchive")
                        ?: "/sdcard/Download/alttp-ap-tracker-v0.5.1.zip"
                )
            )
        val loaded =
            LuaTrackerPackageLoader(
                    parser = createWaystonePackParser(),
                    runtimeLoader = LuaPackRuntimeLoader { NativeLuaPackRuntime() },
                )
                .load(archive, "Map Tracker - AP")
                .getOrThrow()
        val imported =
            ImportedTrackerPackage(
                file = AppFileRef("alttp", "alttp", "alttp"),
                loadedPackage = loaded.loadedPackage,
                selectedVariantUid = "Map Tracker - AP",
                luaSession = loaded.luaSession,
            )
        val state =
            TrackerCombiner(NoOpPopLogger, ArchipelagoInteractor(OfflinePackProbeRepository))
                .interact(flowOf(TrackerAction.PackageImported(imported)))
                .toList()
                .last()
        val reducer = TrackerReducer()
        val hyrule = reducer.reduce(state.copy(selectedMapName = "HC")).contentState.markers
        val eastern = reducer.reduce(state.copy(selectedMapName = "EP")).contentState.markers
        val lightworld =
            reducer.reduce(state.copy(selectedMapName = "Lightworld")).contentState.markers

        assertEquals("Available", hyrule.get("Map Chest"))
        assertEquals("Available", hyrule.get("Map Guard Key Drop"))

        assertEquals("Unavailable", hyrule.get("Boomerang Guard Key Drop"))
        assertEquals("Unavailable", hyrule.get("Big Key Dro"))
        assertEquals("Unavailable", hyrule.get("Boomerang Chest"))
        assertEquals("Unavailable", hyrule.get("Zelda's Chest"))

        assertEquals("Available", eastern.get("Cannonball Chest"))
        assertEquals("Available", eastern.get("Compass Chest"))
        assertEquals("Available", eastern.get("Map Chest"))

        assertEquals("Unavailable", eastern.get("Big Key Chest"))
        assertEquals("Unavailable", eastern.get("Big Chest"))
        assertEquals("Unavailable", eastern.get("Dark Square Pot Key"))
        assertEquals("Unavailable", eastern.get("Dark Eyegore Key Drop"))
        assertEquals("Unavailable", eastern.get("Boss"))

        // Summary-map groups invoke OWDungeonChecks, which reads the detailed-map Lua
        // locations' AccessibilityLevel. They must mirror the accessible dungeon entries.
        assertEquals("Available", lightworld.segment("Hyrule Castle", "Map Chest"))
        assertEquals("Available", lightworld.segment("Hyrule Castle", "Key Drops"))
        assertEquals("Available", lightworld.segment("Eastern Palace", "Dungeon Chest"))
    }
}

private fun List<TrackerMarkerViewState>.get(name: String): String =
    this.single { it.label == name }.state.name

private fun List<TrackerMarkerViewState>.segment(marker: String, segment: String): String = single {
    it.label == marker
}
    .segments
    .single { it.label == segment }
    .state
    .name
