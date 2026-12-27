package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocation
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.waystone.core.ui.asUiText
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.check_location_fallback

internal fun reducePopTrackerChecks(
    loaded: LoadedTrackerPackage,
    mapNames: List<String>,
    domainState: TrackerDomainState,
    inventory: Map<String, Int>,
    providedHostedItems: Set<String>,
    checkedLocations: LocationMatchIndex,
    pendingLocations: LocationMatchIndex,
    ruleEvaluator: RuleEvaluator,
): TrackerChecksViewState {
    val locations = loaded.locations.flattenLocationTree()
    val canonicalSectionsById =
        locations
            .flatMap { location ->
                location.sections
                    .filter { it.ref == null }
                    .map { section ->
                        section.fullId to (location to section)
                    }
            }
            .toMap()
    val mappedGroups = mapNames.mapNotNull { mapName ->
        val rows =
            locations
                .filter { location -> location.visibilityRules.isVisible(inventory, ruleEvaluator) }
                .flatMap { location ->
                    location.mapLocations
                        .filter { mapLocation ->
                            mapLocation.mapName == mapName &&
                                mapLocation.restrictVisibilityRules.isVisible(
                                    inventory,
                                    ruleEvaluator,
                                ) &&
                                !mapLocation.forceInvisibilityRules.isForceInvisible(
                                    inventory,
                                    ruleEvaluator,
                                )
                        }
                        .flatMap { mapLocation ->
                            val visibleSections =
                                location.sections.filter { section ->
                                    section.isReferenceResolved &&
                                        section.visibilityRules.isVisible(
                                            inventory,
                                            ruleEvaluator,
                                        ) &&
                                        section.isIncludedInSeed(domainState.seedLocationIds)
                                }
                            if (location.sections.isNotEmpty() && visibleSections.isEmpty()) {
                                return@flatMap emptyList()
                            }
                            visibleSections
                                .map { section ->
                                    val (checkLocation, checkSection) =
                                        canonicalSectionsById[section.fullId]
                                            ?: (location to section)
                                    val state =
                                        checkSection.checkState(
                                            location = checkLocation,
                                            accessState =
                                                ruleEvaluator.evaluate(
                                                    rules =
                                                        if (checkSection.accessRules.isNotEmpty()) {
                                                            checkSection.accessRules
                                                        } else {
                                                            checkLocation.accessRules
                                                        },
                                                    inventory = inventory,
                                                    sequenceBreak = checkSection.sequenceBreak,
                                                ),
                                            checkedLocations = checkedLocations,
                                            pendingLocations = pendingLocations,
                                            providedHostedItems = providedHostedItems,
                                            luaState =
                                                domainState.luaLocationStates[checkSection.fullId],
                                        )
                                    TrackerCheckViewState(
                                        id = checkSection.fullId,
                                        label = checkSection.name,
                                        mapLabel = loaded.prettyMapName(mapName),
                                        state = state,
                                        checkCount = checkSection.itemCount.coerceAtLeast(1),
                                        completionOrder =
                                            checkSection.completionOrder(
                                                domainState,
                                                checkLocation,
                                            ),
                                    )
                                }
                                .ifEmpty {
                                    val state =
                                        location.checkState(
                                            accessState =
                                                ruleEvaluator.evaluate(
                                                    location.accessRules,
                                                    inventory,
                                                ),
                                            checkedLocations = checkedLocations,
                                            pendingLocations = pendingLocations,
                                        )
                                    listOf(
                                        TrackerCheckViewState(
                                            id = location.id,
                                            label = location.name,
                                            mapLabel = loaded.prettyMapName(mapName),
                                            state = state,
                                            completionOrder = location.completionOrder(domainState),
                                        )
                                    )
                                }
                        }
                }
        rows
            .distinctBy { it.id }
            .takeIf { it.isNotEmpty() }
            ?.let {
                TrackerCheckGroupViewState(
                    mapId = mapName,
                    mapLabel = loaded.prettyMapName(mapName),
                    checks = it,
                )
            }
    }
    val allGroups =
        if (
            domainState.checksFilter.groupDuplicateChecks &&
                domainState.checksFilter.view != TrackerChecksView.MapSummary
        ) {
            mappedGroups.groupDuplicateCheckOccurrences(locations.summaryMapIds(mapNames))
        } else {
            mappedGroups
        }
    // A mapped pack owns its check presentation, even if its current rules hide every row.
    // Server rows are only the mapless fallback.
    if (allGroups.isEmpty() && mapNames.isEmpty()) return reduceServerChecks(domainState)
    val filteredGroups = allGroups.applyChecksFilter(domainState.checksFilter)
    val completedChecks =
        allGroups
            .flatMap { it.checks }
            .filter { it.state == TrackerCheckStateViewState.Complete }
            .sortedWith(
                compareByDescending<TrackerCheckViewState> { it.completionOrder != null }
                    .thenByDescending { it.completionOrder ?: Int.MIN_VALUE }
                    .thenBy { it.mapLabel }
                    .thenBy { it.label }
            )
            .distinctBy { it.id }
    return TrackerChecksViewState(
        filter = domainState.checksFilter,
        totalCheckCount =
            allGroups.flatMap { it.checks }.distinctBy { it.id }.sumOf { it.checkCount },
        mapGroups = filteredGroups,
        completedChecks = completedChecks,
    )
}

