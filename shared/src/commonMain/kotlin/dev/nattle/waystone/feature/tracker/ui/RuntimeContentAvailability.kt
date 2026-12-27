package dev.nattle.waystone.feature.tracker.ui

internal data class RuntimeContentAvailability(
    val hasMaps: Boolean,
    val hasItems: Boolean,
    val hasChecks: Boolean,
    val hasEntrances: Boolean,
    val hasTracker: Boolean,
    val hasTextClient: Boolean,
) {
    val hasTrackerContent: Boolean
        get() = hasMaps || hasItems || hasChecks || hasEntrances

    val defaultDestination: RuntimeDestination
        get() =
            defaultRuntimeDestination(
                hasMaps = hasMaps,
                hasItems = hasItems,
                hasTracker = hasTracker,
                hasTextClient = hasTextClient,
                hasChecks = hasChecks,
                hasEntrances = hasEntrances,
            )

    fun resolveDestination(
        destination: RuntimeDestination,
        isUniversalTrackerLoading: Boolean,
    ): RuntimeDestination =
        when {
            // Keep the text client from flashing while the world loads.
            isUniversalTrackerLoading -> RuntimeDestination.Map

            destination == RuntimeDestination.Map && !hasMaps -> defaultDestination

            destination == RuntimeDestination.Items && (!hasItems || !hasTracker) ->
                defaultDestination

            destination == RuntimeDestination.Checks && !hasChecks -> defaultDestination

            destination == RuntimeDestination.Entrances && !hasEntrances -> defaultDestination

            destination == RuntimeDestination.TextClient && !hasTextClient -> defaultDestination

            else -> destination
        }
}
