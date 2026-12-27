package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemGrid
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.packsanity.feature.packruntime.domain.model.modifierOverlayPaths
import dev.nattle.waystone.core.ui.UiText
import dev.nattle.waystone.core.ui.asUiText
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.item_status_acquired
import waystone.shared.generated.resources.item_status_consumable
import waystone.shared.generated.resources.item_status_not_acquired
import waystone.shared.generated.resources.item_status_progressive_off
import waystone.shared.generated.resources.item_status_progressive_stage
import waystone.shared.generated.resources.pack_setting_status_disabled
import waystone.shared.generated.resources.pack_setting_status_enabled
import waystone.shared.generated.resources.pack_settings_title

internal fun TrackerItem.toViewState(
    domainState: TrackerDomainState,
    isPackSetting: Boolean = false,
): TrackerItemViewState {
    val resolved = resolveItemState(domainState, isPackSetting)
    val quantity = resolved.quantity
    val hasImplicitOffStage = resolved.hasImplicitOffStage
    val isActive = resolved.isActive
    val stageIndex = resolved.stageIndex
    val stage = stageIndex?.let(stages::get)
    val packSettingControl =
        when (kind) {
            TrackerItemKind.Toggle -> TrackerPackSettingControl.Toggle
            TrackerItemKind.ToggleBadged -> TrackerPackSettingControl.ToggleBadged
            TrackerItemKind.CompositeToggle -> TrackerPackSettingControl.Composite
            TrackerItemKind.Consumable -> TrackerPackSettingControl.Quantity
            TrackerItemKind.ProgressiveToggle ->
                if (stages.isNotEmpty()) TrackerPackSettingControl.ProgressiveToggle
                else TrackerPackSettingControl.Toggle
            TrackerItemKind.Progressive ->
                if (stages.size > 1 || hasImplicitOffStage) TrackerPackSettingControl.Stage
                else null
            TrackerItemKind.Static,
            TrackerItemKind.Unknown -> null
        }
    val usesDisabledPresentation = !isActive && allowDisabled
    val resolvedDisabledImagePath = stage?.disabledImagePath ?: disabledImagePath
    val imagePath =
        if (usesDisabledPresentation) resolvedDisabledImagePath ?: stage?.imagePath ?: imagePath
        else stage?.imagePath ?: imagePath
    val activeImageModifiers = stage?.imageModifiers ?: imageModifiers
    val selectedImageModifiers =
        if (usesDisabledPresentation) {
            stage?.disabledImageModifiers
                ?: disabledImageModifiers
                ?: listOfNotNull(activeImageModifiers, "@disabled").joinToString(",")
        } else {
            activeImageModifiers
        }
    val presentationSettings = domainState.loadedPackage?.loadedPackage?.presentationSettings
    val status =
        when {
            isPackSetting && kind == TrackerItemKind.CompositeToggle ->
                if (resolved.compositeStage == 0) {
                    Res.string.pack_setting_status_disabled.asUiText()
                } else {
                    Res.string.pack_setting_status_enabled.asUiText()
                }
            isPackSetting &&
                (kind == TrackerItemKind.Toggle || kind == TrackerItemKind.ToggleBadged) ->
                if (isActive) {
                    Res.string.pack_setting_status_enabled.asUiText()
                } else {
                    Res.string.pack_setting_status_disabled.asUiText()
                }
            (kind == TrackerItemKind.Progressive || kind == TrackerItemKind.ProgressiveToggle) &&
                stage != null &&
                !isActive ->
                Res.string.item_status_progressive_off.asUiText(
                    stage.displayName ?: displayName,
                    stages.size,
                )
            (kind == TrackerItemKind.Progressive || kind == TrackerItemKind.ProgressiveToggle) &&
                stage != null ->
                Res.string.item_status_progressive_stage.asUiText(
                    stage.displayName ?: displayName,
                    stageIndex + 1,
                    stages.size,
                )
            kind == TrackerItemKind.Consumable ->
                Res.string.item_status_consumable.asUiText(displayName, quantity)
            isActive -> Res.string.item_status_acquired.asUiText(displayName)
            else -> Res.string.item_status_not_acquired.asUiText(displayName)
        }
    return TrackerItemViewState(
        id = id,
        label = stage?.displayName ?: displayName,
        status = status,
        imagePath = imagePath,
        imageBytes =
            imagePath?.let { path -> domainState.loadedPackage?.itemImageAssets?.get(path) },
        isActive = isActive,
        applyDisabledImageFilter = usesDisabledPresentation && resolvedDisabledImagePath == null,
        imageModifiers = selectedImageModifiers,
        overlayImageAssets =
            selectedImageModifiers
                .modifierOverlayPaths(presentationSettings?.disabledImageFilter ?: "grey")
                .associateWith { path ->
                    domainState.loadedPackage?.itemImageAssets?.get(path)
                }
                .filterValues { it != null }
                .mapValues { (_, bytes) -> checkNotNull(bytes) },
        disabledImageFilter = presentationSettings?.disabledImageFilter ?: "grey",
        smoothScaling = presentationSettings?.smoothScaling ?: false,
        overlayBackground = overlayBackground,
        overlayFontSize = overlayFontSize,
        overlayAlign = overlayAlign,
        quantity = quantity.takeIf { kind == TrackerItemKind.Consumable },
        canToggleActiveState =
            kind in
                setOf(
                    TrackerItemKind.Toggle,
                    TrackerItemKind.ToggleBadged,
                    TrackerItemKind.ProgressiveToggle,
                ),
        isPackSetting = isPackSetting,
        packSettingControl = packSettingControl,
        packSettingCanDecrease =
            when (packSettingControl) {
                TrackerPackSettingControl.Stage ->
                    loops || (if (hasImplicitOffStage) isActive else (stageIndex ?: 0) > 0)
                TrackerPackSettingControl.Quantity -> decrement > 0 && quantity > minQuantity
                else -> true
            },
        packSettingCanIncrease =
            when (packSettingControl) {
                TrackerPackSettingControl.Stage ->
                    loops ||
                        (hasImplicitOffStage && !isActive) ||
                        (stageIndex ?: stages.lastIndex) < stages.lastIndex
                TrackerPackSettingControl.Quantity ->
                    increment > 0 && (maxQuantity?.let { quantity < it } ?: true)
                TrackerPackSettingControl.ToggleBadged -> baseItemCode != null
                else -> true
            },
        packSettingLeftEnabled =
            kind == TrackerItemKind.CompositeToggle && (resolved.compositeStage and 1) != 0,
        packSettingRightEnabled =
            kind == TrackerItemKind.CompositeToggle && (resolved.compositeStage and 2) != 0,
    )
}

