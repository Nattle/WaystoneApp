package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.flattenMapViews
import dev.nattle.packsanity.feature.packruntime.domain.model.mapNamesDepthFirst
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal fun TrackerDomainState.defaultMapName(): String? =
    universalTrackerState?.map?.let { map ->
        map.activeMapId ?: map.maps.firstOrNull()?.id
    }
        ?: loadedPackage?.loadedPackage?.let { loaded ->
            loaded.defaultMapName(availableMapNames())
        }

internal fun TrackerDomainState.selectMap(
    operationContext: TrackerDependencies,
    requestedMapName: String,
): TrackerDomainState {
    val mapNames = availableMapNames()
    val resolvedMapName = mapNames.firstOrNull { it == requestedMapName }
    operationContext.logger.info("Map selection requested")
    if (resolvedMapName == null) {
        return withConnectionLog("Map selection ignored")
    }
    if (resolvedMapName == selectedMapName) {
        return if (selectedMarkerId == null) this else copy(selectedMarkerId = null)
    }
    return navigateToMap(resolvedMapName).withConnectionLog("Map selected")
}

internal fun TrackerDomainState.navigateBack(
    operationContext: TrackerDependencies
): TrackerDomainState {
    val previousMap =
        mapBackStack.lastOrNull()
            ?: run {
                operationContext.logger.info("Map back ignored: history is empty")
                return this
            }
    operationContext.logger.info("Map back selected")
    return copy(
            selectedMapName = previousMap,
            mapBackStack = mapBackStack.dropLast(1),
            selectedMarkerId = null,
        )
        .withConnectionLog("Map back selected")
}

internal fun TrackerDomainState.selectRelativeMap(
    operationContext: TrackerDependencies,
    delta: Int,
): TrackerDomainState {
    val mapNames = availableMapNames()
    if (mapNames.isEmpty()) {
        operationContext.logger.info("Map gesture ignored: no maps loaded")
        return this
    }
    val currentIndex = selectedMapName?.let(mapNames::indexOf)?.takeIf { it >= 0 } ?: 0
    val nextIndex = (currentIndex + delta).floorMod(mapNames.size)
    val nextMap = mapNames[nextIndex]
    operationContext.logger.info("Map gesture selected")
    if (nextMap == selectedMapName) return this
    return navigateToMap(nextMap).withConnectionLog("Map selected")
}

internal fun TrackerDomainState.navigateToMap(mapName: String): TrackerDomainState {
    val updatedBackStack =
        selectedMapName?.let { (mapBackStack + it).takeLast(MAP_BACK_STACK_SIZE) } ?: mapBackStack
    return copy(
        selectedMapName = mapName,
        mapBackStack = updatedBackStack,
        selectedMarkerId = null,
    )
}

internal fun TrackerDomainState.applyMovementPayload(
    operationContext: TrackerDependencies,
    key: String?,
    payload: JsonElement,
): TrackerDomainState {
    val candidates = payload.movementCandidates(key)
    if (candidates.isEmpty()) return this
    val allowNumericMapIndex = key?.isSlotCurrentMapKey() == true
    val resolvedMapName = candidates.firstNotNullOfOrNull { candidate ->
        loadedPackage?.loadedPackage?.movementMapNamesByRoom?.get(candidate)
            ?: resolveMapName(candidate, allowNumericMapIndex)
    }
    if (resolvedMapName == null) {
        operationContext.logger.info("Movement payload ignored")
        return withConnectionLog("Movement map ignored")
    }
    operationContext.logger.info("Movement payload resolved")
    if (resolvedMapName == selectedMapName) return copy(selectedMarkerId = null)
    return navigateToMap(resolvedMapName).withConnectionLog("Movement selected map")
}

