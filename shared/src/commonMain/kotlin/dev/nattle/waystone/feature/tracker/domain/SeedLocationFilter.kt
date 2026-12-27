package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocation
import dev.nattle.packsanity.feature.packruntime.domain.model.flattenMapViews
import dev.nattle.packsanity.feature.packruntime.domain.model.mapNamesDepthFirst

internal fun LoadedTrackerPackage.mapNamesForSeed(seedLocationIds: Set<Long>?): List<String> {
    if (hasExplicitMaplessTrackerRoot) return emptyList()
    val parsedMapNames = maps.mapTo(mutableSetOf()) { it.name }
    val visibleMapNames =
        maps.mapNotNullTo(mutableSetOf()) { map ->
            map.name.takeIf { isMapIncludedInSeed(map.name, seedLocationIds) }
        }
    val layoutMapNames = mapViews.mapNamesDepthFirst()
    return (layoutMapNames.ifEmpty { maps.map { it.name } })
        .filter {
            it in parsedMapNames && it in visibleMapNames && it !in embeddedLegendMapNames()
        }
        .distinct()
}

internal fun LoadedTrackerPackage.embeddedLegendMap(): Pair<String, String>? =
    mapViews
        .flattenMapViews()
        .firstOrNull { it.title.contains("legend", ignoreCase = true) }
        ?.mapNames
        ?.firstOrNull()
        ?.let { mapName ->
            maps
                .firstOrNull { it.name == mapName }
                ?.imagePath
                ?.let { imagePath -> mapName to imagePath }
        }

private fun LoadedTrackerPackage.embeddedLegendMapNames(): Set<String> =
    mapViews
        .flattenMapViews()
        .filter { it.title.contains("legend", ignoreCase = true) }
        .flatMapTo(mutableSetOf()) { it.mapNames }

/**
 * Picks the first map in the pack's layout hierarchy that has a rendered image. Empty-image maps
 * are supporting layout elements (such as a disabled legend), not an appropriate tracker landing
 * page.
 */
internal fun LoadedTrackerPackage.defaultMapName(availableMapNames: List<String>): String? {
    val available = availableMapNames.toSet()
    val imageBearingMapNames =
        maps.filter { it.imagePath != null }.mapTo(mutableSetOf()) { it.name }
    val layoutMapNames = mapViews.mapNamesDepthFirst().filter { it in available }
    return layoutMapNames.firstOrNull { it in imageBearingMapNames }
        ?: maps.firstOrNull { it.name in available && it.imagePath != null }?.name
        ?: layoutMapNames.firstOrNull()
        ?: maps.firstOrNull { it.name in available }?.name
}

private fun LoadedTrackerPackage.isMapIncludedInSeed(
    mapName: String,
    seedLocationIds: Set<Long>?,
): Boolean {
    if (seedLocationIds == null) return true
    val locationsOnMap =
        locations.flatMapTree().filter { location ->
            location.mapLocations.any { it.mapName == mapName }
        }
    if (locationsOnMap.isEmpty() || locationsOnMap.any { it.sections.isEmpty() }) return true
    val sections = locationsOnMap.flatMap { it.sections }
    return sections.any { section ->
        section.mappedLocationIds.isEmpty() ||
            section.mappedLocationIds.any(seedLocationIds::contains)
    }
}

private fun List<TrackerLocation>.flatMapTree(): List<TrackerLocation> = flatMap { location ->
    listOf(location) + location.children.flatMapTree()
}
