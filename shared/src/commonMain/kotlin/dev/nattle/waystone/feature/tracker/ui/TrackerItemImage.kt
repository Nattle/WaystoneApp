package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerImageModifier
import dev.nattle.packsanity.feature.packruntime.domain.model.toTrackerImageModifiers
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import kotlin.math.min

@Composable
internal fun TrackerItemImage(
    item: TrackerItemViewState,
    bitmap: ImageBitmap?,
    overlayBitmaps: Map<String, ImageBitmap>,
    modifier: Modifier,
    imageSize: androidx.compose.ui.unit.Dp,
    packGrid: Boolean = false,
    imageWidth: androidx.compose.ui.unit.Dp = imageSize,
    imageHeight: androidx.compose.ui.unit.Dp = imageSize,
) {
    Box(
        modifier =
            modifier.then(
                if (packGrid) Modifier
                else
                    Modifier.background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        )
                        .then(
                            if (item.isActive) {
                                Modifier.border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                    shape = RoundedCornerShape(8.dp),
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(5.dp)
                        .alpha(if (item.isActive) 1f else 0.68f)
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            TrackerModifierImage(
                bitmap = bitmap,
                overlayBitmaps = overlayBitmaps,
                modifiers =
                    item.resolvedImageModifiers().toTrackerImageModifiers(item.disabledImageFilter),
                smoothScaling = item.smoothScaling,
                imageSize = androidx.compose.ui.unit.DpSize(imageWidth, imageHeight),
            )
        } else {
            Text(
                text = item.label.take(2).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
            )
        }
        (item.overlayText?.takeIf(String::isNotEmpty) ?: item.quantity?.toString())?.let { badge ->
            val density = LocalDensity.current
            val overlayStyle =
                item.overlayFontSize
                    ?.takeIf { it > 0 }
                    ?.let { pixels ->
                        MaterialTheme.typography.labelSmall.copy(
                            fontSize = with(density) { pixels.toFloat().toSp() }
                        )
                    } ?: MaterialTheme.typography.labelSmall
            Box(
                modifier =
                    Modifier.align(item.overlayAlignment())
                        .background(item.overlayBackground.toPackColor() ?: Color.Transparent)
            ) {
                Text(
                    text = badge,
                    modifier = Modifier.padding(horizontal = 3.dp),
                    style = overlayStyle,
                )
            }
        }
    }
}

@Composable
private fun TrackerModifierImage(
    bitmap: ImageBitmap,
    overlayBitmaps: Map<String, ImageBitmap>,
    modifiers: List<TrackerImageModifier>,
    smoothScaling: Boolean,
    imageSize: androidx.compose.ui.unit.DpSize,
    modifierIndex: Int = modifiers.lastIndex,
) {
    if (modifierIndex < 0) {
        TrackerBitmapImage(bitmap, smoothScaling, imageSize)
        return
    }
    when (val modifier = modifiers[modifierIndex]) {
        is TrackerImageModifier.Filter -> {
            val colorFilter = modifier.toColorFilter()
            if (colorFilter == null) {
                TrackerModifierImage(
                    bitmap,
                    overlayBitmaps,
                    modifiers,
                    smoothScaling,
                    imageSize,
                    modifierIndex - 1,
                )
            } else {
                Box(
                    modifier =
                        Modifier.size(imageSize).graphicsLayer { this.colorFilter = colorFilter }
                ) {
                    TrackerModifierImage(
                        bitmap,
                        overlayBitmaps,
                        modifiers,
                        smoothScaling,
                        imageSize,
                        modifierIndex - 1,
                    )
                }
            }
        }

        is TrackerImageModifier.Overlay ->
            Box(modifier = Modifier.size(imageSize)) {
                TrackerModifierImage(
                    bitmap,
                    overlayBitmaps,
                    modifiers,
                    smoothScaling,
                    imageSize,
                    modifierIndex - 1,
                )
                overlayBitmaps[modifier.path]?.let { overlayBitmap ->
                    FilteredTrackerBitmapImage(
                        bitmap = overlayBitmap,
                        filters = modifier.filters,
                        smoothScaling = smoothScaling,
                        imageSize = imageSize,
                    )
                }
            }
    }
}

@Composable
private fun FilteredTrackerBitmapImage(
    bitmap: ImageBitmap,
    filters: List<TrackerImageModifier.Filter>,
    smoothScaling: Boolean,
    imageSize: androidx.compose.ui.unit.DpSize,
    filterIndex: Int = filters.lastIndex,
) {
    if (filterIndex < 0) {
        TrackerBitmapImage(bitmap, smoothScaling, imageSize)
        return
    }
    val colorFilter = filters[filterIndex].toColorFilter()
    if (colorFilter == null) {
        FilteredTrackerBitmapImage(bitmap, filters, smoothScaling, imageSize, filterIndex - 1)
    } else {
        Box(modifier = Modifier.size(imageSize).graphicsLayer { this.colorFilter = colorFilter }) {
            FilteredTrackerBitmapImage(bitmap, filters, smoothScaling, imageSize, filterIndex - 1)
        }
    }
}

@Composable
private fun TrackerBitmapImage(
    bitmap: ImageBitmap,
    smoothScaling: Boolean,
    imageSize: androidx.compose.ui.unit.DpSize,
) {
    PackBitmapImage(
        bitmap = bitmap,
        smoothScaling = smoothScaling,
        modifier = Modifier.size(imageSize),
    )
}

/**
 * PopTracker uses #ff00ff as a color key only when it appears in an opaque corner pixel. This
 * preserves deliberate magenta details in images which do not declare it as their background.
 */
@Composable
internal fun PackBitmapImage(
    bitmap: ImageBitmap,
    smoothScaling: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorKeyPixels =
        remember(bitmap) {
            IntArray(bitmap.width * bitmap.height)
                .also { pixels ->
                    bitmap.readPixels(
                        buffer = pixels,
                        startX = 0,
                        startY = 0,
                        width = bitmap.width,
                        height = bitmap.height,
                        bufferOffset = 0,
                        stride = bitmap.width,
                    )
                }
                .takeIf { pixels ->
                    appliesPopTrackerMagentaColorKey(pixels, bitmap.width, bitmap.height)
                }
        }
    if (colorKeyPixels == null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            filterQuality = if (smoothScaling) FilterQuality.Medium else FilterQuality.None,
            modifier = modifier,
        )
        return
    }
    Canvas(modifier = modifier) {
        val scale = min(size.width / bitmap.width, size.height / bitmap.height)
        val imageWidth = bitmap.width * scale
        val imageHeight = bitmap.height * scale
        val imageOffset =
            Offset(
                x = (size.width - imageWidth) / 2f,
                y = (size.height - imageHeight) / 2f,
            )
        repeat(bitmap.height) { y ->
            repeat(bitmap.width) { x ->
                val color = colorKeyPixels[y * bitmap.width + x]
                if (color != POPTRACKER_MAGENTA) {
                    drawRect(
                        color = Color(color.toLong() and 0xFFFF_FFFFL),
                        topLeft = Offset(imageOffset.x + x * scale, imageOffset.y + y * scale),
                        size = Size(scale, scale),
                    )
                }
            }
        }
    }
}

