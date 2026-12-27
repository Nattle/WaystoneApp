package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerAction
import kotlinx.coroutines.withContext

internal fun TrackerDomainState.advancePackSetting(
    operationContext: TrackerDependencies,
    itemId: String,
    direction: Int = 1,
): TrackerDomainState {
    val loaded = loadedPackage?.loadedPackage ?: return this
    if (itemId !in loaded.packSettingsLayoutRows.flatten()) return this
    val item = loaded.items.firstOrNull { it.id == itemId } ?: return this
    if (item.stages.size < 2) return this
    val current = packSettingStages[itemId] ?: item.initialStageIndex
    val next = (current + direction).floorMod(item.stages.size)
    operationContext.logger.info("Pack setting advanced: $itemId -> $next")
    return copy(packSettingStages = packSettingStages + (itemId to next))
}

internal suspend fun TrackerDomainState.changeItemState(
    operationContext: TrackerDependencies,
    itemId: String,
    action: TrackerInteractionAction,
): TrackerDomainState {
    val session = loadedPackage?.luaSession
    if (session == null) {
        return advancePackSetting(
            operationContext,
            itemId,
            if (action == TrackerInteractionAction.Primary) 1 else -1,
        )
    }
    operationContext.logger.info("Lua item action: $itemId (${action.name})")
    withContext(operationContext.luaDispatcher) {
        session.changeItemState(itemId, action.toLuaAction())
    }
    return this
}

internal suspend fun TrackerDomainState.changeLocationSectionState(
    operationContext: TrackerDependencies,
    sectionId: String,
    action: TrackerInteractionAction,
): TrackerDomainState {
    val session = loadedPackage?.luaSession ?: return this
    operationContext.logger.info("Lua location section action: $sectionId (${action.name})")
    withContext(operationContext.luaDispatcher) {
        session.changeLocationSectionState(sectionId, action.toLuaAction())
    }
    return this
}

internal fun TrackerInteractionAction.toLuaAction(): LuaTrackerAction =
    when (this) {
        TrackerInteractionAction.Primary -> LuaTrackerAction.Primary
        TrackerInteractionAction.Secondary -> LuaTrackerAction.Secondary
    }
