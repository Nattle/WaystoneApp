package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardEntry
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.generic_refresh
import waystone.shared.generated.resources.leaderboard_empty
import waystone.shared.generated.resources.leaderboard_loading
import waystone.shared.generated.resources.leaderboard_plays
import waystone.shared.generated.resources.leaderboard_rank
import waystone.shared.generated.resources.leaderboard_subtitle
import waystone.shared.generated.resources.leaderboard_title
import waystone.shared.generated.resources.leaderboard_unavailable

@Composable
fun LeaderboardSheet(state: GameLeaderboardState, onRefresh: () -> Unit) {
    val colors = waystoneColors
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        GamePanel(label = stringResource(Res.string.leaderboard_title), accent = colors.tertiary) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(Res.string.leaderboard_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when (state) {
            GameLeaderboardState.Loading ->
                LeaderboardMessage(stringResource(Res.string.leaderboard_loading))
            GameLeaderboardState.Unavailable ->
                LeaderboardMessage(stringResource(Res.string.leaderboard_unavailable))
            is GameLeaderboardState.Available -> {
                val entries = state.entries.sortedByDescending { it.plays }
                if (entries.isEmpty()) {
                    LeaderboardMessage(stringResource(Res.string.leaderboard_empty))
                } else {
                    LeaderboardList(entries)
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            OutlinedButton(
                onClick = onRefresh,
                shape = MaterialTheme.shapes.small,
                enabled = state != GameLeaderboardState.Loading,
            ) {
                Text(stringResource(Res.string.generic_refresh))
            }
        }
    }
}

@Composable
private fun LeaderboardList(entries: List<GameLeaderboardEntry>) {
    val highestPlays = entries.first().plays.coerceAtLeast(1)
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(entries, key = { _, entry -> entry.gameId }) { index, entry ->
            LeaderboardEntry(
                entry = entry,
                rank = index + 1,
                activityFraction = entry.plays.toFloat() / highestPlays.toFloat(),
            )
        }
    }
}

@Composable
private fun LeaderboardEntry(entry: GameLeaderboardEntry, rank: Int, activityFraction: Float) {
    val colors = waystoneColors
    val rankColor =
        when (rank) {
            1 -> colors.tertiary
            2 -> colors.secondary
            3 -> colors.primary
            else -> MaterialTheme.colorScheme.outline
        }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        shape = MaterialTheme.shapes.small,
        border = androidx.compose.foundation.BorderStroke(1.dp, rankColor.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier.clip(MaterialTheme.shapes.extraSmall)
                        .background(rankColor.copy(alpha = 0.2f))
                        .width(38.dp)
                        .height(38.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(Res.string.leaderboard_rank, rank),
                    color = rankColor,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        entry.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(0.5f),
                    )
                    Text(
                        stringResource(Res.string.leaderboard_plays, entry.plays),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(5.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier =
                            Modifier.fillMaxWidth(activityFraction.coerceIn(0.06f, 1f))
                                .height(5.dp)
                                .background(rankColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaderboardMessage(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            message,
            modifier = Modifier.padding(20.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview
@Composable
fun LeaderboardSheetPreview() {
    WaystoneTheme(style = WaystoneThemeStyle.Sleek) {
        Surface {
            leaderData()
        }
    }
}

@Preview
@Composable
fun LeaderboardSheetPreviewCozy() {
    WaystoneTheme(style = WaystoneThemeStyle.Cozy) {
        Surface {
            leaderData()
        }
    }
}

@Preview
@Composable
fun LeaderboardSheetPreviewStylish() {
    WaystoneTheme(style = WaystoneThemeStyle.Stylish) {
        Surface {
            leaderData()
        }
    }
}

@Composable
private fun leaderData() {
    LeaderboardSheet(
        state =
            GameLeaderboardState.Available(
                123,
                listOf(
                    GameLeaderboardEntry("tunic", "Tunic", 92),
                    GameLeaderboardEntry("celeste", "Celeste", 64),
                    GameLeaderboardEntry(
                        "a_link_to_the_past",
                        "A Link to the Past is very very very long",
                        37,
                    ),
                    GameLeaderboardEntry("hades", "Hades", 18),
                ),
            ),
        onRefresh = {},
    )
}
