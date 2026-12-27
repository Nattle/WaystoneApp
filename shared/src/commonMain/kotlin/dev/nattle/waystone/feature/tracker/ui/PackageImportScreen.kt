package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.logging.UiStateEvent
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerCatalog
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packagecatalog.domain.PackageReview
import dev.nattle.waystone.feature.packagecatalog.domain.UniversalTrackerWorldCatalog
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerImportViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.generic_dismiss
import waystone.shared.generated.resources.package_delete
import waystone.shared.generated.resources.package_delete_body
import waystone.shared.generated.resources.package_delete_title
import waystone.shared.generated.resources.package_import_action_cancel
import waystone.shared.generated.resources.package_import_search_label
import waystone.shared.generated.resources.setup_back_to_games
import waystone.shared.generated.resources.setup_import_tracker_file
import waystone.shared.generated.resources.setup_tracker_heading
import waystone.shared.generated.resources.setup_use_text_client
import waystone.shared.generated.resources.tracker_mode_poptracker
import waystone.shared.generated.resources.tracker_mode_universal

@Composable
fun PackageImportScreen(
    state: TrackerImportViewState,
    onImportPackageRequested: () -> Unit,
    onCancelPackageImportRequested: () -> Unit = {},
    onDownloadPackageRequested: (GameTrackerSource) -> Unit,
    requestReview: suspend (GameTrackerSource) -> PackageReview = {
        PackageReview(it, Result.success(null))
    },
    isUniversalTrackerSupported: Boolean = true,
    cachedPackageRepositories: Set<String> = emptySet(),
    downloadedPackages: List<DownloadedTrackerPackage> = emptyList(),
    onDeleteDownloadedPackage: (DownloadedTrackerPackage) -> Unit = {},
    onTrackerModeSelected: (TrackerMode) -> Unit = {},
    onTextClientSelected: () -> Unit = {},
    modifier: Modifier = Modifier,
    initialGameName: String? = null,
) {
    val colors = waystoneColors
    val catalogGames =
        remember(isUniversalTrackerSupported) {
            catalogGameOptions(
                popTrackerSources = GameTrackerCatalog.entries,
                universalTrackerSources =
                    if (isUniversalTrackerSupported) UniversalTrackerWorldCatalog.entries
                    else emptyList(),
            )
        }
    val resolvedInitialGameName =
        catalogGames
            .firstOrNull { it.gameName.equals(initialGameName, ignoreCase = true) }
            ?.gameName
    var selectedGameName by
        rememberSaveable(resolvedInitialGameName) {
            mutableStateOf(resolvedInitialGameName)
        }
    var gameQuery by rememberSaveable { mutableStateOf("") }
    val selectedGame = catalogGames.firstOrNull {
        it.gameName.equals(selectedGameName, ignoreCase = true)
    }
    var sourcePendingDownload by remember { mutableStateOf<GameTrackerSource?>(null) }
    var packagePendingDeletion by remember { mutableStateOf<DownloadedTrackerPackage?>(null) }

    UiStateEvent(
        "catalog",
        buildJsonObject {
            put("selection", selectedGame != null)
            put("loading", state.isLoading)
            put("deleteConfirmation", packagePendingDeletion != null)
        },
    )

    fun isCached(source: GameTrackerSource): Boolean =
        source.packageId in cachedPackageRepositories ||
            downloadedPackageFor(source, downloadedPackages) != null

    fun chooseSource(source: GameTrackerSource) {
        if (isCached(source)) {
            onTrackerModeSelected(source.trackerMode())
            onDownloadPackageRequested(source)
        } else {
            sourcePendingDownload = source
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (selectedGame == null) {
            Text(
                stringResource(Res.string.setup_tracker_heading),
                style = MaterialTheme.typography.titleSmall,
            )
            if (state.isLoading) {
                OutlinedButton(
                    onClick = onCancelPackageImportRequested,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.package_import_action_cancel))
                }
            } else {
                OutlinedTextField(
                    value = gameQuery,
                    onValueChange = { gameQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.package_import_search_label)) },
                    singleLine = true,
                )
                val visibleGames = catalogGames.matchingGames(gameQuery)
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(visibleGames.size, key = { visibleGames[it].gameName.lowercase() }) {
                        index ->
                        val game = visibleGames[index]
                        Surface(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable(
                                        role = androidx.compose.ui.semantics.Role.Button,
                                        onClick = { selectedGameName = game.gameName },
                                    ),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(game.gameName, style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (game.popTrackerSources.isNotEmpty()) {
                                        GameStatusBadge(
                                            text =
                                                stringResource(Res.string.tracker_mode_poptracker),
                                            color = colors.primary,
                                        )
                                    }
                                    if (game.universalTrackerSources.isNotEmpty()) {
                                        GameStatusBadge(
                                            text =
                                                stringResource(Res.string.tracker_mode_universal),
                                            color = colors.secondary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = onImportPackageRequested,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(Res.string.setup_import_tracker_file))
                }
                SetupNavigationAction(
                    label = stringResource(Res.string.setup_use_text_client),
                    direction = SetupNavigationDirection.Forward,
                    onClick = {
                        onTrackerModeSelected(TrackerMode.TextClientOnly)
                        onTextClientSelected()
                    },
                    modifier = Modifier.align(Alignment.End),
                )
            }
        } else {
            SetupNavigationAction(
                label = stringResource(Res.string.setup_back_to_games),
                direction = SetupNavigationDirection.Back,
                onClick = { selectedGameName = null },
                enabled = !state.isLoading,
            )
            Text(
                selectedGame.gameName,
                style = MaterialTheme.typography.titleSmall,
            )
            if (state.isLoading) {
                OutlinedButton(
                    onClick = onCancelPackageImportRequested,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.package_import_action_cancel))
                }
            } else {
                TrackerSourceOptions(
                    title = stringResource(Res.string.tracker_mode_poptracker),
                    sources = selectedGame.popTrackerSources,
                    isCached = ::isCached,
                    onSourceSelected = ::chooseSource,
                    downloadedPackages = downloadedPackages,
                    onDeleteDownloadedPackage = { packagePendingDeletion = it },
                )
                TrackerSourceOptions(
                    title = stringResource(Res.string.tracker_mode_universal),
                    sources = selectedGame.universalTrackerSources,
                    isCached = ::isCached,
                    onSourceSelected = ::chooseSource,
                    downloadedPackages = downloadedPackages,
                    onDeleteDownloadedPackage = { packagePendingDeletion = it },
                )
                OutlinedButton(
                    onClick = onImportPackageRequested,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(Res.string.setup_import_tracker_file))
                }
                SetupNavigationAction(
                    label = stringResource(Res.string.setup_use_text_client),
                    direction = SetupNavigationDirection.Forward,
                    onClick = {
                        onTrackerModeSelected(TrackerMode.TextClientOnly)
                        onTextClientSelected()
                    },
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }

    packagePendingDeletion?.let { downloadedPackage ->
        AlertDialog(
            onDismissRequest = { packagePendingDeletion = null },
            title = { Text(stringResource(Res.string.package_delete_title)) },
            text = {
                Text(stringResource(Res.string.package_delete_body, downloadedPackage.displayName))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteDownloadedPackage(downloadedPackage)
                        packagePendingDeletion = null
                    }
                ) {
                    Text(stringResource(Res.string.package_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { packagePendingDeletion = null }) {
                    Text(stringResource(Res.string.generic_dismiss))
                }
            },
        )
    }
    sourcePendingDownload?.let { source ->
        var review by remember(source) { mutableStateOf<PackageReview?>(null) }
        LaunchedEffect(source) { review = requestReview(source) }
        UiStateEvent(
            "catalog_review",
            buildJsonObject {
                put("source", source.packageId)
                put("ready", review != null)
            },
        )
        GithubDownloadConfirmationDialog(
            source = review?.source ?: source,
            licenseResult = review?.license,
            onConfirm = {
                review?.let { confirmed ->
                    sourcePendingDownload = null
                    onTrackerModeSelected(confirmed.source.trackerMode())
                    onDownloadPackageRequested(confirmed.source)
                }
            },
            onDismiss = { sourcePendingDownload = null },
        )
    }
}

@Preview
@Composable
private fun PackageImportScreenPreview() {
    WaystoneTheme {
        Surface {
            PackageImportScreen(
                state = TrackerPreviewState.state.importState,
                onImportPackageRequested = {},
                onDownloadPackageRequested = {},
            )
        }
    }
}

internal fun downloadedPackageFor(
    source: GameTrackerSource,
    downloadedPackages: List<DownloadedTrackerPackage>,
): DownloadedTrackerPackage? = downloadedPackages.firstOrNull { it.repository == source.packageId }
