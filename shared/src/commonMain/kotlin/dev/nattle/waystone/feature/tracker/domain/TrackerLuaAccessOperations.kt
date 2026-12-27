package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.rethrowRefreshProtection
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocation
import dev.nattle.packsanity.feature.packruntime.domain.model.mapNamesDepthFirst
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

internal suspend fun TrackerDomainState.refreshLuaAccess(
    operationContext: TrackerDependencies,
    force: Boolean,
    refreshLuaItemState: Boolean,
): TrackerDomainState {
    val imported = loadedPackage
    val session =
        imported?.luaSession
            ?: return copy(
                luaProviderCounts = emptyMap(),
                luaItemCounts = emptyMap(),
                luaItemStates = emptyMap(),
                luaHostedItems = emptyMap(),
                luaLocationStates = emptyMap(),
                luaLocationHighlights = emptyMap(),
                luaAccessibleRuleCodes = emptySet(),
                luaRuleValues = emptyMap(),
            )
    return withContext(operationContext.luaDispatcher) {
        session.withRefresh {
            val providerCounts = buildMap {
                if (session.usesArchipelagoItemHandlers) return@buildMap
                if (connectionStatus == TrackerConnectionStatus.Connected) {
                    // Packs without item/reset callbacks use mapped server counts as a fallback.
                    // Zeroes clear fallback item defaults before the server sends an item.
                    val parsedCodes =
                        imported.loadedPackage.archipelagoItemCodesById.values.flatten()
                    val runtimeCodes =
                        runCatching(session::archipelagoItemCodes)
                            .onFailure { error ->
                                operationContext.reportLuaFailure(
                                    "Could not read Lua Archipelago item mappings",
                                    error,
                                )
                            }
                            .getOrDefault(emptySet())
                    (parsedCodes + runtimeCodes).forEach { put(it, 0) }
                }
                // The pack's Clear handler owns the mapping from slot data to items.
                putAll(receivedItemCounts)
            }
            if (!force && providerCounts == luaProviderCounts)
                return@withRefresh this@refreshLuaAccess
            val ruleCodes = imported.loadedPackage.locations.flatMap { it.ruleCodes() }.toSet()
            val luaRules = ruleCodes.filterTo(mutableSetOf()) { it.matches(LUA_RULE_PATTERN) }
            val providerRules =
                ruleCodes.filterTo(mutableSetOf()) { code ->
                    !code.startsWith("@") && code !in luaRules
                }
            val startedAt = TimeSource.Monotonic.markNow()
            session.setProviderCounts(providerCounts)
            // Local item or map changes can trigger frame handlers without a server packet.
            session.runFrame()
            val itemCodes =
                if (refreshLuaItemState) {
                    imported.loadedPackage.items.flatMapTo(mutableSetOf()) { it.codes }
                } else {
                    emptySet()
                }
            val resolvedRuleValues = runCatching {
                imported.loadedPackage.resolveLuaLocationRules(
                    session,
                    providerCounts,
                    luaRules,
                    itemCodes + providerRules,
                    operationContext.ruleEvaluator,
                    operationContext.logger,
                )
            }
                .onFailure { error ->
                    operationContext.reportLuaFailure("Lua location rule refresh failed", error)
                }
                .getOrDefault(emptyMap())
            session.drainCallbackErrors().forEach { message ->
                operationContext.onRuntimeFailure()
                operationContext.logger.warn("Lua rule snapshot reported an error: $message")
            }
            val itemCounts =
                if (refreshLuaItemState) resolvedRuleValues.filterKeys(itemCodes::contains)
                else luaItemCounts
            val locationHighlights = session.locationHighlights()
            val itemStates = runCatching {
                session.itemStates(imported.loadedPackage.items.mapTo(mutableSetOf()) { it.id })
            }
                .onFailure { error ->
                    operationContext.reportLuaFailure("Lua item snapshot failed", error)
                }
                .getOrDefault(emptyMap())
            val hostedItems = runCatching {
                val loaded = imported.loadedPackage
                val jsonCodes = loaded.items.flatMapTo(mutableSetOf()) { it.codes + it.id }
                val layoutCodes =
                    (if (loaded.itemLayoutGroups.isEmpty()) loaded.itemLayoutRows.flatten()
                        else loaded.itemLayoutGroups.flatMap { it.rows.flatten() })
                        .filterTo(mutableSetOf()) { it.isNotBlank() && it !in jsonCodes }
                session.hostedItems(loaded.locations.hostedItemCodes() + layoutCodes)
            }
                .onFailure { error ->
                    operationContext.reportLuaFailure("Lua hosted item snapshot failed", error)
                }
                .getOrDefault(emptyMap())
            val locationStates = runCatching {
                session.locationStates(imported.loadedPackage.locations.sectionIds())
            }
                .onFailure { error ->
                    operationContext.reportLuaFailure("Lua location snapshot failed", error)
                }
                .getOrDefault(emptyMap())
            val values = (luaRules + providerRules).associateWith { resolvedRuleValues[it] ?: 0 }
            val accessible = values.filterValues { it != 0 }.keys
            operationContext.logger.info(
                "Lua rule state refreshed in ${startedAt.elapsedNow().inWholeMilliseconds}ms: " +
                    "${accessible.size}/${values.size} runtime-backed rules active, " +
                    "${itemCodes.size} item codes, ${hostedItems.size} Lua hosted items"
            )
            copy(
                luaProviderCounts = providerCounts,
                luaItemCounts = itemCounts,
                luaItemStates = itemStates,
                luaHostedItems = hostedItems,
                luaLocationStates = locationStates,
                luaLocationHighlights = locationHighlights,
                luaAccessibleRuleCodes = accessible,
                luaRuleValues = values,
            )
        }
    }
}

