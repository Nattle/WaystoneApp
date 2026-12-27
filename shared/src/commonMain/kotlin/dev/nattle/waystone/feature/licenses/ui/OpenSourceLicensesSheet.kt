package dev.nattle.waystone.feature.licenses.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.licenses.domain.OssLicenseGroup
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.generic_close
import waystone.shared.generated.resources.license_dependencies_description
import waystone.shared.generated.resources.license_dependency_component_count
import waystone.shared.generated.resources.license_dependency_component_count_one
import waystone.shared.generated.resources.license_dependency_components
import waystone.shared.generated.resources.license_dependency_notices
import waystone.shared.generated.resources.settings_open_source_licenses

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenSourceLicensesSheet(licenseGroups: List<OssLicenseGroup>, onDismissed: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismissed) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.settings_open_source_licenses),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = stringResource(Res.string.license_dependencies_description),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
            licenseGroups.forEach { group -> LicenseGroup(group) }
            OutlinedButton(
                onClick = onDismissed,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
            ) {
                Text(stringResource(Res.string.generic_close))
            }
        }
    }
}

@Composable
private fun LicenseGroup(group: OssLicenseGroup) {
    var expanded by rememberSaveable(group.title) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(group.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text =
                                if (group.components.size == 1) {
                                    stringResource(
                                        Res.string.license_dependency_component_count_one
                                    )
                                } else {
                                    stringResource(
                                        Res.string.license_dependency_component_count,
                                        group.components.size,
                                    )
                                },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        text = if (expanded) "▴" else "▾",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            if (expanded) {
                Text(
                    text = stringResource(Res.string.license_dependency_components),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
                SelectionContainer {
                    Text(
                        text = group.components.joinToString(separator = "\n"),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Text(
                    text = stringResource(Res.string.license_dependency_notices),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 16.dp),
                )
                group.notices.forEach { notice ->
                    SelectionContainer {
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
