package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGridCellViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGridViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import kotlin.math.max
import kotlin.math.roundToInt

/** Uses pack geometry, composing and requesting assets only for cells in the viewport. */
@Composable
internal fun PackItemGrid(
    grid: TrackerItemGridViewState,
    onImagesRequested: (List<String>) -> Unit,
    onItemSelected: (TrackerItemViewState) -> Unit,
    onOverlappingItemsSelected: ((List<TrackerItemViewState>) -> Unit)? = null,
    modifier: Modifier = Modifier,
    horizontal: ScrollState = rememberScrollState(),
    vertical: ScrollState = rememberScrollState(),
) {
    BoxWithConstraints(
        modifier.fillMaxWidth().height(grid.height.coerceAtMost(480).dp).clipToBounds()
    ) {
        val logger = remember { createPlatformLogger() }
        LaunchedEffect(grid.width, grid.height, grid.frozenColumnsWidth, grid.frozenRowsHeight) {
            logger.debug(
                "Item grid ${grid.width}x${grid.height}: frozen columns=${grid.frozenColumnsWidth}, " +
                    "frozen rows=${grid.frozenRowsHeight}"
            )
        }
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        val density = LocalDensity.current.density
        val scrollX = horizontal.value / density
        val scrollY = vertical.value / density
        val visible = grid.visibleCells(scrollX, scrollY, maxWidth.value, maxHeight.value)
        val paths = visible.flatMap { it.value.item?.missingImagePaths().orEmpty() }.distinct()
        LaunchedEffect(paths) { if (paths.isNotEmpty()) onImagesRequested(paths) }
        Box(Modifier.fillMaxSize().horizontalScroll(horizontal).verticalScroll(vertical)) {
            Box(
                Modifier.requiredSize(grid.width.dp, grid.height.dp)
                    .then(if (grid.isCanvas) Modifier.clipToBounds() else Modifier)
                    .drawBehind {
                        grid.backgrounds.forEach { region ->
                            region.color.toPackColor()?.let { color ->
                                drawRect(
                                    color,
                                    Offset(region.x * density, region.y * density),
                                    Size(region.width * density, region.height * density),
                                )
                            }
                        }
                    }
            ) {
                if (grid.frozenColumnsWidth > 0) {
                    Box(
                        Modifier.offset { IntOffset(horizontal.value, vertical.value) }
                            .requiredSize(grid.frozenColumnsWidth.dp, viewportHeight)
                            .background(MaterialTheme.colorScheme.surface)
                            .zIndex(1f)
                    )
                }
                if (grid.frozenRowsHeight > 0) {
                    Box(
                        Modifier.offset { IntOffset(horizontal.value, vertical.value) }
                            .requiredSize(viewportWidth, grid.frozenRowsHeight.dp)
                            .background(MaterialTheme.colorScheme.surface)
                            .zIndex(3f)
                    )
                }
                grid.labels
                    .filter { label ->
                        label.x + label.width > scrollX &&
                            label.x < scrollX + viewportWidth.value &&
                            label.y + label.height > scrollY &&
                            label.y < scrollY + viewportHeight.value
                    }
                    .forEachIndexed { index, label ->
                        key("label-$index-${label.x}-${label.y}") {
                            Text(
                                text = label.text,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier =
                                    Modifier.offset {
                                            IntOffset(
                                                (label.x * density).roundToInt(),
                                                (label.y * density).roundToInt(),
                                            )
                                        }
                                        .requiredSize(label.width.dp, label.height.dp),
                            )
                        }
                    }
                visible.forEach { (index, cell) ->
                    val item = cell.item ?: return@forEach
                    key(index) {
                        val frozenX = grid.isColumnFrozen(cell)
                        val frozenY = grid.isRowFrozen(cell)
                        val bitmap = rememberPackImageBitmap(item.imagePath, item.imageBytes)
                        val overlays = rememberPackImageBitmaps(item.overlayImageAssets)
                        val description = item.status.asString()
                        fun selectAt(x: Float, y: Float) {
                            val candidates = grid.canvasItemsAt(x, y)
                            if (candidates.size > 1 && onOverlappingItemsSelected != null) {
                                onOverlappingItemsSelected(candidates)
                            } else candidates.firstOrNull()?.let(onItemSelected)
                        }
                        TrackerItemImage(
                            item = item,
                            bitmap = bitmap,
                            overlayBitmaps = overlays,
                            imageSize = max(cell.width, cell.height).dp,
                            packGrid = true,
                            imageWidth = cell.width.dp,
                            imageHeight = cell.height.dp,
                            modifier =
                                Modifier.offset {
                                        IntOffset(
                                            (cell.x * density).roundToInt() +
                                                if (frozenX) horizontal.value else 0,
                                            (cell.y * density).roundToInt() +
                                                if (frozenY) vertical.value else 0,
                                        )
                                    }
                                    .requiredSize(cell.width.dp, cell.height.dp)
                                    .zIndex(
                                        if (frozenX && frozenY) 5f
                                        else if (frozenY) 4f
                                        else if (frozenX) 2f
                                        else if (grid.isCanvas) cell.depth.toFloat() else 0f
                                    )
                                    .drawWithContent {
                                        // Scrolling cells must not draw across the pinned bands.
                                        val left =
                                            if (frozenX) 0f
                                            else
                                                max(
                                                    0f,
                                                    (scrollX + grid.frozenColumnsWidth - cell.x) *
                                                        density,
                                                )
                                        val top =
                                            if (frozenY) 0f
                                            else
                                                max(
                                                    0f,
                                                    (scrollY + grid.frozenRowsHeight - cell.y) *
                                                        density,
                                                )
                                        clipRect(left = left, top = top) {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                                    .then(
                                        grid.pinnedCellBackground(cell)?.let {
                                            Modifier.background(it)
                                        } ?: Modifier
                                    )
                                    .then(
                                        if (grid.isCanvas)
                                            Modifier.pointerInput(grid, cell) {
                                                detectTapGestures { position ->
                                                    selectAt(
                                                        cell.x + position.x / density,
                                                        cell.y + position.y / density,
                                                    )
                                                }
                                            }
                                        else Modifier.clickable { onItemSelected(item) }
                                    )
                                    .semantics {
                                        contentDescription = description
                                        if (grid.isCanvas)
                                            onClick {
                                                selectAt(
                                                    cell.x + cell.width / 2f,
                                                    cell.y + cell.height / 2f,
                                                )
                                                true
                                            }
                                    },
                        )
                    }
                }
            }
        }
    }
}

internal fun TrackerItemGridViewState.visibleCells(
    scrollX: Float,
    scrollY: Float,
    viewportWidth: Float,
    viewportHeight: Float,
): List<IndexedValue<TrackerItemGridCellViewState>> =
    cells.withIndex().filter { (_, cell) ->
        val frozenX = isColumnFrozen(cell)
        val frozenY = isRowFrozen(cell)
        (frozenX ||
            cell.x + cell.width > scrollX + frozenColumnsWidth &&
                cell.x < scrollX + viewportWidth) &&
            (frozenY ||
                cell.y + cell.height > scrollY + frozenRowsHeight &&
                    cell.y < scrollY + viewportHeight)
    }

// Negative pack margins can place ordinary cells before the origin; they do not enable pinning.
internal fun TrackerItemGridViewState.isColumnFrozen(cell: TrackerItemGridCellViewState): Boolean =
    frozenColumnsWidth > 0 && cell.x < frozenColumnsWidth

internal fun TrackerItemGridViewState.isRowFrozen(cell: TrackerItemGridCellViewState): Boolean =
    frozenRowsHeight > 0 && cell.y < frozenRowsHeight

// Ordinary cells already sit over the widget regions. Pinned cells move onto an
// opaque surface band, so their background must be painted there separately.
internal fun TrackerItemGridViewState.pinnedCellBackground(
    cell: TrackerItemGridCellViewState
): Color? = if (isColumnFrozen(cell) || isRowFrozen(cell)) cell.background.toPackColor() else null

private val itemGridLogger = createPlatformLogger()

/** Top layers first; repeated references still offer one control for the underlying object. */
internal fun TrackerItemGridViewState.canvasItemsAt(
    x: Float,
    y: Float,
): List<TrackerItemViewState> =
    if (x < 0 || y < 0 || x >= width || y >= height) emptyList()
    else
        cells
            .withIndex()
            .filter { (_, cell) ->
                x >= cell.x && x < cell.x + cell.width && y >= cell.y && y < cell.y + cell.height
            }
            .sortedWith(
                compareByDescending<IndexedValue<TrackerItemGridCellViewState>> { it.value.depth }
                    .thenByDescending { it.index }
            )
            .mapNotNull { it.value.item }
            .distinctBy { it.id }
