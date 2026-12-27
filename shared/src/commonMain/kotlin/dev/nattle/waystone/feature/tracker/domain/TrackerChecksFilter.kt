package dev.nattle.waystone.feature.tracker.domain

/** The selected checks presentation and status facets. Active status facets intersect (AND). */
data class TrackerChecksFilter(
    val view: TrackerChecksView = TrackerChecksView.List,
    val statusFilters: Set<TrackerChecksStatusFilter> = emptySet(),
    /** Display one row for a logical check that appears on several maps. */
    val groupDuplicateChecks: Boolean = true,
)

enum class TrackerChecksView {
    List,
    /** Per-map totals without individual rows. */
    MapSummary,
    History,
}

enum class TrackerChecksStatusFilter {
    /** Incomplete checks, including server checks whose reachability is unknown. */
    Open,
    /** Checks the loaded tracker currently considers reachable or worth inspecting. */
    Reachable,
}
