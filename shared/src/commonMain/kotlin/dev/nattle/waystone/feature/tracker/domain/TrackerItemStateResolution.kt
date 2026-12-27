package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind

/** Resolved progress shared by item text, image selection and setting controls. */
internal data class ResolvedTrackerItemState(
    val quantity: Int,
    val hasImplicitOffStage: Boolean,
    val isActive: Boolean,
    val stageIndex: Int?,
    val compositeStage: Int,
)

/** Pure resolution of server counts, Lua overrides, slot data and local pack settings. */
internal fun TrackerItem.resolveItemState(
    domainState: TrackerDomainState,
    isPackSetting: Boolean,
): ResolvedTrackerItemState {
    val luaState = domainState.luaItemStates[id]
    val quantity =
        codes
            .maxOfOrNull { code ->
                maxOf(
                    domainState.receivedItemCounts[code] ?: 0,
                    domainState.luaItemCounts[code] ?: 0,
                )
            }
            ?.let { providerQuantity ->
                if (kind == TrackerItemKind.Consumable) luaState?.acquiredCount ?: providerQuantity
                else providerQuantity
            } ?: luaState?.acquiredCount ?: 0
    val hasSlotData =
        domainState.loadedPackage?.luaSession == null &&
            codes.any { it in domainState.slotDataCodes }
    val hasImplicitOffStage =
        kind == TrackerItemKind.Progressive && allowDisabled && stages.isNotEmpty()
    val isActive =
        when {
            luaState != null -> luaState.active
            kind == TrackerItemKind.Static -> true
            isPackSetting &&
                kind == TrackerItemKind.Progressive &&
                id in domainState.packSettingStages -> true
            kind == TrackerItemKind.Progressive && stages.isNotEmpty() && !allowDisabled -> true
            else -> initiallyActive || quantity > 0 || hasSlotData
        }
    val stageIndex =
        when {
            stages.isEmpty() -> null
            luaState != null -> {
                val runtimeStage =
                    if (kind == TrackerItemKind.Progressive && allowDisabled) {
                        (luaState.currentStage - 1).coerceAtLeast(0)
                    } else {
                        luaState.currentStage
                    }
                runtimeStage.coerceIn(0, stages.lastIndex)
            }
            isPackSetting && id in domainState.packSettingStages ->
                domainState.packSettingStages.getValue(id).coerceIn(0, stages.lastIndex)
            kind == TrackerItemKind.Progressive -> {
                val startsActive = initiallyActive || hasSlotData
                val receivedStageOffset =
                    if (hasImplicitOffStage && !startsActive) (quantity - 1).coerceAtLeast(0)
                    else quantity
                (initialStageIndex + receivedStageOffset).coerceIn(0, stages.lastIndex)
            }
            else -> quantity.coerceAtMost(stages.lastIndex)
        }
    return ResolvedTrackerItemState(
        quantity = quantity,
        hasImplicitOffStage = hasImplicitOffStage,
        isActive = isActive,
        stageIndex = stageIndex,
        compositeStage = luaState?.currentStage ?: stageIndex ?: 0,
    )
}
