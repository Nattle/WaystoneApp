package dev.nattle.waystone.feature.universaltracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerPack
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerVariant
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerWorldPackage
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage

/** Adapts an APWorld import to the existing tracker package/navigation shell. */
fun universalTrackerImportedPackage(
    file: AppFileRef,
    world: UniversalTrackerWorldPackage,
): ImportedTrackerPackage {
    val game = world.manifest?.game.orEmpty()
    val label = game.ifBlank { file.displayName.removeSuffix(".apworld") }
    return ImportedTrackerPackage(
        file = file,
        loadedPackage =
            LoadedTrackerPackage(
                pack =
                    TrackerPack(
                        uid = "universal-tracker:${world.packageId}",
                        name = "$label Universal Tracker",
                        gameName = game,
                        platform = null,
                        platformOverride = null,
                        packageVersion = world.manifest?.worldVersion,
                        minPackSanityVersion = null,
                        targetPackSanityVersion = null,
                        variants =
                            listOf(TrackerVariant("standard", "Universal Tracker", emptySet())),
                    ),
                maps = emptyList(),
                items = emptyList(),
                locations = emptyList(),
                mapViews = emptyList(),
                diagnostics = emptyList(),
            ),
        universalTrackerWorld = world,
    )
}
