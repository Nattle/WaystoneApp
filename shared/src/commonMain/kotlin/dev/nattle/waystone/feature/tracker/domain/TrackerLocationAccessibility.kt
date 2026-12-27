package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.LuaRefreshProtectionException
import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocation
import dev.nattle.packsanity.feature.packruntime.domain.rules.MarkerState
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression

private data class LocationAccessNode(
    val id: String,
    val path: List<String>,
    val rules: List<RuleExpression>,
    val sequenceBreak: Boolean = false,
)

private class LocationAccessGraph(
    locations: List<TrackerLocation>,
    private val charge: () -> Unit = {},
) {
    val nodes = mutableListOf<LocationAccessNode>()
    private val exact = linkedMapOf<String, String>()
    private val regions = linkedMapOf<String, String>()
    private val parents = linkedMapOf<String, MutableMap<String, String>>()
    private val codes: Map<String, String?>

    init {
        fun registerParent(path: String) = parents.getOrPut(path) { linkedMapOf() }
        fun visit(location: TrackerLocation, parent: List<String>) {
            repeat(parent.size + 1) { charge() }
            val path = parent + location.name
            regions[path.joinToString("/")] = location.id
            nodes += LocationAccessNode(location.id, path, location.accessRules)
            // Match Lua seeding order: sections (including ref aliases), parent, then children.
            location.sections.forEach { section ->
                repeat(path.size + 1) { charge() }
                val sectionPath = path + section.name
                nodes +=
                    LocationAccessNode(
                        section.fullId,
                        sectionPath,
                        section.accessRules,
                        section.sequenceBreak,
                    )
                val aliases =
                    listOfNotNull(sectionPath.joinToString("/"), section.ref?.removePrefix("@"))
                aliases.forEach { alias ->
                    exact["@$alias"] = section.fullId
                    if ('/' in alias)
                        registerParent(alias.substringBeforeLast('/'))[
                            alias.substringAfterLast('/')] = section.fullId
                }
            }
            exact["@${path.joinToString("/")}"] = location.id
            registerParent(path.joinToString("/"))
            location.children.forEach { visit(it, path) }
        }
        locations.forEach { visit(it, emptyList()) }
        val canonical = nodes.associate { "@${it.id}" to it.id }
        val suffixRegions = linkedMapOf<String, String>()
        regions.forEach { (path, id) ->
            val segments = path.split('/')
            repeat(segments.size + 1) { charge() }
            segments.accessibilityPathCodes().forEach { code ->
                val pathCode = code.removePrefix("@")
                if (pathCode !in suffixRegions) suffixRegions[pathCode] = id
            }
        }
        val suffixParents = linkedMapOf<String, Map<String, String>>()
        parents.forEach { (path, sections) ->
            val segments = path.split('/')
            repeat(segments.size + 1) { charge() }
            segments.accessibilityPathCodes().forEach { code ->
                val pathCode = code.removePrefix("@")
                if (pathCode !in suffixParents) suffixParents[pathCode] = sections
            }
        }
        val candidates = buildSet {
            addAll(exact.keys)
            addAll(canonical.keys)
            nodes.forEach { addAll(it.path.accessibilityPathCodes()) }
            exact.keys.forEach { addAll(it.removePrefix("@").split('/').accessibilityPathCodes()) }
        }
        val firstByLeaf = linkedMapOf<String, String>()
        nodes.forEach { node ->
            charge()
            node.path.lastOrNull()?.let { if (it !in firstByLeaf) firstByLeaf[it] = node.id }
        }
        codes = candidates.associateWith { code ->
            charge()
            // Parsed @ rules resolve a region before attempting a section, even when an exact
            // section alias exists. Index suffixes once so large graphs retain bounded lookup.
            val path = code.removePrefix("@")
            regions[path]
                ?: suffixRegions[path]
                ?: exact[code]
                ?: canonical[code]
                ?: run {
                    if ('/' in path) {
                        val parent = path.substringBeforeLast('/')
                        // An exact or first suffix parent is authoritative even if sectionless.
                        (parents[parent] ?: suffixParents[parent])?.get(
                            path.substringAfterLast('/')
                        )
                    } else {
                        // Keep relative region references deterministic, without merging their
                        // access.
                        firstByLeaf[path]
                    }
                }
        }
    }

    fun resolve(
        baseInventory: Map<String, Int>,
        evaluator: RuleEvaluator,
        charge: () -> Unit = {},
    ): Map<String, Int> {
        val levels = mutableMapOf<String, Int>()
        val inventory = baseInventory.toMutableMap()
        codes.keys.forEach {
            charge()
            inventory.remove(it)
        }
        val codesById =
            codes.entries
                .filter {
                    charge()
                    it.value != null
                }
                .groupBy({ it.value!! }, { it.key })
        // Positive dependencies may form cycles. Start from zero on each inventory snapshot.
        repeat(nodes.size) {
            var changed = false
            nodes.forEach { node ->
                charge()
                node.rules.forEach { expression ->
                    charge()
                    when (expression) {
                        is RuleExpression.And -> expression.terms.forEach { charge() }
                        is RuleExpression.Or ->
                            expression.groups.forEach { group ->
                                charge()
                                group.terms.forEach { charge() }
                            }
                        is RuleExpression.Unsupported -> Unit
                    }
                }
                val level =
                    evaluator
                        .evaluate(node.rules, inventory, sequenceBreak = node.sequenceBreak)
                        .toAccessibilityLevel()
                if (level > (levels[node.id] ?: 0)) {
                    levels[node.id] = level
                    codesById[node.id].orEmpty().forEach {
                        charge()
                        inventory[it] = level
                    }
                    changed = true
                }
            }
            if (!changed) return levels
        }
        return levels
    }

    fun byCode(levels: Map<String, Int>): Map<String, Int> =
        codes.mapNotNull { (code, id) -> levels[id]?.let { code to it } }.toMap()
}

