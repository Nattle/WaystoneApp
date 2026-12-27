package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaItemState
import dev.nattle.packsanity.feature.packruntime.data.LuaLocationState
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleTerm
import kotlin.test.Test
import kotlin.test.assertEquals

class TrackerReducerCompletionTest : TrackerReducerTestFixture() {
    @Test
    fun keepsExactLuaProviderCountsWhenAnActiveToggleSharesTheCode() {
        val base = fakeImportedPackage()
        val location = base.loadedPackage.locations.single()
        val section = location.sections.single()
        val state =
            TrackerDomainState(
                selectedMapName = "overworld",
                luaItemStates = mapOf("laurels" to LuaItemState(true, 0, 0)),
                luaItemCounts = mapOf("dash" to 1),
            )
        fun marker(requiredCount: Int, ruleCount: Int): TrackerCheckStateViewState {
            val rules = listOf(RuleExpression.And(listOf(RuleTerm("dash", requiredCount))))
            val updatedLocation =
                location.copy(sections = listOf(section.copy(accessRules = rules)))
            val imported =
                base.copy(
                    loadedPackage = base.loadedPackage.copy(locations = listOf(updatedLocation))
                )
            return reducer
                .reduce(
                    state.copy(loadedPackage = imported, luaRuleValues = mapOf("dash" to ruleCount))
                )
                .contentState
                .markers
                .single()
                .state
        }
        assertEquals(TrackerCheckStateViewState.Available, marker(requiredCount = 2, ruleCount = 2))
        assertEquals(
            TrackerCheckStateViewState.Unavailable,
            marker(requiredCount = 1, ruleCount = 0),
        )
    }

