package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import dev.nattle.waystone.feature.tracker.domain.TrackerTextClientViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.text_client_empty_state
import waystone.shared.generated.resources.text_client_hint_tab
import waystone.shared.generated.resources.text_client_message_placeholder
import waystone.shared.generated.resources.text_client_send

@Composable
fun TextClientPanel(
    state: TrackerTextClientViewState,
    onSubmit: (String) -> Unit,
    showInput: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = waystoneColors
    val language = waystoneLanguage
    var input by
        rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    BoxWithConstraints(
        modifier =
            modifier.fillMaxHeight().imePadding().padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
    ) {
        val isLandscape = maxWidth > maxHeight
        Column(
            modifier = Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!isLandscape) {
                Text(language.textClientTitle, style = MaterialTheme.typography.titleLarge)
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.messages.isEmpty()) {
                    item {
                        Text(
                            stringResource(Res.string.text_client_empty_state),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(state.messages) { message ->
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment =
                            if (message.isOutgoing) {
                                Alignment.CenterEnd
                            } else {
                                Alignment.CenterStart
                            },
                    ) {
                        Markdown(
                            content = message.text,
                            modifier =
                                if (message.isOutgoing) {
                                    Modifier.background(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                            MaterialTheme.shapes.medium,
                                        )
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                } else {
                                    Modifier.background(
                                            MaterialTheme.colorScheme.surfaceVariant.copy(
                                                alpha = 0.45f
                                            ),
                                            MaterialTheme.shapes.medium,
                                        )
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outline,
                                            MaterialTheme.shapes.medium,
                                        )
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                },
                            colors = markdownColor(text = MaterialTheme.colorScheme.onSurface),
                            typography =
                                markdownTypography(text = MaterialTheme.typography.bodyMedium),
                        )
                    }
                }
            }

            if (showInput) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = {
                            Text(stringResource(Res.string.text_client_message_placeholder))
                        },
                        singleLine = true,
                        enabled = state.canSend,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val text = input.text.trim()
                            if (text.isEmpty()) {
                                val hintCommand = "!hint "
                                input =
                                    TextFieldValue(
                                        text = hintCommand,
                                        selection = TextRange(hintCommand.length),
                                    )
                            } else {
                                onSubmit(text)
                                input = TextFieldValue()
                            }
                        },
                        enabled = state.canSend,
                        shape = MaterialTheme.shapes.small,
                        border =
                            BorderStroke(
                                2.dp,
                                MaterialTheme.colorScheme.primary.copy(
                                    alpha = if (state.canSend) 1f else 0.38f
                                ),
                            ),
                    ) {
                        Text(
                            stringResource(
                                if (input.text.isBlank()) Res.string.text_client_hint_tab
                                else Res.string.text_client_send
                            )
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun TextClientPanelPreview() {
    WaystoneTheme {
        Surface {
            TextClientPanel(state = TrackerPreviewState.state.textClientState, onSubmit = {})
        }
    }
}
