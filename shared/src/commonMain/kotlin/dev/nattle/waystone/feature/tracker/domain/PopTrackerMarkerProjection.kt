package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem
import dev.nattle.packsanity.feature.packruntime.domain.model.modifierOverlayPaths
import dev.nattle.packsanity.feature.packruntime.domain.model.resolvedBorderThickness
import dev.nattle.packsanity.feature.packruntime.domain.model.usesPopTracker036Geometry
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.waystone.core.ui.asUiText

internal fun popTrackerMarkers(
    mapName: String,
    loaded: LoadedTrackerPackage,
    imported: ImportedTrackerPackage,
    domainState: TrackerDomainState,
    inventory: Map<String, Int>,
    providedHostedItems: Set<String>,
    checkedLocations: LocationMatchIndex,
    pendingLocations: LocationMatchIndex,
    itemsByCode: Map<String, TrackerItem>,
    ruleEvaluator: RuleEvaluator,
): List<TrackerMarkerViewState> {
    val map = loaded.maps.firstOrNull { it.name == mapName }
    val allowManualChecks =
        !domainState.isGoogleApprovalTestSession ||
            (imported.file.platformPath == null && imported.luaSession != null)
    return loaded.locations
        .flattenLocationTree()
        .filter { location -> location.visibilityRules.isVisible(inventory, ruleEvaluator) }
        .flatMap { location ->
            location.mapLocations
                .filter { mapLocation ->
                    mapLocation.mapName == mapName &&
                        mapLocation.restrictVisibilityRules.isVisible(inventory, ruleEvaluator) &&
                        !mapLocation.forceInvisibilityRules.isForceInvisible(
                            inventory,
                            ruleEvaluator,
                        )
                }
                .mapNotNull { mapLocation ->
                    val visibleSections =
                        location.sections.filter { section ->
                            section.isReferenceResolved &&
                                section.visibilityRules.isVisible(inventory, ruleEvaluator) &&
                                section.isIncludedInSeed(seedLocationIds = null)
                        }
                    if (location.sections.isNotEmpty() && visibleSections.isEmpty()) {
                        return@mapNotNull null
                    }
                    val checkSectionStates =
                        visibleSections
                            .filter { section -> section.itemCount > 0 }
                            .map { section ->
                                val accessState =
                                    ruleEvaluator.evaluate(
                                        rules =
                                            if (section.accessRules.isNotEmpty())
                                                section.accessRules
                                            else location.accessRules,
                                        inventory = inventory,
                                        sequenceBreak = section.sequenceBreak,
                                    )
                                val checkState =
                                    section.checkState(
                                        location = location,
                                        accessState = accessState,
                                        checkedLocations = checkedLocations,
                                        pendingLocations = pendingLocations,
                                        providedHostedItems = providedHostedItems,
                                        luaState = domainState.luaLocationStates[section.fullId],
                                    )
                                val checkIconPath = section.checkIconPath(checkState)
                                TrackerMarkerSegmentViewState(
                                    label = section.name,
                                    id = section.fullId,
                                    state = checkState,
                                    highlight =
                                        domainState.luaLocationHighlights[section.fullId]
                                            .toMarkerHighlight(),
                                    weight = section.itemCount.coerceAtLeast(1),
                                    canManuallyChangeState =
                                        allowManualChecks &&
                                            !section.isCompleteFromArchipelago(
                                                location = location,
                                                checkedLocations = checkedLocations,
                                            ),
                                    iconPath = checkIconPath,
                                    iconBytes = checkIconPath?.let(imported.mapImageAssets::get),
                                )
                            }
                    // A hosted-item-only section has no chest in the popup, but it can
                    // still determine the map marker's completion state. PopTracker
                    // considers such a section cleared once every hosted item is
                    // provided (for example, Pokémon Red/Blue's storage-backed Brock
                    // event). Keep this state out of `segments`, whose entries represent
                    // actual checks, so ordinary merchant inventories stay inventories.
                    val hostedOnlyLocationState =
                        if (checkSectionStates.isEmpty() && visibleSections.isNotEmpty()) {
                            visibleSections
                                .map { section ->
                                    val accessState =
                                        ruleEvaluator.evaluate(
                                            rules =
                                                if (section.accessRules.isNotEmpty()) {
                                                    section.accessRules
                                                } else {
                                                    location.accessRules
                                                },
                                            inventory = inventory,
                                            sequenceBreak = section.sequenceBreak,
                                        )
                                    section.checkState(
                                        location = location,
                                        accessState = accessState,
                                        checkedLocations = checkedLocations,
                                        pendingLocations = pendingLocations,
                                        providedHostedItems = providedHostedItems,
                                        luaState = domainState.luaLocationStates[section.fullId],
                                    )
                                }
                                .aggregateState()
                        } else {
                            null
                        }
                    // A location with only hosted items has no PopTracker chest/check
                    // icon. Do not replace its inventory with a synthetic check in
                    // Waystone's popup.
                    val sectionStates =
                        if (checkSectionStates.isNotEmpty() || visibleSections.isNotEmpty()) {
                            checkSectionStates
                        } else {
                            listOf(
                                TrackerMarkerSegmentViewState(
                                    label = location.name,
                                    state =
                                        location.checkState(
                                            accessState =
                                                ruleEvaluator.evaluate(
                                                    location.accessRules,
                                                    inventory,
                                                ),
                                            checkedLocations = checkedLocations,
                                            pendingLocations = pendingLocations,
                                        ),
                                    highlight =
                                        domainState.luaLocationHighlights[location.id]
                                            .toMarkerHighlight(),
                                )
                            )
                        }
                    val hostedItemGroups = visibleSections.mapNotNull { section ->
                        section.hostedItems
                            .mapNotNull { code ->
                                itemsByCode[code]?.toViewState(domainState)
                                    ?: domainState.luaHostedItems[code]?.let { item ->
                                        TrackerItemViewState(
                                            id = code,
                                            label = item.name,
                                            status = item.name.asUiText(),
                                            imagePath = item.iconPath,
                                            imageBytes =
                                                item.iconPath?.let(imported.itemImageAssets::get),
                                            isActive = item.providesCode,
                                            applyDisabledImageFilter = false,
                                            imageModifiers = item.iconModifiers,
                                            overlayImageAssets =
                                                item.iconModifiers
                                                    .modifierOverlayPaths(
                                                        loaded.presentationSettings
                                                            .disabledImageFilter
                                                    )
                                                    .associateWith { path ->
                                                        imported.itemImageAssets[path]
                                                    }
                                                    .filterValues { it != null }
                                                    .mapValues { (_, bytes) ->
                                                        checkNotNull(bytes)
                                                    },
                                            disabledImageFilter =
                                                loaded.presentationSettings.disabledImageFilter,
                                            overlayText = item.overlayText,
                                            smoothScaling =
                                                loaded.presentationSettings.smoothScaling,
                                        )
                                    }
                            }
                            .takeIf { items -> items.isNotEmpty() }
                            ?.let { items ->
                                TrackerMarkerHostedItemGroupViewState(
                                    label = section.name,
                                    items = items,
                                )
                            }
                    }
                    TrackerMarkerViewState(
                        id = location.id,
                        label = location.name,
                        xPx = mapLocation.xPx,
                        yPx = mapLocation.yPx,
                        state = hostedOnlyLocationState ?: sectionStates.aggregateState(),
                        highlight = sectionStates.aggregateHighlight(),
                        sizePx = mapLocation.sizePx ?: map?.defaultLocationSizePx ?: 32,
                        borderThicknessPx =
                            mapLocation.borderThicknessPx?.takeIf { it >= 0 }
                                ?: map?.defaultBorderThicknessPx
                                ?: 2,
                        resolvedBorderThicknessPx =
                            if (mapLocation.usesPopTracker036Geometry(map))
                                mapLocation.resolvedBorderThickness(map)
                            else null,
                        orientation =
                            mapLocation.orientation
                                ?: map?.defaultOrientation
                                ?: dev.nattle.packsanity.feature.packruntime.domain.model
                                    .MapMarkerOrientation
                                    .North,
                        shape =
                            mapLocation.shape
                                ?: map?.defaultShape
                                ?: dev.nattle.packsanity.feature.packruntime.domain.model
                                    .MapMarkerShape
                                    .Rect,
                        segments = sectionStates,
                        hostedItemGroups = hostedItemGroups,
                        isSelected = location.id == domainState.selectedMarkerId,
                    )
                }
        }
}