    @Test
    fun requiresBothTheHostedItemAndTheChestCheckForCompletion() {
        val base = fakeImportedPackage()
        val location = base.loadedPackage.locations.single()
        val section =
            location.sections
                .single()
                .copy(hostedItems = listOf("event"), mappedLocationIds = setOf(100))
        val imported =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        locations = listOf(location.copy(sections = listOf(section)))
                    )
            )
        val state =
            TrackerDomainState(
                loadedPackage = imported,
                selectedMapName = "overworld",
                receivedItemCounts = mapOf("event" to 1),
            )
        fun marker(hasEvent: Boolean, checked: Boolean) =
            reducer
                .reduce(
                    state.copy(
                        luaItemCounts = mapOf("event" to if (hasEvent) 1 else 0),
                        luaLocationStates =
                            mapOf(section.fullId to LuaLocationState(1, if (checked) 0 else 1, 6)),
                        checkedLocationKeys = if (checked) setOf("100") else emptySet(),
                    )
                )
                .contentState
                .markers
                .single()
                .state

        assertEquals(TrackerCheckStateViewState.Available, marker(hasEvent = true, checked = false))
        assertEquals(TrackerCheckStateViewState.Available, marker(hasEvent = false, checked = true))
        assertEquals(TrackerCheckStateViewState.Complete, marker(hasEvent = true, checked = true))
    }

    @Test
    fun matchesCheckedLocationAgainstHostedItems() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val section = location.sections.single()
        val packageWithHostedItem =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(
                                    sections = listOf(section.copy(hostedItems = listOf("100")))
                                )
                            )
                    )
            )

        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = packageWithHostedItem,
                    selectedMapName = "overworld",
                    checkedLocationKeys = setOf("100"),
                )
            )

        assertEquals(
            TrackerCheckStateViewState.Complete,
            viewState.contentState.markers.single().state,
        )
    }

    @Test
    fun showsHostedItemsInMapPopupWithoutTurningThemIntoCompletedChecks() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val chest = location.sections.single()
        val packageWithMerchantInventory =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        items =
                            importedPackage.loadedPackage.items +
                                listOf(
                                    TrackerItem(
                                        id = "merchant_arrows",
                                        displayName = "10 Arrows",
                                        codes = setOf("merchant_arrows"),
                                        imagePath = null,
                                        kind = TrackerItemKind.Consumable,
                                        maxQuantity = 99,
                                        initiallyActive = false,
                                    ),
                                    TrackerItem(
                                        id = "merchant_gems",
                                        displayName = "100 Gems",
                                        codes = setOf("merchant_gems"),
                                        imagePath = null,
                                        kind = TrackerItemKind.Consumable,
                                        maxQuantity = 999,
                                        initiallyActive = false,
                                    ),
                                ),
                        locations =
                            listOf(
                                location.copy(
                                    sections =
                                        listOf(
                                            chest,
                                            chest.copy(
                                                fullId = "secret/fish-trade",
                                                name = "Bottle Merchant Fish Trade",
                                                itemCount = 0,
                                                hostedItems = listOf("merchant_arrows"),
                                            ),
                                            chest.copy(
                                                fullId = "secret/golden-bee-trade",
                                                name = "Bottle Merchant Golden Bee Trade",
                                                itemCount = 0,
                                                hostedItems = listOf("merchant_gems"),
                                            ),
                                        )
                                )
                            ),
                    )
            )

        val marker =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = packageWithMerchantInventory,
                        selectedMapName = "overworld",
                        receivedItemCounts =
                            mapOf(
                                "merchant_arrows" to 10,
                                "merchant_gems" to 100,
                            ),
                    )
                )
                .contentState
                .markers
                .single()

        assertEquals(listOf("Chest"), marker.segments.map { it.label })
        assertEquals(TrackerCheckStateViewState.Available, marker.state)
        assertEquals(
            listOf("Bottle Merchant Fish Trade", "Bottle Merchant Golden Bee Trade"),
            marker.hostedItemGroups.map { it.label },
        )
        assertEquals(
            listOf("10 Arrows", "100 Gems"),
            marker.hostedItemGroups.flatMap { group -> group.items }.map { item -> item.label },
        )
        assertEquals(
            listOf(10, 100),
            marker.hostedItemGroups.flatMap { group -> group.items }.map { item -> item.quantity },
        )
    }

    @Test
    fun matchesCheckedLocationAgainstMappedArchipelagoIds() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val section = location.sections.single()
        val packageWithLocationMapping =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(
                                    sections = listOf(section.copy(mappedLocationIds = setOf(100)))
                                )
                            )
                    )
            )

        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = packageWithLocationMapping,
                    selectedMapName = "overworld",
                    checkedLocationKeys = setOf("100"),
                )
            )

        assertEquals(
            TrackerCheckStateViewState.Complete,
            viewState.contentState.markers.single().state,
        )
    }

    @Test
    fun keepsGroupedMappedLocationsMixedUntilEveryLocationIsChecked() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val section = location.sections.single()
        val packageWithGroupedLocationMapping =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(
                                    sections =
                                        listOf(
                                            section.copy(
                                                itemCount = 2,
                                                mappedLocationIds = setOf(100, 101),
                                            )
                                        )
                                )
                            )
                    )
            )

        val partiallyChecked =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = packageWithGroupedLocationMapping,
                    selectedMapName = "overworld",
                    checkedLocationKeys = setOf("100"),
                )
            )
        val fullyChecked =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = packageWithGroupedLocationMapping,
                    selectedMapName = "overworld",
                    checkedLocationKeys = setOf("100", "101"),
                )
            )

        assertEquals(
            TrackerCheckStateViewState.Mixed,
            partiallyChecked.contentState.markers.single().state,
        )
        assertEquals(
            TrackerCheckStateViewState.Complete,
            fullyChecked.contentState.markers.single().state,
        )
    }

    @Test
    fun doesNotTreatConfiguredChestCapacityAsPartialProgress() {
        val importedPackage = fakeImportedPackage()
        val section = importedPackage.loadedPackage.locations.single().sections.single()

        val marker =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = importedPackage,
                        selectedMapName = "overworld",
                        receivedItemCounts = mapOf("dash" to 1),
                        luaLocationStates =
                            mapOf(
                                section.fullId to
                                    LuaLocationState(
                                        chestCount = 20,
                                        availableChestCount = 5,
                                        accessibilityLevel = 6,
                                    )
                            ),
                    )
                )
                .contentState
                .markers
                .single()

        assertEquals(TrackerCheckStateViewState.Available, marker.state)
    }

    @Test
    fun keepsMappedSectionsThatAreNotLocationsInTheConnectedSeed() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val section = location.sections.single()
        val groupedPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(
                                    sections =
                                        listOf(
                                            section.copy(
                                                name = "Regular",
                                                mappedLocationIds = setOf(100),
                                            ),
                                            section.copy(
                                                fullId = "secret/golden",
                                                name = "Golden Strawberry",
                                                mappedLocationIds = setOf(200),
                                            ),
                                            section.copy(
                                                fullId = "secret/unmapped",
                                                name = "Unmapped pack section",
                                                mappedLocationIds = emptySet(),
                                            ),
                                        )
                                )
                            )
                    )
            )

        val marker =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = groupedPackage,
                        selectedMapName = "overworld",
                        seedLocationIds = setOf(100),
                    )
                )
                .contentState
                .markers
                .single()

        assertEquals(
            listOf("Regular", "Golden Strawberry", "Unmapped pack section"),
            marker.segments.map { it.label },
        )
    }

    @Test
    fun keepsMarkerWhenAllOfItsMappedSectionsAreAbsentFromTheConnectedSeed() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val hiddenPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(
                                    sections =
                                        location.sections.map { section ->
                                            section.copy(mappedLocationIds = setOf(200))
                                        }
                                )
                            )
                    )
            )

        val content =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = hiddenPackage,
                        selectedMapName = "overworld",
                        seedLocationIds = setOf(100),
                    )
                )
                .contentState

        assertEquals(1, content.markers.size)
    }

    @Test
    fun matchesAreaQualifiedCheckedLocationNames() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val section = location.sections.single()
        val frogsDomainPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(
                                    id = "frog-s-domain/chest-by-the-table",
                                    name = "Chest by the Table",
                                    sections =
                                        listOf(
                                            section.copy(name = "Oh No! Our Frogs! They're Dead!")
                                        ),
                                )
                            )
                    )
            )

        val locationName =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = frogsDomainPackage,
                    selectedMapName = "overworld",
                    checkedLocationKeys = setOf("Frogs Domain - Chest by the Table"),
                )
            )
        val sectionName =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = frogsDomainPackage,
                    selectedMapName = "overworld",
                    checkedLocationKeys =
                        setOf(
                            "Frog's Domain - Chest by the Table - Oh No! Our Frogs! They're Dead!"
                        ),
                )
            )

        assertEquals(
            TrackerCheckStateViewState.Complete,
            locationName.contentState.markers.single().state,
        )
        assertEquals(
            TrackerCheckStateViewState.Complete,
            sectionName.contentState.markers.single().state,
        )
    }
}