internal fun TrackerDomainState.resolveMapName(
    candidate: String,
    allowNumericMapIndex: Boolean,
): String? {
    val loaded = loadedPackage?.loadedPackage ?: return null
    val normalizedCandidate = candidate.mapMatchKey()
    if (normalizedCandidate.isBlank()) return null
    if (allowNumericMapIndex)
        resolveNumericMapName(candidate)?.let {
            return it
        }
    val mapByName =
        loaded.maps
            .firstOrNull { map ->
                map.name.mapMatchKey() == normalizedCandidate ||
                    map.imagePath
                        ?.substringAfterLast('/')
                        ?.substringBeforeLast('.')
                        ?.mapMatchKey() == normalizedCandidate
            }
            ?.name
    if (mapByName != null) return mapByName
    val matchingView =
        loaded.mapViews.flattenMapViews().firstOrNull { view ->
            view.title.mapMatchKey() == normalizedCandidate ||
                view.mapNames.any { it.mapMatchKey() == normalizedCandidate }
        }
    return matchingView?.let(::listOf)?.mapNamesDepthFirst()?.firstOrNull {
        it in availableMapNames()
    }
}

internal fun TrackerDomainState.resolveNumericMapName(candidate: String): String? {
    val numericIndex = candidate.trim().toIntOrNull() ?: return null
    val available = availableMapNames()
    val oneBasedMapName = (numericIndex - 1).takeIf { it in available.indices }?.let(available::get)
    if (oneBasedMapName != null) return oneBasedMapName
    return numericIndex.takeIf { it in available.indices }?.let(available::get)
}

internal fun TrackerDomainState.availableMapNames(): List<String> {
    universalTrackerState
        ?.map
        ?.maps
        ?.map { it.id }
        ?.takeIf { it.isNotEmpty() }
        ?.let {
            return it
        }
    val loaded = loadedPackage?.loadedPackage ?: return emptyList()
    return loaded.mapNamesForSeed(seedLocationIds)
}

internal fun Int.floorMod(modulus: Int): Int = ((this % modulus) + modulus) % modulus

internal fun JsonElement.movementCandidates(key: String? = null): List<String> {
    if (key != null && !key.isMovementKey()) return emptyList()
    return movementCandidatesFromValue()
}

internal fun JsonElement.movementCandidatesFromValue(parentKey: String? = null): List<String> =
    when (this) {
        is JsonPrimitive ->
            contentOrNull
                ?.takeIf { parentKey == null || parentKey.isMovementKey() }
                ?.let(::listOf)
                .orEmpty()
        is JsonArray -> flatMap { it.movementCandidatesFromValue(parentKey) }
        is JsonObject ->
            entries.flatMap { (key, value) ->
                when {
                    key.isMovementKey() -> value.movementCandidatesFromValue(key)
                    value is JsonObject || value is JsonArray ->
                        value.movementCandidatesFromValue(null)
                    else -> emptyList()
                }
            }
    }.distinct()

internal fun String.isMovementKey(): Boolean {
    val normalized = mapMatchKey()
    return normalized.startsWith("celesteopenroom") ||
        normalized in MOVEMENT_KEYS ||
        MOVEMENT_KEY_SUFFIXES.any { normalized.endsWith(it) }
}

internal fun String.isSlotCurrentMapKey(): Boolean =
    Regex("""^Slot:\d+:Current Map$""", RegexOption.IGNORE_CASE).matches(trim())

internal fun String.mapMatchKey(): String =
    lowercase().replace("'", "").replace(Regex("[^a-z0-9]+"), "")

internal fun String.storageKeyPrefix(): String =
    lowercase().replace("'", "").replace(Regex("[^a-z0-9_-]+"), "_").trim('_', '-')

internal fun String.celesteStorageAlias(): String =
    if (endsWith(')')) substringAfterLast('(').removeSuffix(")") else this

private const val MAP_BACK_STACK_SIZE = 50

private val MOVEMENT_KEYS =
    setOf(
        "area",
        "currentarea",
        "currentlocation",
        "currentmap",
        "currentroom",
        "currentstage",
        "currentzone",
        "location",
        "map",
        "room",
        "scene",
        "screen",
        "stage",
        "zone",
    )

private val MOVEMENT_KEY_SUFFIXES =
    setOf(
        "currentarea",
        "currentlocation",
        "currentmap",
        "currentroom",
        "currentscreen",
        "currentstage",
        "currentzone",
    )
