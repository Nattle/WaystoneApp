package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.MapLocation
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocation
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocationSection
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMap
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMapView
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerPack
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerVariant
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleTerm
import dev.nattle.waystone.core.files.AppFileRef

internal fun fakeImportedPackage(
    mapImageAssets: Map<String, ByteArray> = mapOf("maps/overworld.png" to byteArrayOf(1, 2, 3)),
    includeSecondMap: Boolean = false,
    includeThirdMap: Boolean = false,
): ImportedTrackerPackage =
    ImportedTrackerPackage(
        file = AppFileRef("tunic.zip", "TunicTracker.zip", "/tmp/tunic.zip"),
        loadedPackage =
            LoadedTrackerPackage(
                pack =
                    TrackerPack(
                        uid = "tunic",
                        name = "Tunic",
                        gameName = "Tunic",
                        platform = "PC",
                        platformOverride = null,
                        packageVersion = null,
                        minPackSanityVersion = null,
                        targetPackSanityVersion = null,
                        variants = listOf(TrackerVariant("standard", "Standard", emptySet())),
                    ),
                maps =
                    buildList {
                        add(TrackerMap("overworld", "maps/overworld.png"))
                        if (includeSecondMap)
                            add(TrackerMap("frogs_domain", "maps/frogs_domain.png"))
                        if (includeThirdMap) add(TrackerMap("east_forest", "maps/east_forest.png"))
                    },
                items =
                    listOf(
                        TrackerItem(
                            "laurels",
                            "Laurels",
                            setOf("dash"),
                            null,
                            TrackerItemKind.Toggle,
                            null,
                            true,
                        )
                    ),
                locations =
                    listOf(
                        TrackerLocation(
                            id = "secret",
                            name = "Secret Chest",
                            parentId = null,
                            mapLocations =
                                listOf(
                                        MapLocation(
                                            "overworld",
                                            10,
                                            20,
                                            null,
                                            null,
                                            null,
                                            emptyList(),
                                            emptyList(),
                                        ),
                                        if (includeSecondMap)
                                            MapLocation(
                                                "frogs_domain",
                                                30,
                                                40,
                                                null,
                                                null,
                                                null,
                                                emptyList(),
                                                emptyList(),
                                            )
                                        else null,
                                        if (includeThirdMap)
                                            MapLocation(
                                                "east_forest",
                                                50,
                                                60,
                                                null,
                                                null,
                                                null,
                                                emptyList(),
                                                emptyList(),
                                            )
                                        else null,
                                    )
                                    .filterNotNull(),
                            sections =
                                listOf(
                                    TrackerLocationSection(
                                        fullId = "secret/chest",
                                        name = "Chest",
                                        ref = null,
                                        itemCount = 1,
                                        hostedItems = emptyList(),
                                        clearAsGroup = false,
                                        accessRules =
                                            listOf(RuleExpression.And(listOf(RuleTerm("dash")))),
                                        visibilityRules = emptyList(),
                                        sequenceBreak = false,
                                    )
                                ),
                            children = emptyList(),
                            accessRules = emptyList(),
                            visibilityRules = emptyList(),
                        )
                    ),
                mapViews =
                    buildList {
                        add(TrackerMapView("Overworld", listOf("overworld")))
                        if (includeSecondMap)
                            add(TrackerMapView("Frog's Domain", listOf("frogs_domain")))
                        if (includeThirdMap)
                            add(TrackerMapView("East Forest", listOf("east_forest")))
                    },
                diagnostics =
                    listOf("Lua runtime is not enabled; using the JSON-first pack subset."),
            ),
        mapImageAssets = mapImageAssets,
    )