/** Slot data can trigger AddLayouts callbacks after the initial pack load. */
internal suspend fun TrackerDomainState.refreshLuaRegisteredPackage(
    operationContext: TrackerDependencies,
    force: Boolean,
): TrackerDomainState {
    if (!force) return this
    val imported = loadedPackage ?: return this
    val session = imported.luaSession ?: return this
    val resolver = imported.luaPackageResolver ?: return this
    return withContext(operationContext.luaDispatcher) {
        val registrations = session.registeredPaths()
        if (registrations.events == imported.luaRegistrations?.events)
            return@withContext this@refreshLuaRegisteredPackage
        runCatching { resolver.resolve(registrations) }
            .fold(
                onSuccess = { refreshed ->
                    operationContext.logger.info(
                        "Refreshed PopTracker presentation after runtime layout changes: " +
                            "${refreshed.mapViews.mapNamesDepthFirst().size} maps, " +
                            "${refreshed.itemLayoutGroups.size} item groups"
                    )
                    val refreshedImport =
                        imported.copy(
                            loadedPackage = refreshed,
                            luaRegistrations = registrations,
                        )
                    copy(
                        loadedPackage = refreshedImport,
                        selectedMapName =
                            selectedMapName?.takeIf { selected ->
                                selected in refreshed.mapViews.mapNamesDepthFirst()
                            }
                                ?: refreshed.defaultMapName(
                                    refreshed.mapNamesForSeed(seedLocationIds = null)
                                ),
                    )
                },
                onFailure = { error ->
                    operationContext.reportLuaFailure(
                        "Could not refresh runtime-selected pack layouts",
                        error,
                    )
                    this@refreshLuaRegisteredPackage
                },
            )
    }
}

private fun TrackerDependencies.reportLuaFailure(message: String, error: Throwable) {
    if (error is CancellationException) throw error
    error.rethrowRefreshProtection()
    onRuntimeFailure()
    logger.error(message, error)
}

internal fun TrackerLocation.ruleCodes(): List<String> = buildList {
    addAll(accessRules.ruleCodes())
    addAll(visibilityRules.ruleCodes())
    sections.forEach { section ->
        addAll(section.accessRules.ruleCodes())
        addAll(section.visibilityRules.ruleCodes())
    }
    mapLocations.forEach { mapLocation ->
        addAll(mapLocation.restrictVisibilityRules.ruleCodes())
        addAll(mapLocation.forceInvisibilityRules.ruleCodes())
    }
    children.forEach { child -> addAll(child.ruleCodes()) }
}

internal fun List<RuleExpression>.ruleCodes(): List<String> = flatMap { expression ->
    when (expression) {
        is RuleExpression.And -> expression.terms.map { it.code }
        is RuleExpression.Or -> expression.groups.flatMap { group -> group.terms.map { it.code } }
        is RuleExpression.Unsupported -> emptyList()
    }
}

internal fun List<TrackerLocation>.sectionIds(): Set<String> = buildSet {
    fun collect(location: TrackerLocation) {
        location.sections.forEach { add(it.fullId) }
        location.children.forEach(::collect)
    }
    forEach(::collect)
}

internal fun List<TrackerLocation>.hostedItemCodes(): Set<String> =
    flatMapTo(mutableSetOf()) { location ->
        location.sections.flatMap { it.hostedItems } + location.children.hostedItemCodes()
    }

private val LUA_RULE_PATTERN = Regex("""^\^?\$[A-Za-z_][A-Za-z0-9_]*(?:\|.+)?""")
