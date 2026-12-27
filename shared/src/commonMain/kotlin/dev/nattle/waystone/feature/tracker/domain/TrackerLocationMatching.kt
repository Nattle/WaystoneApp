package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocation
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocationSection

internal fun TrackerLocation.matchCandidates(): Set<String> = buildSet {
    add(id)
    add(name)
    sections.forEach { section ->
        add(section.fullId)
        add(section.name)
        section.ref?.let(::add)
        addAll(section.hostedItems)
        addAll(section.mappedLocationIds.map(Long::toString))
    }
}

internal fun TrackerLocationSection.matchCandidates(): Set<String> = buildSet {
    add(fullId)
    add(name)
    ref?.let(::add)
    addAll(hostedItems)
    addAll(mappedLocationIds.map(Long::toString))
}

internal fun TrackerLocation.completionOrder(domainState: TrackerDomainState): Int? =
    completionOrderFor(matchCandidates(), domainState)

internal fun TrackerLocationSection.completionOrder(
    domainState: TrackerDomainState,
    location: TrackerLocation,
): Int? = completionOrderFor(matchCandidates() + location.id + location.name, domainState)

internal fun completionOrderFor(
    candidates: Set<String>,
    domainState: TrackerDomainState,
): Int? {
    val completionIndex =
        domainState.observedLocationChecks.indexOfLast { observed ->
            val observedKeys = buildSet {
                add(observed.locationId.toString())
                add(observed.locationName)
                domainState.serverLocationNamesById[observed.locationId]?.let(::add)
            }
            LocationMatchIndex(observedKeys).matchesAny(candidates)
        }
    return (completionIndex + 1).takeIf { completionIndex >= 0 }
}

internal fun TrackerLocationSection.isIncludedInSeed(seedLocationIds: Set<Long>?): Boolean =
    seedLocationIds == null ||
        mappedLocationIds.isEmpty() ||
        mappedLocationIds.any(seedLocationIds::contains)

internal class LocationMatchIndex(keys: Set<String>) {
    private val rawKeys = keys
    val isEmpty: Boolean = keys.isEmpty()
    private val normalizedCandidates = buildSet {
        keys.forEach { key ->
            val normalized = key.matchKey()
            add(normalized)
            normalized.forEachIndexed { index, character ->
                if (character == '-') {
                    normalized
                        .substring(index + 1)
                        .takeIf { it.length >= MIN_QUALIFIED_SUFFIX_LENGTH }
                        ?.let(::add)
                }
            }
        }
    }

    fun matchesAny(candidates: Set<String>): Boolean = candidates.any { candidate ->
        candidate in rawKeys || candidate.matchKey() in normalizedCandidates
    }

    fun matchingCount(candidates: Set<String>): Int = candidates.count { candidate ->
        candidate in rawKeys || candidate.matchKey() in normalizedCandidates
    }
}

private fun String.matchKey(): String =
    lowercase().replace("'", "").replace(NON_ALPHANUMERIC, "-").trim('-')

private val NON_ALPHANUMERIC = Regex("[^a-z0-9]+")
private const val MIN_QUALIFIED_SUFFIX_LENGTH = 8