/**
 * Archipelago's Connected packet is the only source of this fallback's membership. The data package
 * merely supplies names; it must never create rows because it includes locations that are not
 * necessarily in this player's generated slot.
 */
internal fun reduceServerChecks(domainState: TrackerDomainState): TrackerChecksViewState {
    val missing =
        domainState.serverMissingLocationIds
            ?: return TrackerChecksViewState(filter = domainState.checksFilter)
    val checked =
        domainState.serverCheckedLocationIds
            ?: return TrackerChecksViewState(filter = domainState.checksFilter)
    val checks =
        (missing + checked).sorted().map { locationId ->
            TrackerCheckViewState(
                id = "server/$locationId",
                label = domainState.serverLocationNamesById[locationId] ?: "Location #$locationId",
                labelText =
                    if (locationId in domainState.serverLocationNamesById) null
                    else Res.string.check_location_fallback.asUiText(locationId),
                mapLabel = "",
                state =
                    if (locationId in checked) TrackerCheckStateViewState.Complete
                    else TrackerCheckStateViewState.Unknown,
                completionOrder =
                    domainState.observedLocationChecks
                        .indexOfLast {
                            it.locationId == locationId
                        }
                        .let { index -> (index + 1).takeIf { index >= 0 } },
            )
        }
    val allGroups =
        checks
            .takeIf { it.isNotEmpty() }
            ?.let { serverChecks ->
                listOf(
                    TrackerCheckGroupViewState(
                        mapId = "__waystone_server_checks__",
                        mapLabel = "",
                        checks = serverChecks,
                        isServerSupplied = true,
                    )
                )
            }
            .orEmpty()
    // The server deliberately does not provide reachability, so Unknown is not red.
    val displayedGroups = allGroups.applyChecksFilter(domainState.checksFilter)
    val completed =
        checks
            .filter { it.state == TrackerCheckStateViewState.Complete }
            .sortedWith(
                compareByDescending<TrackerCheckViewState> { it.completionOrder != null }
                    .thenByDescending { it.completionOrder ?: Int.MIN_VALUE }
                    .thenBy { it.label }
            )
    return TrackerChecksViewState(
        filter = domainState.checksFilter,
        totalCheckCount = checks.size,
        mapGroups = displayedGroups,
        completedChecks = completed,
    )
}

/**
 * Remove aggregate-map duplicates before grouping. Some packs include a full-game overview map
 * alongside their area maps; its repeated entries should not make every check look shared.
 */
internal fun List<TrackerCheckGroupViewState>.groupDuplicateCheckOccurrences(
    summaryMapIds: Set<String> = mapCheckIds().summaryMapIds()
): List<TrackerCheckGroupViewState> {
    val nonSummaryGroups = filterNot { it.mapId in summaryMapIds }
    val nonSummaryCheckIds = nonSummaryGroups.flatMap { it.checks }.mapTo(mutableSetOf()) { it.id }
    val groupsWithoutSummaryDuplicates = mapNotNull { group ->
        if (group.mapId !in summaryMapIds) {
            group
        } else {
            group.copy(checks = group.checks.filterNot { it.id in nonSummaryCheckIds }).takeIf {
                it.checks.isNotEmpty()
            }
        }
    }
    val sharedCheckIds =
        nonSummaryGroups
            .flatMap { group -> group.checks.map { check -> check.id to group.mapId } }
            .groupBy({ it.first }, { it.second })
            .filterValues { mapIds -> mapIds.toSet().size >= MinMapsForGroup }
            .keys
    val mapLabelsByCheckId =
        nonSummaryGroups
            .flatMap { group ->
                group.checks.map { check ->
                    check.id to check.mapLabel.ifBlank { group.mapLabel }
                }
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, labels) -> labels.filter { it.isNotBlank() }.distinct() }
    val sharedChecks =
        nonSummaryGroups
            .flatMap { it.checks }
            .distinctBy { it.id }
            .filter { it.id in sharedCheckIds }
            .map { check ->
                check.copy(occurrenceMapLabels = mapLabelsByCheckId[check.id].orEmpty())
            }
    val mapGroups = groupsWithoutSummaryDuplicates.mapNotNull { group ->
        group.copy(checks = group.checks.filterNot { it.id in sharedCheckIds }).takeIf {
            it.checks.isNotEmpty()
        }
    }
    return buildList {
        if (sharedChecks.isNotEmpty()) {
            add(
                TrackerCheckGroupViewState(
                    mapId = "waystone:shared-checks",
                    mapLabel = "",
                    checks = sharedChecks,
                    isSharedChecksGroup = true,
                )
            )
        }
        addAll(mapGroups)
    }
}

