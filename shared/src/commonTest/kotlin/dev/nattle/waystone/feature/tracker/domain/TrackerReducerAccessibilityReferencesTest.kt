package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocation
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleTerm
import kotlin.test.Test
import kotlin.test.assertEquals

class TrackerReducerAccessibilityReferencesTest : TrackerReducerTestFixture() {
    @Test
    fun countsRepeatedReceivedItemsForProgressiveRules() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val section = location.sections.single()
        val packageWithProgressiveRule =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        items =
                            listOf(
                                importedPackage.loadedPackage.items
                                    .single()
                                    .copy(kind = TrackerItemKind.Progressive)
                            ),
                        locations =
                            listOf(
                                location.copy(
                                    sections =
                                        listOf(
                                            section.copy(
                                                accessRules =
                                                    listOf(
                                                        RuleExpression.And(
                                                            listOf(
                                                                RuleTerm(
                                                                    "dash",
                                                                    requiredQuantity = 2,
                                                                )
                                                            )
                                                        )
                                                    )
                                            )
                                        )
                                )
                            ),
                    )
            )

        val oneItem =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = packageWithProgressiveRule,
                    selectedMapName = "overworld",
                    receivedItemCounts = mapOf("dash" to 1),
                )
            )
        val twoItems =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = packageWithProgressiveRule,
                    selectedMapName = "overworld",
                    receivedItemCounts = mapOf("dash" to 2),
                )
            )

        assertEquals(
            TrackerCheckStateViewState.Unavailable,
            oneItem.contentState.markers.single().state,
        )
        assertEquals(
            TrackerCheckStateViewState.Available,
            twoItems.contentState.markers.single().state,
        )
    }

    @Test
    fun resolvesReferencedLocationAccessibilityToAFixedPoint() {
        val importedPackage = fakeImportedPackage()
        val template = importedPackage.loadedPackage.locations.single()
        val templateSection = template.sections.single()
        val ladderRule = rule($$"$has_ladder|ladders_near_overworld_checkpoint")
        val eastOverworldRule = rule("@East Overworld", directAccessibility = true)
        val belltowerMainRule = rule("@Forest Belltower Main", directAccessibility = true)
        val belltowerLowerRule = rule("@Forest Belltower Lower", directAccessibility = true)

        fun region(
            name: String,
            rules: List<RuleExpression>,
            hasMarker: Boolean = false,
        ): TrackerLocation =
            template.copy(
                id = name.lowercase().replace(' ', '-'),
                name = name,
                mapLocations = if (hasMarker) template.mapLocations else emptyList(),
                sections =
                    if (hasMarker) listOf(templateSection.copy(accessRules = rules))
                    else emptyList(),
                accessRules = rules,
            )

        val tunicPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                region("East Forest", belltowerLowerRule, hasMarker = true),
                                region("Forest Belltower Lower", belltowerMainRule),
                                region("Forest Belltower Main", eastOverworldRule),
                                region("East Overworld", ladderRule),
                            )
                    )
            )

        val marker =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = tunicPackage,
                        selectedMapName = "overworld",
                        luaRuleValues =
                            mapOf($$"$has_ladder|ladders_near_overworld_checkpoint" to 1),
                    )
                )
                .contentState
                .markers
                .single()

        assertEquals(TrackerCheckStateViewState.Available, marker.state)
    }

    @Test
    fun resolvesHumanReadableNestedLocationPaths() {
        val importedPackage = fakeImportedPackage()
        val template = importedPackage.loadedPackage.locations.single()
        val templateSection = template.sections.single()
        val child =
            template.copy(
                id = "world/death-gauntlet-roof/plant-access",
                name = "DeathGauntletRoofPlantAccessConnection",
                parentId = "world/death-gauntlet-roof",
                mapLocations = emptyList(),
                sections = emptyList(),
                children = emptyList(),
                accessRules = emptyList(),
            )
        val parent =
            template.copy(
                id = "world/death-gauntlet-roof",
                name = "DeathGauntletRoofConnection",
                mapLocations = emptyList(),
                sections = emptyList(),
                children = listOf(child),
                accessRules = emptyList(),
            )
        val markerRule =
            rule(
                "@DeathGauntletRoofConnection/DeathGauntletRoofPlantAccessConnection",
                directAccessibility = true,
            )
        val marker =
            template.copy(
                id = "plant-pickup",
                name = "Plant Pickup",
                sections = listOf(templateSection.copy(accessRules = markerRule)),
                accessRules = markerRule,
            )
        val oriPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(locations = listOf(marker, parent))
            )

        val result =
            reducer
                .reduce(
                    TrackerDomainState(loadedPackage = oriPackage, selectedMapName = "overworld")
                )
                .contentState
                .markers
                .single()

        assertEquals(TrackerCheckStateViewState.Available, result.state)
    }

    @Test
    fun resolvesReferencedLocationSections() {
        val importedPackage = fakeImportedPackage()
        val template = importedPackage.loadedPackage.locations.single()
        val templateSection = template.sections.single()
        val source =
            template.copy(
                id = "connections",
                name = "Connections",
                mapLocations = emptyList(),
                sections =
                    listOf(
                        templateSection.copy(
                            fullId = "connections/east-exit",
                            name = "East Exit",
                            accessRules = emptyList(),
                        )
                    ),
                accessRules = emptyList(),
            )
        val markerRule = rule("@Connections/East Exit", directAccessibility = true)
        val marker =
            template.copy(
                id = "east-pickup",
                name = "East Pickup",
                sections = listOf(templateSection.copy(accessRules = markerRule)),
                accessRules = markerRule,
            )
        val trackerPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(locations = listOf(marker, source))
            )

        val result =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = trackerPackage,
                        selectedMapName = "overworld",
                    )
                )
                .contentState
                .markers
                .single()

        assertEquals(TrackerCheckStateViewState.Available, result.state)
    }

    @Test
    fun mapsSequenceBreakAndMixedCheckStates() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val section = location.sections.single()
        val speedrunOnly =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage =
                        importedPackage.copy(
                            loadedPackage =
                                importedPackage.loadedPackage.copy(
                                    locations =
                                        listOf(
                                            location.copy(
                                                sections =
                                                    listOf(section.copy(sequenceBreak = true))
                                            )
                                        )
                                )
                        ),
                    selectedMapName = "overworld",
                )
            )
        val mixed =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage =
                        importedPackage.copy(
                            loadedPackage =
                                importedPackage.loadedPackage.copy(
                                    locations =
                                        listOf(
                                            location.copy(
                                                sections =
                                                    listOf(
                                                        section,
                                                        section.copy(
                                                            fullId = "secret/locked",
                                                            accessRules =
                                                                listOf(
                                                                    RuleExpression.And(
                                                                        listOf(RuleTerm("lantern"))
                                                                    )
                                                                ),
                                                        ),
                                                    )
                                            )
                                        )
                                )
                        ),
                    selectedMapName = "overworld",
                )
            )

        assertEquals(
            TrackerCheckStateViewState.AvailableWithSequenceBreak,
            speedrunOnly.contentState.markers.single().state,
        )
        assertEquals(TrackerCheckStateViewState.Mixed, mixed.contentState.markers.single().state)
    }
}