internal fun LoadedTrackerPackage.resolveLocationAccessibility(
    baseInventory: Map<String, Int>,
    ruleEvaluator: RuleEvaluator,
): Map<String, Int> =
    LocationAccessGraph(locations).let { it.byCode(it.resolve(baseInventory, ruleEvaluator)) }

internal fun List<String>.accessibilityPathCodes(): Set<String> =
    indices.mapTo(mutableSetOf()) { start -> "@${drop(start).joinToString("/")}" }

internal fun MarkerState.toAccessibilityLevel(): Int =
    when (this) {
        MarkerState.Accessible,
        MarkerState.Completed -> 6
        MarkerState.SequenceBreak -> 5
        MarkerState.Inspect -> 3
        MarkerState.Unavailable,
        MarkerState.Unknown,
        MarkerState.Pending -> 0
    }

internal fun List<RuleExpression>.isVisible(
    inventory: Map<String, Int>,
    ruleEvaluator: RuleEvaluator,
): Boolean = isEmpty() || ruleEvaluator.evaluate(this, inventory).isVisibleRuleMatch()

internal fun List<RuleExpression>.isForceInvisible(
    inventory: Map<String, Int>,
    ruleEvaluator: RuleEvaluator,
): Boolean = isNotEmpty() && ruleEvaluator.evaluate(this, inventory).isVisibleRuleMatch()

internal fun MarkerState.isVisibleRuleMatch(): Boolean =
    when (this) {
        MarkerState.Accessible,
        MarkerState.SequenceBreak,
        MarkerState.Inspect,
        MarkerState.Completed,
        MarkerState.Pending -> true
        MarkerState.Unavailable,
        MarkerState.Unknown -> false
    }

/** Rebuild Lua-backed location dependencies from zero so removed items cannot sustain cycles. */
internal fun LoadedTrackerPackage.resolveLuaLocationRules(
    session: LuaPackSession,
    baseInventory: Map<String, Int>,
    luaRules: Set<String>,
    providerCodes: Set<String>,
    evaluator: RuleEvaluator,
    logger: PopLogger,
): Map<String, Int> {
    // Construction has its own bound; evaluation and callback replay share a fixed allowance
    // independent of graph size. Replays have a smaller allowance so a large graph cannot
    // finance thousands of repeated snapshots.
    val budget = LocationRefreshBudget()
    fun charge(amount: Long = 1L) = budget.charge(amount)
    val graph = LocationAccessGraph(locations) { charge() }
    // Released large graphs need this headroom, but pack-controlled node counts cannot grow it.
    budget.finishConstruction()
    // Synchronize canonical object IDs only. A suffix alias can identify a different exact object.
    val emptyAccess = graph.nodes.associate { it.id to 0 }
    if (emptyAccess.isEmpty()) return session.ruleValues(luaRules, providerCodes) { charge(4_096) }
    while (true) {
        // Account for the host/native boundary as well as per-node graph work. The native
        // runtime independently bounds each synchronous call and all Lua calls in the refresh.
        repeat(emptyAccess.size) { charge() }
        val (values, notifications) =
            session.stageLocationAccessibility(
                emptyAccess.keys,
                beforeNativeCall = { charge(4_096) },
                beforeNotify = { charge(4_096) },
            ) {
                repeat(emptyAccess.size) { charge() }
                session.setLocationAccessibility(emptyAccess) { charge(4_096) }
                var previous = emptyMap<String, Int>()
                while (true) {
                    repeat(luaRules.size) { charge() }
                    repeat(providerCodes.size) { charge() }
                    val values = session.ruleValues(luaRules, providerCodes) { charge(4_096) }
                    repeat(baseInventory.size) { charge() }
                    repeat(values.size) { charge() }
                    val access = graph.resolve(baseInventory + values, evaluator) { charge() }
                    if (access == previous) return@stageLocationAccessibility values
                    repeat(emptyAccess.size) { charge() }
                    repeat(access.size) { charge() }
                    session.setLocationAccessibility(emptyAccess + access) { charge(4_096) }
                    previous = access
                }
                @Suppress("UNREACHABLE_CODE") emptyMap<String, Int>()
            }
        if (notifications == 0) return values
        budget.beginReplay()
        logger.debug("Lua location callbacks delivered: $notifications transitions")
    }
}

internal class LocationRefreshBudget {
    private var workRemaining = 1_000_000L
    private var replayRemaining = 20_000_000L
    private var replaying = false

    fun finishConstruction() {
        workRemaining += 100_000_000L
    }

    fun beginReplay() {
        replaying = true
    }

    fun charge(amount: Long = 1L) {
        workRemaining -= amount
        if (replaying) replayRemaining -= amount
        if (workRemaining < 0 || (replaying && replayRemaining < 0))
            throw LuaRefreshProtectionException("Lua refresh graph work limit exceeded")
    }
}