/**
 * Read the pack's placements before visibility rules hide individual markers. This keeps an
 * overview map's classification stable as the player's inventory changes.
 */
internal fun List<TrackerLocation>.summaryMapIds(mapNames: List<String>): Set<String> {
    val idsByMap = mapNames.associateWith { mutableSetOf<String>() }
    val canonicalMapsByCheckId = mutableMapOf<String, MutableSet<String>>()
    val referenceMapsByCheckId = mutableMapOf<String, MutableSet<String>>()
    forEach { location ->
        val sections = location.sections.filter { it.isReferenceResolved }
        location.mapLocations
            .map { it.mapName }
            .distinct()
            .forEach { mapId ->
                val ids = idsByMap[mapId] ?: return@forEach
                if (location.sections.isEmpty()) ids += location.id
                sections.forEach { section ->
                    ids += section.fullId
                    val mapsByCheckId =
                        if (section.ref == null) canonicalMapsByCheckId else referenceMapsByCheckId
                    mapsByCheckId.getOrPut(section.fullId, ::mutableSetOf) += mapId
                }
            }
    }
    val coverageSummaries = idsByMap.mapValues { it.value.toSet() }.summaryMapIds()
    // A pack can keep canonical sections on a chapter overview and place refs on detailed
    // maps. Those detailed maps may also contain checks absent from the overview.
    val referenceSummaries =
        idsByMap.keys.filter { candidateMapId ->
            val otherMapSizes = idsByMap.filterKeys { it != candidateMapId }.values.map { it.size }
            val largestOtherMapSize = otherMapSizes.maxOrNull() ?: 0
            val referencesFromOtherMaps =
                referenceMapsByCheckId.flatMap { (checkId, referenceMaps) ->
                    if (candidateMapId !in canonicalMapsByCheckId[checkId].orEmpty()) emptyList()
                    else referenceMaps.filter { it != candidateMapId }.map { checkId to it }
                }
            val referencedCheckCount = referencesFromOtherMaps.map { it.first }.toSet().size
            idsByMap.getValue(candidateMapId).size >= largestOtherMapSize * 2 &&
                referencedCheckCount >= largestOtherMapSize &&
                referencedCheckCount * 4 >= idsByMap.getValue(candidateMapId).size &&
                referencesFromOtherMaps.map { it.second }.toSet().size >= 2
        }
    return coverageSummaries + referenceSummaries
}

internal fun List<TrackerCheckGroupViewState>.mapCheckIds(): Map<String, Set<String>> =
    associate { group ->
        group.mapId to group.checks.map { it.id }.toSet()
    }

/** An overview covers nearly all checks on other maps and is much larger than any one map. */
internal fun Map<String, Set<String>>.summaryMapIds(): Set<String> {
    if (size < 3) return emptySet()
    return keys
        .mapNotNull { candidateMapId ->
            val candidateIds = getValue(candidateMapId)
            val otherMaps = filterKeys { it != candidateMapId }
            val otherCheckIds = otherMaps.values.flatten().toSet()
            val largestOtherMapSize = otherMaps.values.maxOf { it.size }
            candidateMapId.takeIf {
                otherCheckIds.isNotEmpty() &&
                    candidateIds.size >= largestOtherMapSize * 2 &&
                    candidateIds.count(otherCheckIds::contains) * 100 >= otherCheckIds.size * 95
            }
        }
        .toSet()
}

internal fun List<TrackerCheckGroupViewState>.groupByCheckId():
    Map<String, List<TrackerCheckViewState>> = flatMap { it.checks }.groupBy { it.id }

internal fun List<TrackerCheckGroupViewState>.applyChecksFilter(
    filter: TrackerChecksFilter
): List<TrackerCheckGroupViewState> {
    if (filter.statusFilters.isEmpty()) return this
    return mapNotNull { group ->
        group
            .copy(
                checks =
                    group.checks.filter { check ->
                        (TrackerChecksStatusFilter.Open !in filter.statusFilters ||
                            check.state != TrackerCheckStateViewState.Complete) &&
                            (TrackerChecksStatusFilter.Reachable !in filter.statusFilters ||
                                check.state.isReachableCheck())
                    }
            )
            .takeIf { it.checks.isNotEmpty() }
    }
}

private const val MinMapsForGroup = 2
