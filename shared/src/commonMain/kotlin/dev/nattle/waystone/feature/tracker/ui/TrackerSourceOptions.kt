package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.logging.UiStateEvent
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.package_delete
import waystone.shared.generated.resources.package_missing_startup_script
import waystone.shared.generated.resources.package_repository_unavailable
import waystone.shared.generated.resources.platform_error_package_too_large
import waystone.shared.generated.resources.setup_download_apworld
import waystone.shared.generated.resources.setup_download_pack
import waystone.shared.generated.resources.setup_open_downloaded_apworld
import waystone.shared.generated.resources.setup_open_downloaded_pack
import waystone.shared.generated.resources.setup_open_included_apworld
import waystone.shared.generated.resources.setup_open_included_pack
import waystone.shared.generated.resources.setup_source_recommended

@Composable
internal fun TrackerSourceOptions(
    title: String,
    sources: List<GameTrackerSource>,
    isCached: (GameTrackerSource) -> Boolean,
    onSourceSelected: (GameTrackerSource) -> Unit,
    downloadedPackages: List<DownloadedTrackerPackage>,
    onDeleteDownloadedPackage: (DownloadedTrackerPackage) -> Unit,
) {
    if (sources.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        sources
            .sortedByDescending { it.isPrimary }
            .forEach { source ->
                val cached = isCached(source)
                val isApWorld = source.trackerMode() == TrackerMode.UniversalTracker
                val downloaded = downloadedPackageFor(source, downloadedPackages)
                UiStateEvent(
                    "catalog_source",
                    buildJsonObject {
                        put("source", source.packageId)
                        put("cached", cached)
                        put("downloaded", downloaded != null)
                        put("available", source.unavailableReason == null)
                        put("bundled", source.isBundled)
                    },
                )
                val sourceAction: @Composable (Modifier) -> Unit = { actionModifier ->
                    Button(
                        onClick = { onSourceSelected(source) },
                        enabled = source.unavailableReason == null,
                        modifier = actionModifier,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            stringResource(
                                when {
                                    source.isBundled ->
                                        if (isApWorld) Res.string.setup_open_included_apworld
                                        else Res.string.setup_open_included_pack
                                    cached ->
                                        if (isApWorld) Res.string.setup_open_downloaded_apworld
                                        else Res.string.setup_open_downloaded_pack
                                    else ->
                                        if (isApWorld) Res.string.setup_download_apworld
                                        else Res.string.setup_download_pack
                                }
                            )
                        )
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val label =
                            source.displayName
                                ?: source.assetName
                                    ?.takeIf { sources.size > 1 }
                                    ?.substringBeforeLast('.')
                        if (label != null)
                            Text(
                                text = label,
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        PackageSourceDetails(source, showVersion = !cached)
                        if (source.isPrimary && sources.size > 1) {
                            Text(
                                stringResource(Res.string.setup_source_recommended),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            sourceAction(Modifier.weight(1f))
                            downloaded?.let { packageFile ->
                                TextButton(onClick = { onDeleteDownloadedPackage(packageFile) }) {
                                    Text(stringResource(Res.string.package_delete))
                                }
                            }
                        }
                    }
                }
                source.unavailableReason?.let { reason ->
                    Text(
                        text =
                            when (reason) {
                                "archive_too_large" ->
                                    stringResource(
                                        Res.string.platform_error_package_too_large,
                                        source.gameName,
                                    )
                                "missing_startup_script" ->
                                    stringResource(Res.string.package_missing_startup_script)
                                "repository_unavailable" ->
                                    stringResource(Res.string.package_repository_unavailable)
                                else -> reason
                            },
                        modifier = Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
    }
}

internal fun GameTrackerSource.trackerMode(): TrackerMode =
    if (archiveExtension.equals(".apworld", ignoreCase = true)) {
        TrackerMode.UniversalTracker
    } else {
        TrackerMode.PopTracker
    }
