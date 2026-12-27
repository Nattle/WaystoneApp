package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.nattle.packsanity.feature.packruntime.domain.model.modifierOverlayPaths
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState

@Composable
internal fun RequestTrackerItemImages(
    item: TrackerItemViewState,
    onImagesRequested: (List<String>) -> Unit,
) {
    val missingPaths = item.missingImagePaths()
    LaunchedEffect(missingPaths) {
        if (missingPaths.isNotEmpty()) onImagesRequested(missingPaths)
    }
}

internal fun TrackerItemViewState.missingImagePaths(): List<String> = buildList {
    imagePath?.takeIf { imageBytes == null }?.let(::add)
    addAll(
        resolvedImageModifiers().modifierOverlayPaths(disabledImageFilter).filter { path ->
            path !in overlayImageAssets
        }
    )
}
    .distinct()
