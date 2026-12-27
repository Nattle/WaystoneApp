package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.generic_dismiss
import waystone.shared.generated.resources.package_commit
import waystone.shared.generated.resources.package_download_apworld_title
import waystone.shared.generated.resources.package_download_community_body
import waystone.shared.generated.resources.package_download_github_action
import waystone.shared.generated.resources.package_download_pack_title
import waystone.shared.generated.resources.package_included_license_body
import waystone.shared.generated.resources.package_license_developer_label
import waystone.shared.generated.resources.package_license_label
import waystone.shared.generated.resources.package_license_missing
import waystone.shared.generated.resources.package_license_unavailable
import waystone.shared.generated.resources.package_open_included_action
import waystone.shared.generated.resources.package_open_included_title
import waystone.shared.generated.resources.package_version

@Composable
internal fun GithubDownloadConfirmationDialog(
    source: GameTrackerSource,
    licenseResult: Result<String?>?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isApWorld = source.archiveExtension.equals(".apworld", ignoreCase = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    when {
                        source.isBundled -> Res.string.package_open_included_title
                        isApWorld -> Res.string.package_download_apworld_title
                        else -> Res.string.package_download_pack_title
                    },
                    source.gameName,
                )
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(
                        if (source.isBundled) Res.string.package_included_license_body
                        else Res.string.package_download_community_body
                    )
                )
                PackageSourceDetails(source)
                when {
                    licenseResult == null ->
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    licenseResult.isFailure ->
                        Text(stringResource(Res.string.package_license_unavailable))
                    licenseResult.getOrNull() == null ->
                        Text(stringResource(Res.string.package_license_missing))
                    else -> {
                        Text(
                            stringResource(
                                if (source.isBundled) Res.string.package_license_label
                                else Res.string.package_license_developer_label
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = requireNotNull(licenseResult.getOrNull()),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = licenseResult != null) {
                Text(
                    stringResource(
                        if (source.isBundled) Res.string.package_open_included_action
                        else Res.string.package_download_github_action
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.generic_dismiss)) }
        },
    )
}

@Composable
internal fun PackageSourceDetails(source: GameTrackerSource, showVersion: Boolean = true) {
    val uriHandler = LocalUriHandler.current
    TextButton(onClick = { uriHandler.openUri("https://github.com/${source.repository}") }) {
        Text(source.repository)
    }
    if (showVersion) {
        val version =
            when {
                source.releaseTag != null ->
                    stringResource(Res.string.package_version, source.releaseTag)
                source.sourceCommit != null ->
                    stringResource(Res.string.package_commit, source.sourceCommit.take(12))
                else -> null
            }
        if (version != null) Text(version, style = MaterialTheme.typography.bodySmall)
    }
}