internal fun appliesPopTrackerMagentaColorKey(
    pixels: IntArray,
    width: Int,
    height: Int,
): Boolean {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return false
    return listOf(0, width - 1, (height - 1) * width, width * height - 1).any { index ->
        pixels[index] == POPTRACKER_MAGENTA
    }
}

private const val POPTRACKER_MAGENTA = 0xFFFF00FF.toInt()

private fun TrackerImageModifier.Filter.toColorFilter(): ColorFilter? {
    return toColorMatrix()?.let(ColorFilter::colorMatrix)
}

internal fun TrackerImageModifier.Filter.toColorMatrix(): ColorMatrix? =
    when (name.lowercase()) {
        "grey",
        "gray",
        "disable" ->
            saturationMatrix(0f, TrackerColorSpace.Bt601).apply {
                this *= brightnessMatrix(2f / 3f)
            }
        "brightness" -> brightnessMatrix(arguments.firstOrNull().popTrackerFloat(0.5f))
        "dim" -> brightnessMatrix(0.5f)
        "saturation" ->
            saturationMatrix(
                amount = arguments.firstOrNull().popTrackerFloat(0.5f),
                colorSpace = arguments.getOrNull(1).toTrackerColorSpace(),
            )
        "greyscale",
        "grayscale" ->
            saturationMatrix(
                amount = 0f,
                colorSpace = arguments.firstOrNull().toTrackerColorSpace(),
            )
        else -> null
    }

private enum class TrackerColorSpace {
    Average,
    Bt601,
}

private fun String?.toTrackerColorSpace(): TrackerColorSpace =
    if (equals("bt601", ignoreCase = true) || equals("bt.601", ignoreCase = true)) {
        TrackerColorSpace.Bt601
    } else {
        TrackerColorSpace.Average
    }

private fun String?.popTrackerFloat(default: Float): Float =
    this?.toFloatOrNull()?.coerceIn(0f, 255f) ?: default

private fun saturationMatrix(amount: Float, colorSpace: TrackerColorSpace): ColorMatrix {
    val inverse = 1f - amount
    val weights =
        when (colorSpace) {
            TrackerColorSpace.Average -> floatArrayOf(1f / 3f, 1f / 3f, 1f / 3f)
            TrackerColorSpace.Bt601 -> floatArrayOf(0.21f, 0.72f, 0.07f)
        }
    val red = inverse * weights[0]
    val green = inverse * weights[1]
    val blue = inverse * weights[2]
    return ColorMatrix(
        floatArrayOf(
            red + amount,
            green,
            blue,
            0f,
            0f,
            red,
            green + amount,
            blue,
            0f,
            0f,
            red,
            green,
            blue + amount,
            0f,
            0f,
            0f,
            0f,
            0f,
            1f,
            0f,
        )
    )
}

private fun brightnessMatrix(amount: Float) =
    ColorMatrix().apply { setToScale(amount, amount, amount, 1f) }

internal fun TrackerItemViewState.resolvedImageModifiers(): String? =
    imageModifiers ?: if (applyDisabledImageFilter) "@disabled" else null

internal fun TrackerItemViewState.overlayAlignment(): Alignment =
    when (overlayAlign?.lowercase()) {
        "left" -> Alignment.BottomStart
        "center" -> Alignment.BottomCenter
        else -> Alignment.BottomEnd
    }

internal fun String?.toPackColor(): Color? {
    val hex = this?.trim()?.removePrefix("#") ?: return null
    val value = hex.toLongOrNull(16) ?: return null
    val (alpha, red, green, blue) =
        when (hex.length) {
            6 -> listOf(255L, value shr 16, value shr 8, value)
            8 -> listOf(value shr 24, value shr 16, value shr 8, value)
            else -> return null
        }.map { component -> (component and 0xff).toInt() }
    return Color(red = red, green = green, blue = blue, alpha = alpha)
}
