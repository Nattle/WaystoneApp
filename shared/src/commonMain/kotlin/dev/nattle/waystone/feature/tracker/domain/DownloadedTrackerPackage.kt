package dev.nattle.waystone.feature.tracker.domain

/** A pack stored in the app-managed download cache. */
data class DownloadedTrackerPackage(
    val id: String,
    val displayName: String,
    val sizeBytes: Long,
    val repository: String? = null,
)
