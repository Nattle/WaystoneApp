package dev.nattle.waystone.feature.tracker.domain

/** Namespace entrance IDs so two tracker packages for one game cannot reuse one another's IDs. */
internal fun ImportedTrackerPackage.entranceProgressId(rawId: String): String =
    listOf(
            universalTrackerWorld?.packageId ?: loadedPackage.pack.uid,
            selectedVariantUid,
            rawId,
        )
        .joinToString("\u001f")
