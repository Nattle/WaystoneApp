package dev.nattle.waystone.feature.packruntime.data

import androidx.compose.ui.graphics.toPixelMap
import dev.nattle.packsanity.core.json.JsoncNormalizer
import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.feature.packruntime.data.PackSanityPackParser
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleParser
import dev.nattle.waystone.core.logging.createPlatformLogger
import org.jetbrains.compose.resources.decodeToImageBitmap

fun createWaystonePackParser(
    jsoncNormalizer: JsoncNormalizer = JsoncNormalizer(),
    ruleParser: RuleParser = RuleParser(),
    logger: PopLogger = createPlatformLogger(),
): PackSanityPackParser =
    PackSanityPackParser(jsoncNormalizer, ruleParser, logger) { bytes ->
        val bitmap = bytes.decodeToImageBitmap()
        if (bitmap.width.toLong() * bitmap.height > 1024 * 1024) false
        else {
            val pixels = bitmap.toPixelMap()
            (0 until pixels.height).all { y ->
                (0 until pixels.width).all { x -> pixels[x, y].alpha == 0f }
            }
        }
    }
