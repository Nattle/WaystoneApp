package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.WaystoneLinks
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.support.domain.SupportTipOption
import dev.nattle.waystone.feature.tracker.domain.toAppVersionUiText
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.about_description
import waystone.shared.generated.resources.about_title
import waystone.shared.generated.resources.settings_open_source_licenses
import waystone.shared.generated.resources.settings_privacy_policy
import waystone.shared.generated.resources.settings_report_issue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSheet(
    appVersion: String,
    showSupportTipSetting: Boolean = false,
    supportTipOptions: List<SupportTipOption> = emptyList(),
    isSupportTipLoading: Boolean = false,
    onSupportTipSelected: (String) -> Unit = {},
    onDismissed: () -> Unit,
    onOpenSourceLicensesRequested: () -> Unit,
    openExternalUrl: (String) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismissed) {
        AboutContent(
            appVersion = appVersion,
            showSupportTipSetting = showSupportTipSetting,
            supportTipOptions = supportTipOptions,
            isSupportTipLoading = isSupportTipLoading,
            onSupportTipSelected = onSupportTipSelected,
            onOpenSourceLicensesRequested = onOpenSourceLicensesRequested,
            openExternalUrl = openExternalUrl,
        )
    }
}

@Composable
internal fun AboutContent(
    appVersion: String,
    showSupportTipSetting: Boolean,
    supportTipOptions: List<SupportTipOption>,
    isSupportTipLoading: Boolean,
    onSupportTipSelected: (String) -> Unit,
    onOpenSourceLicensesRequested: () -> Unit,
    openExternalUrl: (String) -> Unit,
) {
    val logger = remember { createPlatformLogger() }
    // Presentation-only state: each new About visit starts with the tips hidden.
    var versionTapCount by rememberSaveable { mutableStateOf(0) }
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(Res.string.about_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        if (appVersion.isNotBlank()) {
            Text(
                appVersion.toAppVersionUiText().asString(),
                modifier =
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (showSupportTipSetting && versionTapCount < 5) {
                            versionTapCount += 1
                            if (versionTapCount == 5) logger.info("Support tips revealed in About")
                        }
                    },
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Text(
            stringResource(Res.string.about_description),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (showSupportTipSetting && versionTapCount >= 5) {
            HorizontalDivider()
            SupportTipSetting(
                options = supportTipOptions,
                isLoading = isSupportTipLoading,
                onTipSelected = onSupportTipSelected,
            )
        }
        HorizontalDivider()
        OutlinedButton(
            onClick = { openExternalUrl(WaystoneLinks.PRIVACY_POLICY) },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(Res.string.settings_privacy_policy))
        }
        OutlinedButton(
            onClick = onOpenSourceLicensesRequested,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(Res.string.settings_open_source_licenses))
        }
        OutlinedButton(
            onClick = { openExternalUrl(WaystoneLinks.ISSUE_TRACKER) },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(Res.string.settings_report_issue))
        }
    }
}
