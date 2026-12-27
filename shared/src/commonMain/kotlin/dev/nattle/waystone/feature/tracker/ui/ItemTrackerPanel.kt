package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.logging.UiStateEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerInteractionAction
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGroupViewState
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.generic_close
import waystone.shared.generated.resources.item_diagram_choose_item
import waystone.shared.generated.resources.item_page_number
import waystone.shared.generated.resources.menu_items

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItemTrackerPanel(
    groups: List<TrackerItemGroupViewState>,
    universalTrackerMode: Boolean = false,
    onImagesRequested: (List<String>) -> Unit,
    onItemStateChanged: (String, TrackerInteractionAction) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var expandedItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedGridItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedItemTabs by rememberSaveable { mutableStateOf<Map<String, String>>(emptyMap()) }
    var overlappingItemIds by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val navigation =
        remember(groups, selectedItemTabs) { itemPageEntries(groups, selectedItemTabs) }
    val visibleGroups = navigation.filterIsInstance<ItemPageEntry.Content>().map { it.group }
    val canvasCells =
        visibleGroups.mapNotNull { it.grid?.takeIf { grid -> grid.isCanvas } }.flatMap { it.cells }
    UiStateEvent(
        "item_presentation",
        buildJsonObject {
            put("totalGroups", groups.size)
            put("visibleGroups", visibleGroups.size)
            put(
                "visiblePageGroups",
                visibleGroups.count { it.tabPath.isNotEmpty() || it.tabGroupId != null },
            )
            put("pageSelectors", navigation.count { it is ItemPageEntry.Selector })
            put(
                "cardItems",
                visibleGroups
                    .filter { it.grid == null }
                    .sumOf { it.rows.sumOf { row -> row.size } },
            )
            put("gridCells", visibleGroups.sumOf { it.grid?.cells?.size ?: 0 })
            put("canvasCells", canvasCells.size)
            put(
                "canvasImagesReady",
                canvasCells.isNotEmpty() && canvasCells.all { it.item?.imageBytes != null },
            )
        },
    )
    LazyColumn(
        modifier = modifier.padding(start = 8.dp, end = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "items-panel-title") {
            Text(
                stringResource(Res.string.menu_items),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        navigation.forEach { entry ->
            if (entry is ItemPageEntry.Selector) {
                val groupId = entry.choices.first().groupId
                item(key = "items-tab-group-$groupId") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        entry.title?.let {
                            Text(it.asString(), style = MaterialTheme.typography.titleMedium)
                        }
                        Row(
                            modifier =
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            entry.choices.forEach { branch ->
                                TextButton(
                                    onClick = {
                                        selectedItemTabs = selectedItemTabs + (groupId to branch.id)
                                    }
                                ) {
                                    Text(
                                        text =
                                            branch.title?.takeIf { it.isNotBlank() }
                                                ?: stringResource(
                                                    Res.string.item_page_number,
                                                    branch.index + 1,
                                                ),
                                        color =
                                            if (branch.id == entry.selectedId)
                                                MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight =
                                            if (branch.id == entry.selectedId) FontWeight.SemiBold
                                            else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                    }
                }
                return@forEach
            }
            entry as ItemPageEntry.Content
            val groupIndex = entry.index
            val group = entry.group
            if (group.tabPath.isEmpty() && group.tabGroupId == null)
                group.title?.let { title ->
                    item(key = "items-group-$groupIndex-title") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = title.asString(),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                    }
                }
            group.grid
                ?.takeUnless { universalTrackerMode }
                ?.let { grid ->
                    item(key = "items-group-$groupIndex-grid") {
                        PackItemGrid(
                            grid = grid,
                            onImagesRequested = onImagesRequested,
                            onItemSelected = { selectedGridItemId = it.id },
                            onOverlappingItemsSelected = { items ->
                                overlappingItemIds = items.map { it.id }
                            },
                        )
                    }
                    return@forEach
                }
            items(
                count = group.rows.size,
                key = { rowIndex ->
                    "items-group-$groupIndex-row-$rowIndex-" +
                        group.rows[rowIndex].joinToString("|") { it.id }
                },
            ) { rowIndex ->
                val row = group.rows[rowIndex]
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    maxItemsInEachRow = if (universalTrackerMode) 2 else MAX_ITEMS_PER_ROW,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    row.forEach { item ->
                        val isExpanded = universalTrackerMode || item.id == expandedItemId
                        TrackerItemCard(
                            item = item,
                            isExpanded = isExpanded,
                            isLarge = group.itemSize?.let { it >= 4 } == true,
                            textOnly = universalTrackerMode,
                            onImagesRequested = onImagesRequested,
                            onCardClick =
                                if (universalTrackerMode) {
                                    null
                                } else {
                                    { expandedItemId = item.id.takeUnless { isExpanded } }
                                },
                            onItemStateChanged =
                                onItemStateChanged.takeUnless { universalTrackerMode },
                            modifier =
                                if (universalTrackerMode) {
                                    Modifier.fillMaxWidth(0.49f)
                                } else if (isExpanded) {
                                    Modifier.fillMaxWidth()
                                } else {
                                    Modifier.width(
                                        if (group.itemSize?.let { it >= 4 } == true)
                                            LARGE_ITEM_CARD_WIDTH
                                        else ITEM_CARD_WIDTH
                                    )
                                },
                        )
                    }
                }
            }
        }
    }
    val diagramItems =
        remember(groups) {
            groups
                .asSequence()
                .mapNotNull { it.grid }
                .flatMap { it.cells.asSequence() }
                .mapNotNull { it.item }
                .associateBy { it.id }
        }
    val overlappingItems = overlappingItemIds.mapNotNull(diagramItems::get)
    if (overlappingItems.isNotEmpty()) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { overlappingItemIds = emptyList() },
            title = { Text(stringResource(Res.string.item_diagram_choose_item)) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    overlappingItems.forEach { item ->
                        TextButton(
                            onClick = {
                                overlappingItemIds = emptyList()
                                selectedGridItemId = item.id
                            }
                        ) {
                            Text(item.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { overlappingItemIds = emptyList() }) {
                    Text(stringResource(Res.string.generic_close))
                }
            },
        )
    }
    val selectedGridItem = selectedGridItemId?.let { selectedId ->
        groups
            .asSequence()
            .mapNotNull { it.grid }
            .flatMap { it.cells.asSequence() }
            .mapNotNull { it.item }
            .firstOrNull { it.id == selectedId }
    }
    selectedGridItem?.let { item ->
        TrackerItemDetailDialog(
            item = item,
            onDismissed = { selectedGridItemId = null },
            onImagesRequested = onImagesRequested,
            onItemStateChanged = onItemStateChanged,
        )
    }
}

/** Preserve settings_popup item order and expose both mouse actions as touch controls. */
private const val MAX_ITEMS_PER_ROW = 8

@Preview
@Composable
private fun ItemTrackerPanelPreview() {
    WaystoneTheme {
        Surface {
            ItemTrackerPanel(
                groups = TrackerPreviewState.state.contentState.itemGroups,
                onImagesRequested = {},
            )
        }
    }
}
