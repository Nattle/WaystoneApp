package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMapView
import dev.nattle.packsanity.feature.packruntime.domain.model.flattenMapViews

internal fun LoadedTrackerPackage.prettyMapName(mapName: String): String =
    mapViews
        .flattenMapViews()
        .firstOrNull { it.mapNames.size == 1 && it.mapNames.single() == mapName }
        ?.title
        ?: mapName
            .split('-', '_', '/')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
            .ifBlank { mapName }

internal fun LoadedTrackerPackage.mapOptions(
    availableMapNames: List<String>,
    selectedMapName: String?,
): List<TrackerMapOptionViewState> {
    val available = availableMapNames.toSet()
    val included = mutableSetOf<String>()

    fun TrackerMapView.toOption(path: String): TrackerMapOptionViewState? {
        val directMaps = mapNames.filter { it in available && included.add(it) }
        val childOptions = children.mapIndexedNotNull { index, child ->
            child.toOption("$path/$index")
        }
        if (directMaps.isEmpty() && childOptions.isEmpty()) return null
        if (directMaps.size == 1 && childOptions.isEmpty()) {
            val mapName = directMaps.single()
            return TrackerMapOptionViewState(
                id = "$path/map/$mapName",
                name = mapName,
                label = title,
                isSelected = mapName == selectedMapName,
            )
        }

        val directOptions = directMaps.mapIndexed { index, mapName ->
            TrackerMapOptionViewState(
                id = "$path/map/$index/$mapName",
                name = mapName,
                label = prettyMapName(mapName),
                isSelected = mapName == selectedMapName,
            )
        }
        val descendants = directOptions + childOptions
        return TrackerMapOptionViewState(
            id = "$path/group",
            label = title,
            isSelected = descendants.any { it.isSelected },
            children = descendants,
        )
    }

    val structuredOptions = mapViews.mapIndexedNotNull { index, view ->
        view.toOption("root/$index")
    }
    val ungroupedOptions =
        availableMapNames
            .filter { included.add(it) }
            .map { mapName ->
                TrackerMapOptionViewState(
                    id = "ungrouped/$mapName",
                    name = mapName,
                    label = prettyMapName(mapName),
                    isSelected = mapName == selectedMapName,
                )
            }
    return structuredOptions + ungroupedOptions
}
