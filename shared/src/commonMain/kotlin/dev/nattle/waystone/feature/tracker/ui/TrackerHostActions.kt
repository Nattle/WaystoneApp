package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packagecatalog.domain.PackageReview
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerConnection

typealias PackageLoadCallback = (Result<ImportedTrackerPackage>) -> Unit

class TrackerPackageActions(
    val pickArchive: (PackageLoadCallback) -> Unit,
    val cancel: () -> Unit,
    val download: (GameTrackerSource, PackageLoadCallback) -> Unit,
    val requestReview: suspend (GameTrackerSource) -> PackageReview,
    val delete: (DownloadedTrackerPackage) -> Unit,
    val loadImage: suspend (String) -> Result<ByteArray>,
    val loadVariant: suspend (String) -> Result<ImportedTrackerPackage>,
)

class SavedSessionActions(
    val open: (String) -> Unit = {},
    val connect: (String, String) -> Boolean = { _, _ -> false },
    val create: () -> Unit = {},
    val rename: (String, String) -> Unit = { _, _ -> },
    val delete: (String) -> Unit = {},
    val save: (SavedTrackerConnection) -> Unit = {},
)
