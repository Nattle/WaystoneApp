package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.waystone.feature.packruntime.data.ParserTestArchive
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import dev.nattle.waystone.feature.packruntime.data.locationAliasPriorityArchive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class TrackerLocationAliasPriorityTest {
    @Test
    fun shortenedRegionsResolveBeforeSectionsAndKeepFirstRegionIdentity() = runTest {
        val loaded =
            createWaystonePackParser(logger = NoOpPopLogger)
                .load(
                    ParserTestArchive(
                        mapOf(
                            "manifest.json" to
                                """{"name":"Region references","game_name":"Test","package_uid":"regions"}""",
                            "locations/locations.json" to
                                """[
                    {"name":"World","children":[{"name":"Area","children":[
                        {"name":"Door","access_rules":["gate"]}
                    ]}]},
                    {"name":"Other","children":[{"name":"Area","children":[{"name":"Door"}]}]},
                    {"name":"Area","sections":[{"name":"Door"}]},
                    {"name":"Dependent","access_rules":["@Area/Door"],"sections":[{"name":"Check"}]},
                    {"name":"Full dependent","access_rules":["@World/Area/Door"],"sections":[{"name":"Check"}]},
                    {"name":"Leaf dependent","access_rules":["@Door"],"sections":[{"name":"Check"}]},
                    {"name":"Exact","children":[{"name":"Door"}]},
                    {"name":"First","children":[{"name":"Exact","children":[{"name":"Door","access_rules":["never"]}]}]},
                    {"name":"Exact dependent","access_rules":["@Exact/Door"],"sections":[{"name":"Check"}]}
                ]""",
                        )
                    )
                )
                .getOrThrow()
        for (gate in listOf(0, 1, 0, 1)) {
            val access = loaded.resolveLocationAccessibility(mapOf("gate" to gate), RuleEvaluator())
            for (name in listOf("Dependent", "Full dependent", "Leaf dependent")) {
                assertEquals(
                    if (gate == 1) 6 else 0,
                    access["@$name/Check"] ?: 0,
                    "$name with gate=$gate",
                )
            }
            assertEquals(6, access["@Exact dependent/Check"] ?: 0, "Exact region must win")
        }
    }

    @Test
    fun exactAndFirstSectionlessParentsStopSuffixAccessFallback() = runTest {
        val loaded =
            createWaystonePackParser(logger = NoOpPopLogger)
                .load(locationAliasPriorityArchive())
                .getOrThrow()
        val access = loaded.resolveLocationAccessibility(mapOf("gate" to 0), RuleEvaluator())
        assertEquals(6, access["@B/Check"] ?: 0, "Shortened section ref must resolve")
        assertEquals(6, access["@Alias dependent/Check"] ?: 0)
        assertEquals(
            0,
            access["@Conflicting alias dependent/Check"] ?: 0,
            "First suffix parent remains authoritative",
        )
        assertEquals(0, access["@Exact parent dependent/Check"] ?: 0, "Exact parent must win")
        assertEquals(
            0,
            access["@Exact sectionless parent dependent/Check"] ?: 0,
            "Exact empty parent stops fallback",
        )
        assertEquals(
            0,
            access["@First suffix parent dependent/Check"] ?: 0,
            "First suffix empty parent stops fallback",
        )
    }
}
