package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.waystone.feature.packruntime.data.ParserTestArchive
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class TrackerSequenceBreakDependenciesTest {
    @Test
    fun dependentSectionsKeepInspectableSequenceBreakLevelWithAndWithoutItems() = runTest {
        val archive =
            ParserTestArchive(
                mapOf(
                    "manifest.json" to
                        """{"name":"Sequence break dependency","game_name":"Test","package_uid":"sequence_dependency"}""",
                    "locations/locations.json" to
                        """[
                    {"name":"Dependent","sections":[{"name":"Check","access_rules":["@Inspect/Break"]}]},
                    {"name":"Chained","sections":[{"name":"Check","access_rules":["@Dependent/Check"]}]},
                    {"name":"Inspect","sections":[{"name":"Break","inspectable_sequence_break":true,"access_rules":["gate"]}]}
                ]""",
                )
            )
        val loaded = createWaystonePackParser(logger = NoOpPopLogger).load(archive).getOrThrow()
        for (gate in listOf(0, 1)) {
            val access = loaded.resolveLocationAccessibility(mapOf("gate" to gate), RuleEvaluator())
            assertEquals(5, access["@Inspect/Break"] ?: 0, "Inspectable level with gate=$gate")
            assertEquals(5, access["@Dependent/Check"] ?: 0, "Dependency level with gate=$gate")
            assertEquals(5, access["@Chained/Check"] ?: 0, "Chained dependency with gate=$gate")
        }
    }
}
