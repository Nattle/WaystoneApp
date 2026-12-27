package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.generic_get_started
import waystone.shared.generated.resources.onboarding_footer
import waystone.shared.generated.resources.onboarding_step0
import waystone.shared.generated.resources.onboarding_step1
import waystone.shared.generated.resources.onboarding_step2
import waystone.shared.generated.resources.onboarding_step3
import waystone.shared.generated.resources.onboarding_title

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingSheet(onDismissed: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismissed) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(Res.string.onboarding_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                        Res.string.onboarding_step0,
                        Res.string.onboarding_step1,
                        Res.string.onboarding_step2,
                        Res.string.onboarding_step3,
                    )
                    .forEach {
                        Text(
                            stringResource(it),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
            }
            Text(
                stringResource(Res.string.onboarding_footer),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onDismissed,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(Res.string.generic_get_started))
            }
        }
    }
}
