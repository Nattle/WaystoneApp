package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerShape
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerGraphMarker
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerLocation
import dev.nattle.waystone.core.ui.asUiText
import kotlin.math.roundToInt
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.check_location_fallback
import waystone.shared.generated.resources.content_title
import waystone.shared.generated.resources.item_status_acquired
import waystone.shared.generated.resources.item_status_not_acquired
import waystone.shared.generated.resources.ut_checks_remaining
import waystone.shared.generated.resources.ut_connect_prompt
import waystone.shared.generated.resources.ut_logic_loading

internal fun reduceUniversalTrackerContent(
    domainState: TrackerDomainState
): TrackerContentViewState {
    val state =
        domainState.universalTrackerState
            ?: return TrackerContentViewState(
                title = Res.string.content_title.asUiText(),
                body =
                    domainState.universalTrackerDiagnostic?.message?.toTrackerErrorUiText()
                        ?: if (domainState.connectionStatus == TrackerConnectionStatus.Connected) {
                            Res.string.ut_logic_loading.asUiText()
                        } else {
                            Res.string.ut_connect_prompt.asUiText()
                        },
                diagnostics =
                    listOfNotNull(
                        domainState.universalTrackerDiagnostic?.message?.toTrackerErrorUiText()
                    ),
                checks = reduceServerChecks(domainState),
            )
    val maps = state.map?.maps.orEmpty()
    val selectedMapId =
        domainState.selectedMapName?.takeIf { selected -> maps.any { it.id == selected } }
            ?: state.map?.activeMapId
            ?: maps.firstOrNull()?.id
    val selectedMap = maps.firstOrNull { it.id == selectedMapId }
    val locationsById = state.locations.associateBy { it.id }
    fun locationName(location: UniversalTrackerLocation): String? =
        if (location.reachable == null) {
            domainState.serverLocationNamesById[location.id]
                ?: location.name.takeIf(String::isNotBlank)
        } else {
            location.name.takeIf(String::isNotBlank)
        }

    fun check(location: UniversalTrackerLocation, group: String): TrackerCheckViewState {
        val name = locationName(location)
        return TrackerCheckViewState(
            id = location.id.toString(),
            label = name ?: location.id.toString(),
            labelText =
                if (name == null) Res.string.check_location_fallback.asUiText(location.id)
                else null,
            mapLabel = group,
            state = location.checkState(),
        )
    }

    val checkMarkers =
        selectedMap?.locations.orEmpty().mapNotNull { marker ->
            val location = locationsById[marker.locationId] ?: return@mapNotNull null
            TrackerMarkerViewState(
                id = location.id.toString(),
                label = locationName(location) ?: location.id.toString(),
                xPx = marker.x.roundToInt(),
                yPx = marker.y.roundToInt(),
                sizePx = (marker.size ?: selectedMap?.locationSize)?.roundToInt() ?: 32,
                resolvedBorderThicknessPx = selectedMap?.locationBorderThickness?.toFloat(),
                state = location.checkState(),
                highlight =
                    if (location.excluded) TrackerMarkerHighlight.Avoid
                    else TrackerMarkerHighlight.None,
                segments =
                    listOf(
                        TrackerMarkerSegmentViewState(
                            id = location.id.toString(),
                            label = locationName(location) ?: location.id.toString(),
                            state = location.checkState(),
                        )
                    ),
                isSelected = domainState.selectedMarkerId == location.id.toString(),
            )
        }
    val graphMarkers =
        selectedMap?.graphMarkers.orEmpty().mapNotNull { marker ->
            val label = marker.entries.firstOrNull()?.name ?: return@mapNotNull null
            val id = "ut-${marker.kind}:$selectedMapId:${marker.x},${marker.y}"
            val segments =
                marker.entries.map { entry ->
                    TrackerMarkerSegmentViewState(
                        id = entry.id,
                        label = entry.name,
                        state =
                            when (entry.status) {
                                UniversalTrackerGraphMarker.Status.Available ->
                                    TrackerCheckStateViewState.Available
                                UniversalTrackerGraphMarker.Status.Blocked ->
                                    TrackerCheckStateViewState.Unavailable
                                UniversalTrackerGraphMarker.Status.Complete ->
                                    TrackerCheckStateViewState.Complete
                            },
                    )
                }
            val markerState =
                when {
                    segments.any { it.state == TrackerCheckStateViewState.Available } ->
                        TrackerCheckStateViewState.Available
                    segments.any { it.state == TrackerCheckStateViewState.Unavailable } ->
                        TrackerCheckStateViewState.Unavailable
                    else -> TrackerCheckStateViewState.Complete
                }
            TrackerMarkerViewState(
                id = id,
                label = label,
                xPx = marker.x.roundToInt(),
                yPx = marker.y.roundToInt(),
                state = markerState,
                sizePx = (marker.size ?: selectedMap?.locationSize)?.roundToInt() ?: 32,
                resolvedBorderThicknessPx = selectedMap?.locationBorderThickness?.toFloat(),
                shape = MapMarkerShape.Diamond,
                segments = segments,
                isSelected = domainState.selectedMarkerId == id,
                isMapOnly = true,
            )
        }
    val playerMarkers =
        state.map
            ?.playerMarkers
            .orEmpty()
            .filter { marker ->
                selectedMapId != null && (marker.mapId ?: state.map?.activeMapId) == selectedMapId
            }
            .mapIndexed { index, marker ->
                TrackerPlayerMarkerViewState(
                    id = "ut-player-$index",
                    xPx = marker.x,
                    yPx = marker.y,
                    sizePx =
                        marker.size.takeIf { it > 0.0 } ?: selectedMap?.locationIconSize ?: 65.0,
                    iconPath = marker.iconPath,
                    iconBytes =
                        marker.iconPath?.let {
                            domainState.loadedPackage?.mapOverlayImageAssets?.get(it)
                        },
                    coordinateOrigin = TrackerMapCoordinateOrigin.TopLeft,
                    scalesWithMap = false,
                )
            }
    val itemRows =
        state.inventory
            .map { item ->
                TrackerItemViewState(
                    id = item.id.toString(),
                    label = item.name,
                    status =
                        if (item.count > 0) {
                            Res.string.item_status_acquired.asUiText(item.name)
                        } else {
                            Res.string.item_status_not_acquired.asUiText(item.name)
                        },
                    imagePath = null,
                    imageBytes = null,
                    isActive = item.count > 0,
                    applyDisabledImageFilter = item.count <= 0,
                    quantity = item.count,
                )
            }
            .chunked(6)
    val mappedCheckGroups = maps.mapNotNull { map ->
        map.locations
            .mapNotNull { marker ->
                locationsById[marker.locationId]?.let { check(it, map.id) }
            }
            .distinctBy { it.id }
            .takeIf { it.isNotEmpty() }
            ?.let { checks ->
                TrackerCheckGroupViewState(
                    mapId = map.id,
                    mapLabel = map.id,
                    checks = checks,
                )
            }
    }
    val mappedLocationIds =
        mappedCheckGroups.flatMap { group -> group.checks.map { it.id } }.toSet()
    val regionCheckGroups =
        state.locations
            .filter { location -> location.id.toString() !in mappedLocationIds }
            .groupBy { it.region.ifBlank { state.game } }
            .map { (region, locations) ->
                TrackerCheckGroupViewState(
                    mapId = "region/$region",
                    mapLabel = region,
                    checks = locations.map { check(it, region) },
                )
            }
    val sourceCheckGroups = mappedCheckGroups + regionCheckGroups
    val allCheckGroups =
        if (
            domainState.checksFilter.groupDuplicateChecks &&
                domainState.checksFilter.view != TrackerChecksView.MapSummary
        ) {
            sourceCheckGroups.groupDuplicateCheckOccurrences()
        } else {
            sourceCheckGroups
        }
    val displayedCheckGroups = allCheckGroups.applyChecksFilter(domainState.checksFilter)
    val checks =
        if (allCheckGroups.isEmpty() && maps.isEmpty()) {
            reduceServerChecks(domainState)
        } else {
            TrackerChecksViewState(
                filter = domainState.checksFilter,
                totalCheckCount = allCheckGroups.flatMap { it.checks }.distinctBy { it.id }.size,
                mapGroups = displayedCheckGroups,
                completedChecks =
                    allCheckGroups
                        .flatMap { it.checks }
                        .filter { it.state == TrackerCheckStateViewState.Complete }
                        .sortedWith(
                            compareBy<TrackerCheckViewState> { it.mapLabel }.thenBy { it.label }
                        )
                        .distinctBy { it.id },
            )
        }
    return TrackerContentViewState(
        title = state.game.asUiText(),
        body = Res.string.ut_checks_remaining.asUiText(state.locations.count { !it.checked }),
        selectedMapName = selectedMapId,
        canNavigateBack = domainState.mapBackStack.isNotEmpty(),
        selectedMarkerId = domainState.selectedMarkerId,
        mapOptions =
            maps.map { map ->
                TrackerMapOptionViewState(
                    id = map.id,
                    label = map.id,
                    name = map.id,
                    isSelected = map.id == selectedMapId,
                )
            },
        mapImage =
            selectedMap?.let { map ->
                TrackerMapImageViewState(
                    mapName = map.id,
                    path = map.imagePath,
                    bytes = domainState.loadedPackage?.mapImageAssets?.get(map.imagePath),
                )
            },
        markers = checkMarkers + graphMarkers,
        playerMarkers = playerMarkers,
        itemRows = itemRows,
        itemGroups =
            if (itemRows.isEmpty()) emptyList()
            else listOf(TrackerItemGroupViewState(title = null, rows = itemRows)),
        checks = checks,
        entrances =
            TrackerEntrancesViewState(
                links =
                    state.entrances.map { entrance ->
                        val progressId =
                            domainState.loadedPackage?.entranceProgressId(entrance.id)
                                ?: entrance.id
                        TrackerEntranceViewState(
                            id = progressId,
                            label = entrance.sourceRegion,
                            sourceRegion = entrance.sourceRegion,
                            destinationEntranceId =
                                entrance.destinationRegion.takeIf { destination ->
                                    (entrance.discovered == true ||
                                        domainState.revealEntranceDestinations) &&
                                        state.entrances.any { it.id == destination }
                                },
                            destinationLabel =
                                entrance.destinationRegion.takeIf {
                                    entrance.discovered == true ||
                                        domainState.revealEntranceDestinations
                                },
                            destinationRegion =
                                entrance.destinationRegion.takeIf {
                                    entrance.discovered == true ||
                                        domainState.revealEntranceDestinations
                                },
                            pairing =
                                if (
                                    entrance.discovered == true ||
                                        domainState.revealEntranceDestinations
                                ) {
                                    TrackerEntrancePairing.Known
                                } else {
                                    TrackerEntrancePairing.Hidden
                                },
                            discovery =
                                when (entrance.discovered) {
                                    true -> TrackerEntranceDiscovery.Discovered
                                    false -> TrackerEntranceDiscovery.Undiscovered
                                    null -> TrackerEntranceDiscovery.Unknown
                                },
                            access =
                                when (entrance.reachable) {
                                    true -> TrackerEntranceAccess.Reachable
                                    false -> TrackerEntranceAccess.Blocked
                                    null -> TrackerEntranceAccess.Unknown
                                },
                            eligibility = TrackerEntranceEligibility.Active,
                            direction =
                                when (entrance.direction) {
                                    "one_way" -> TrackerEntranceDirection.OneWay
                                    "coupled" -> TrackerEntranceDirection.Coupled
                                    else -> TrackerEntranceDirection.Unknown
                                },
                        )
                    },
                revealSeedPairings = domainState.revealEntranceDestinations,
                canRevealSeedPairings = state.entrances.any { it.discovered != true },
            ),
        diagnostics =
            listOfNotNull(domainState.universalTrackerDiagnostic?.message?.toTrackerErrorUiText()),
        externalMapPackMissing = state.externalMapPackMissing,
    )
}

private fun UniversalTrackerLocation.checkState(): TrackerCheckStateViewState =
    when {
        checked -> TrackerCheckStateViewState.Complete
        reachable == true -> TrackerCheckStateViewState.Available
        reachable == false -> TrackerCheckStateViewState.Unavailable
        else -> TrackerCheckStateViewState.Unknown
    }
