package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.packsanity.feature.packruntime.domain.model.modifierOverlayPaths
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.LuaMapMarkerAppearance.Diamond
import dev.nattle.waystone.feature.tracker.domain.LuaMapMarkerAppearance.Icon
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.content_body_format
import waystone.shared.generated.resources.content_diag_map_unavailable
import waystone.shared.generated.resources.content_diag_missing_asset
import waystone.shared.generated.resources.content_error_no_map_views
import waystone.shared.generated.resources.content_import_prompt
import waystone.shared.generated.resources.content_loading_package
import waystone.shared.generated.resources.content_title
import waystone.shared.generated.resources.map_er_legend

internal fun reducePopTrackerContent(
    domainState: TrackerDomainState,
    ruleEvaluator: RuleEvaluator,
): TrackerContentViewState {
    val loaded =
        domainState.loadedPackage?.loadedPackage
            ?: return TrackerContentViewState(
                title = Res.string.content_title.asUiText(),
                body =
                    if (domainState.isPackageLoading) {
                        Res.string.content_loading_package.asUiText()
                    } else {
                        Res.string.content_import_prompt.asUiText()
                    },
                checks = reduceServerChecks(domainState),
            )
    // PopTracker packs own check visibility through their Lua rules and slot-data callbacks.
    // Do not additionally hide mapped sections based on Connected.missing_locations: that
    // list is advisory transport state and can disagree with a pack's mappings.
    val mapNames = loaded.mapNamesForSeed(seedLocationIds = null)
    val selectedMapName =
        domainState.selectedMapName?.takeIf { it in mapNames } ?: loaded.defaultMapName(mapNames)
    val selectedMap = loaded.maps.firstOrNull { it.name == selectedMapName }
    val mapOptions =
        loaded.mapOptions(availableMapNames = mapNames, selectedMapName = selectedMapName)
    val mapImage =
        selectedMap?.imagePath?.let { imagePath ->
            TrackerMapImageViewState(
                mapName = selectedMap.name,
                path = imagePath,
                bytes = domainState.loadedPackage.mapImageAssets[imagePath],
                smoothScaling = loaded.presentationSettings.smoothMapScaling,
            )
        }
    val rawSlotDataCanDriveFallback = domainState.loadedPackage.luaSession == null
    val baseInventory =
        loaded.items
            .filter { it.initiallyActive }
            .flatMap { it.codes }
            .plus(domainState.receivedItemCodes)
            .plus(if (rawSlotDataCanDriveFallback) domainState.slotDataCodes else emptySet())
            .plus(domainState.luaAccessibleRuleCodes)
            .associateWith { 1 } +
            domainState.receivedItemCounts +
            // Lua snapshots contain the actual provider results, including zero.
            domainState.luaItemCounts +
            domainState.luaRuleValues
    val providedHostedItems = buildSet {
        baseInventory.forEach { (code, count) -> if (count > 0) add(code) }
        // A hosted toggle can be driven by pack callbacks even when a legacy server count
        // masks its provider value. Only hosted completion needs that boolean fallback.
        loaded.items.forEach { item ->
            val state = domainState.luaItemStates[item.id] ?: return@forEach
            if (
                state.active &&
                    item.kind in
                        setOf(
                            TrackerItemKind.Toggle,
                            TrackerItemKind.ToggleBadged,
                        )
            ) {
                addAll(item.codes)
            }
        }
        domainState.luaHostedItems.forEach { (code, item) ->
            if (item.providesCode) add(code)
            else if (domainState.loadedPackage.luaSession != null) remove(code)
        }
    }
    val inventory =
        baseInventory + loaded.resolveLocationAccessibility(baseInventory, ruleEvaluator)
    val itemsByCode = buildMap {
        loaded.items.forEach { item ->
            put(item.id, item)
            item.codes.forEach { code -> put(code, item) }
        }
    }
    val checkedLocations = LocationMatchIndex(domainState.checkedLocationKeys)
    val pendingLocations = LocationMatchIndex(domainState.pendingLocationKeys)
    val checks =
        reducePopTrackerChecks(
            loaded = loaded,
            mapNames = mapNames,
            domainState = domainState,
            inventory = inventory,
            providedHostedItems = providedHostedItems,
            checkedLocations = checkedLocations,
            pendingLocations = pendingLocations,
            ruleEvaluator = ruleEvaluator,
        )
    fun markersForMap(mapName: String) =
        popTrackerMarkers(
            mapName,
            loaded,
            domainState.loadedPackage,
            domainState,
            inventory,
            providedHostedItems,
            checkedLocations,
            pendingLocations,
            itemsByCode,
            ruleEvaluator,
        )
    val markers = selectedMapName?.let(::markersForMap).orEmpty()
    val mapLegend =
        loaded.embeddedLegendMap()?.let { (mapName, imagePath) ->
            TrackerMapLegendViewState(
                title = Res.string.map_er_legend.asUiText(),
                image =
                    TrackerMapImageViewState(
                        mapName = mapName,
                        path = imagePath,
                        bytes = domainState.loadedPackage.mapImageAssets[imagePath],
                        smoothScaling = loaded.presentationSettings.smoothMapScaling,
                    ),
                markers = markersForMap(mapName),
            )
        }
    val availableCount = markers.count { marker ->
        marker.state == TrackerCheckStateViewState.Available ||
            marker.state == TrackerCheckStateViewState.AvailableWithSequenceBreak ||
            marker.state == TrackerCheckStateViewState.Inspectable ||
            marker.state == TrackerCheckStateViewState.Mixed
    }
    val completeCount = markers.count { it.state == TrackerCheckStateViewState.Complete }
    val playerMarkers =
        domainState.luaMapMarkers.values
            .filter { it.mapName == selectedMapName }
            .map { marker ->
                val appearance = marker.appearance
                TrackerPlayerMarkerViewState(
                    id = "lua-${marker.key}",
                    xPx = marker.xPx,
                    yPx = marker.yPx,
                    sizePx =
                        when (appearance) {
                            is Diamond -> marker.sizePx?.toDouble() ?: POPTRACKER_MAP_MARKER_SIZE_PX
                            is Icon -> appearance.sizePx.toDouble()
                        },
                    iconPath = (appearance as? Icon)?.path,
                    iconBytes =
                        (appearance as? Icon)?.let {
                            domainState.loadedPackage.mapOverlayImageAssets[it.path]
                        },
                    coordinateOrigin = TrackerMapCoordinateOrigin.TopLeft,
                    scalesWithMap = false,
                    fallbackColorArgb = (appearance as? Diamond)?.colorArgb ?: 0xFFFF_FFFFL,
                    showDiamondFallback = true,
                    label = marker.label,
                )
            }
    val gridItemViews = mutableMapOf<String, TrackerItemViewState?>()
    val itemViews = mutableMapOf<Pair<String, Boolean>, TrackerItemViewState>()
    fun itemView(
        item: dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem,
        setting: Boolean = false,
    ) =
        itemViews.getOrPut(item.id to setting) {
            item.toViewState(domainState, isPackSetting = setting)
        }
    fun luaItemView(code: String): TrackerItemViewState? =
        domainState.luaHostedItems[code]?.let { item ->
            TrackerItemViewState(
                id = code,
                label = item.name,
                status = item.name.asUiText(),
                imagePath = item.iconPath,
                imageBytes = item.iconPath?.let { domainState.loadedPackage.itemImageAssets[it] },
                isActive = item.providesCode,
                applyDisabledImageFilter = false,
                imageModifiers = item.iconModifiers,
                overlayImageAssets =
                    item.iconModifiers
                        .modifierOverlayPaths(loaded.presentationSettings.disabledImageFilter)
                        .mapNotNull { path ->
                            domainState.loadedPackage.itemImageAssets[path]?.let { path to it }
                        }
                        .toMap(),
                disabledImageFilter = loaded.presentationSettings.disabledImageFilter,
                smoothScaling = loaded.presentationSettings.smoothScaling,
                overlayText = item.overlayText,
            )
        }
    val itemGroups =
        loaded.itemGroups(itemsByCode, domainState.luaHostedItems.keys).map { group ->
            TrackerItemGroupViewState(
                title = group.title,
                isPackSettings = group.isPackSettings,
                itemSize = group.itemSize,
                grid =
                    group.grid?.let { grid ->
                        TrackerItemGridViewState(
                            width = grid.width,
                            height = grid.height,
                            frozenColumnsWidth = grid.frozenColumnsWidth,
                            frozenRowsHeight = grid.frozenRowsHeight,
                            backgrounds = grid.backgrounds,
                            isCanvas = grid.isCanvas,
                            labels = grid.labels,
                            cells =
                                grid.cells.map { cell ->
                                    TrackerItemGridCellViewState(
                                        x = cell.x,
                                        y = cell.y,
                                        width = cell.width,
                                        height = cell.height,
                                        background = cell.background,
                                        depth = cell.depth,
                                        item =
                                            gridItemViews.getOrPut(cell.code) {
                                                itemsByCode[cell.code]?.let { itemView(it) }
                                                    ?: luaItemView(cell.code)
                                            },
                                    )
                                },
                        )
                    },
                tabGroupId = group.tabGroupId,
                tabGroupTitle = group.tabGroupTitle,
                tabTitle = group.tabTitle,
                tabPath = group.tabPath,
                rows =
                    group.rows.map { row ->
                        row.mapNotNull { code ->
                            itemsByCode[code]?.let { itemView(it, group.isPackSettings) }
                                ?: luaItemView(code)
                        }
                    },
            )
        }
    val itemRows = itemGroups.flatMap { it.rows }
    return TrackerContentViewState(
        title = loaded.pack.gameName.asUiText(),
        body =
            selectedMapName?.let {
                Res.string.content_body_format.asUiText(
                    loaded.prettyMapName(it),
                    availableCount,
                    completeCount,
                )
            } ?: Res.string.content_error_no_map_views.asUiText(),
        selectedMapName = selectedMapName,
        canNavigateBack = domainState.mapBackStack.isNotEmpty(),
        selectedMarkerId = domainState.selectedMarkerId,
        mapOptions = mapOptions,
        mapImage = mapImage,
        mapLegend = mapLegend,
        markers = markers,
        playerMarkers = playerMarkers,
        itemRows = itemRows,
        itemGroups = itemGroups,
        checks = checks,
        entrances =
            if (domainState.isGoogleApprovalTestSession) domainState.loadedPackage.previewEntrances
            else TrackerEntrancesViewState(),
        diagnostics =
            (loaded.diagnostics.map { it.toPackDiagnosticUiText() } +
                listOfNotNull(
                    domainState.selectedMapName
                        ?.takeIf { it !in mapNames }
                        ?.let { Res.string.content_diag_map_unavailable.asUiText(it) },
                    selectedMap
                        ?.imagePath
                        ?.takeIf { mapImage?.bytes == null }
                        ?.let { Res.string.content_diag_missing_asset.asUiText(it) },
                )),
    )
}

private const val POPTRACKER_MAP_MARKER_SIZE_PX = 12.0
