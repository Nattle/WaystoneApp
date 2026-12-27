package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.nattle.packsanity.core.json.PopJson
import kotlin.time.Clock
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.community_events_charity
import waystone.shared.generated.resources.community_events_empty
import waystone.shared.generated.resources.community_events_intro
import waystone.shared.generated.resources.community_events_recent
import waystone.shared.generated.resources.community_events_submit
import waystone.shared.generated.resources.community_events_title
import waystone.shared.generated.resources.community_events_visit_website

private const val DAY_MILLIS = 24L * 60L * 60L * 1_000L
private const val RECENT_EVENT_WINDOW_MILLIS = 30L * DAY_MILLIS
private const val COMMUNITY_EVENT_SUBMISSION_URL = "https://forms.gle/8scf9H43GBxGXo936"
private const val COMMUNITY_EVENTS_RESOURCE = "files/community_events.json"

@Serializable
internal data class CommunityEvent(
    val title: String,
    val description: String,
    val websiteUrl: String,
    val charity: String?,
    val dates: String,
    val month: String,
    val startEpochMillis: Long,
    val endExclusiveEpochMillis: Long,
)

internal enum class CommunityEventState {
    Upcoming,
    RecentlyEnded,
    Expired,
}

internal fun CommunityEvent.stateAt(nowEpochMillis: Long): CommunityEventState =
    when {
        nowEpochMillis < endExclusiveEpochMillis -> CommunityEventState.Upcoming
        nowEpochMillis < endExclusiveEpochMillis + RECENT_EVENT_WINDOW_MILLIS ->
            CommunityEventState.RecentlyEnded
        else -> CommunityEventState.Expired
    }

internal fun parseCommunityEvents(json: String): List<CommunityEvent> =
    PopJson.decodeFromString<List<CommunityEvent>>(json).sortedBy { it.startEpochMillis }

private suspend fun loadCommunityEvents(): List<CommunityEvent> = runCatching {
    parseCommunityEvents(Res.readBytes(COMMUNITY_EVENTS_RESOURCE).decodeToString())
}
    .getOrElse { emptyList() }

@Composable
fun CommunityEventsSheet(nowEpochMillis: Long = Clock.System.now().toEpochMilliseconds()) {
    val uriHandler = LocalUriHandler.current
    val allEvents by
        produceState<List<CommunityEvent>?>(initialValue = null) {
            value = loadCommunityEvents()
        }
    val events =
        allEvents.orEmpty().filter { it.stateAt(nowEpochMillis) != CommunityEventState.Expired }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp),
        contentPadding =
            androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp,
                end = 20.dp,
                bottom = 32.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(Res.string.community_events_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    stringResource(Res.string.community_events_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SubmissionLink(
                    text = stringResource(Res.string.community_events_submit),
                    onClick = { uriHandler.openUri(COMMUNITY_EVENT_SUBMISSION_URL) },
                )
            }
        }

        if (allEvents != null && events.isEmpty()) {
            item {
                Text(
                    stringResource(Res.string.community_events_empty),
                    modifier = Modifier.padding(vertical = 20.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            events
                .groupBy { it.month }
                .forEach { (month, monthEvents) ->
                    item(key = month) {
                        Text(
                            month.uppercase(),
                            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                            style = MaterialTheme.typography.labelLarge,
                            color = waystoneColors.tertiary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    monthEvents.forEach { event ->
                        item(key = event.title) {
                            CommunityEventCard(
                                event = event,
                                state = event.stateAt(nowEpochMillis),
                                onWebsiteRequested = { uriHandler.openUri(event.websiteUrl) },
                            )
                        }
                    }
                }
        }
    }
}

@Composable
private fun CommunityEventCard(
    event: CommunityEvent,
    state: CommunityEventState,
    onWebsiteRequested: () -> Unit,
) {
    val isPast = state == CommunityEventState.RecentlyEnded
    Surface(
        modifier = Modifier.fillMaxWidth().alpha(if (isPast) 0.48f else 1f),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, waystoneColors.tertiary.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(event.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        event.dates,
                        style = MaterialTheme.typography.labelLarge,
                        color = waystoneColors.tertiary,
                    )
                }
                if (isPast) {
                    Text(
                        stringResource(Res.string.community_events_recent),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(event.description, style = MaterialTheme.typography.bodyMedium)
            event.charity?.let { charity ->
                Text(
                    stringResource(Res.string.community_events_charity, charity),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onWebsiteRequested,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(Res.string.community_events_visit_website))
                }
            }
        }
    }
}
