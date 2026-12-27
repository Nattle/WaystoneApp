package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.modifierOverlayPaths

/** Reuses rule/check projections only when the domain change consists exclusively of item bytes. */
internal fun reduceItemImageAssets(
    previousDomain: TrackerDomainState?,
    domain: TrackerDomainState,
    previousView: TrackerViewState,
): TrackerViewState? {
    val previous = previousDomain ?: return null
    val oldPackage = previous.loadedPackage ?: return null
    val currentPackage = domain.loadedPackage ?: return null
    if (currentPackage.universalTrackerWorld != null) return null
    if (oldPackage.copy(itemImageAssets = currentPackage.itemImageAssets) != currentPackage)
        return null
    if (
        previous.copy(loadedPackage = currentPackage, lastActionLabel = domain.lastActionLabel) !=
            domain
    )
        return null
    val assets = currentPackage.itemImageAssets
    fun updateItem(item: TrackerItemViewState): TrackerItemViewState {
        val bytes = item.imagePath?.let(assets::get)
        val overlays =
            item.imageModifiers
                .modifierOverlayPaths(item.disabledImageFilter)
                .mapNotNull { path -> assets[path]?.let { path to it } }
                .toMap()
        return if (bytes === item.imageBytes && overlays == item.overlayImageAssets) item
        else item.copy(imageBytes = bytes, overlayImageAssets = overlays)
    }
    fun updateRows(rows: List<List<TrackerItemViewState>>) = rows.mapRetainingIdentity { row ->
        row.mapRetainingIdentity(::updateItem)
    }
    fun updateMarker(marker: TrackerMarkerViewState): TrackerMarkerViewState {
        val groups =
            marker.hostedItemGroups.mapRetainingIdentity { group ->
                val items = group.items.mapRetainingIdentity(::updateItem)
                if (items === group.items) group else group.copy(items = items)
            }
        return if (groups === marker.hostedItemGroups) marker
        else marker.copy(hostedItemGroups = groups)
    }
    val content = previousView.contentState
    val groups =
        content.itemGroups.mapRetainingIdentity { group ->
            val rows = updateRows(group.rows)
            val grid =
                group.grid?.let { grid ->
                    val cells =
                        grid.cells.mapRetainingIdentity { cell ->
                            val item = cell.item?.let(::updateItem)
                            if (item === cell.item) cell else cell.copy(item = item)
                        }
                    if (cells === grid.cells) grid else grid.copy(cells = cells)
                }
            if (rows === group.rows && grid === group.grid) group
            else group.copy(rows = rows, grid = grid)
        }
    val legend =
        content.mapLegend?.let { legend ->
            val markers = legend.markers.mapRetainingIdentity(::updateMarker)
            if (markers === legend.markers) legend else legend.copy(markers = markers)
        }
    return previousView.copy(
        contentState =
            content.copy(
                itemRows = updateRows(content.itemRows),
                itemGroups = groups,
                markers = content.markers.mapRetainingIdentity(::updateMarker),
                mapLegend = legend,
            )
    )
}

private inline fun <T> List<T>.mapRetainingIdentity(transform: (T) -> T): List<T> {
    var changed = false
    val mapped = map { old -> transform(old).also { if (it !== old) changed = true } }
    return if (changed) mapped else this
}