internal fun LoadedTrackerPackage.itemGroups(
    itemsByCode: Map<String, TrackerItem>,
    luaItemCodes: Set<String>,
): List<ItemGroup> {
    val structuredGroups = layoutGroups(itemsByCode, luaItemCodes)
    val rows = itemLayoutRows.mapNotNull { row ->
        row.filter { it in itemsByCode || it in luaItemCodes }.takeIf { it.isNotEmpty() }
    }
    val settingsRows = packSettingsLayoutRows.mapNotNull { row ->
        row.filter { it in itemsByCode }.takeIf { it.isNotEmpty() }
    }
    return buildList {
        if (structuredGroups.isNotEmpty()) addAll(structuredGroups)
        else ItemGroup(title = null, rows = rows).takeIf { rows.isNotEmpty() }?.let(::add)
        ItemGroup(
                title = Res.string.pack_settings_title.asUiText(),
                rows = settingsRows,
                isPackSettings = true,
            )
            .takeIf { settingsRows.isNotEmpty() }
            ?.let(::add)
    }
}

internal fun LoadedTrackerPackage.layoutGroups(
    itemsByCode: Map<String, TrackerItem>,
    luaItemCodes: Set<String>,
): List<ItemGroup> = itemLayoutGroups.mapNotNull { group ->
    val rows =
        group.rows.mapNotNull { row ->
            row.filter { it in itemsByCode || it in luaItemCodes }.takeIf { it.isNotEmpty() }
        }
    ItemGroup(
            title = group.title?.asUiText(),
            rows = rows,
            itemSize = group.itemSize,
            grid = group.grid,
            tabGroupId = group.tabGroupId,
            tabGroupTitle = group.tabGroupTitle?.asUiText(),
            tabTitle = group.tabTitle,
            tabPath = group.tabPath,
        )
        .takeIf { rows.isNotEmpty() || group.grid != null }
}

internal data class ItemGroup(
    val title: UiText?,
    val rows: List<List<String>>,
    val isPackSettings: Boolean = false,
    val itemSize: Int? = null,
    val grid: TrackerItemGrid? = null,
    val tabGroupId: String? = null,
    val tabGroupTitle: UiText? = null,
    val tabTitle: String? = null,
    val tabPath: List<dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemTab> =
        emptyList(),
)
