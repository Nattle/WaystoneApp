package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaLocationState
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleTerm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrackerReducerVisibilityAndAccessibilityTest : TrackerReducerTestFixture() {
    @Test
    fun reducesArchipelagoLocationStateIntoMarkerState() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = fakeImportedPackage(),
                    selectedMapName = "overworld",
                    checkedLocationKeys = setOf("Secret Chest"),
                )
            )

        assertEquals(
            TrackerCheckStateViewState.Complete,
            viewState.contentState.markers.single().state,
        )
        assertEquals(
            TrackerCheckStateViewState.Complete,
            viewState.contentState.markers.single().state,
        )
        assertFalse(
            viewState.contentState.markers.single().segments.single().canManuallyChangeState
        )
    }

    @Test
    fun hidesLocationsUntilTheirVisibilityRuleIsEnabled() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val visibilityRule = listOf(RuleExpression.And(listOf(RuleTerm("breakable_shuffle"))))
        val gatedPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(
                                    visibilityRules = visibilityRule,
                                    sections =
                                        location.sections.map {
                                            it.copy(visibilityRules = visibilityRule)
                                        },
                                )
                            )
                    )
            )

        val hidden =
            reducer.reduce(
                TrackerDomainState(loadedPackage = gatedPackage, selectedMapName = "overworld")
            )
        val visible =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = gatedPackage,
                    selectedMapName = "overworld",
                    slotDataCodes = setOf("breakable_shuffle"),
                )
            )

        assertTrue(hidden.contentState.markers.isEmpty())
        assertEquals(1, visible.contentState.markers.size)
    }

    @Test
    fun nonzeroDirectAccessibilitySatisfiesVisibilityRules() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val visibilityRule = rule($$"^$CanSee", directAccessibility = true)
        val gatedPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(
                                    visibilityRules = visibilityRule,
                                    sections =
                                        location.sections.map {
                                            it.copy(visibilityRules = visibilityRule)
                                        },
                                )
                            )
                    )
            )

        val visible =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = gatedPackage,
                    selectedMapName = "overworld",
                    luaRuleValues = mapOf($$"^$CanSee" to 3),
                )
            )

        assertEquals(1, visible.contentState.markers.size)
    }

    @Test
    fun directLuaAccessStateWinsOverStagedLocationAccessibility() {
        val importedPackage = fakeImportedPackage()
        val section = importedPackage.loadedPackage.locations.single().sections.single()
        val libraryRule = $$"^$CanReach|Library Item"
        val packageWithoutStaticAccess =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        items =
                            importedPackage.loadedPackage.items.map {
                                it.copy(initiallyActive = false)
                            },
                        locations =
                            listOf(
                                importedPackage.loadedPackage.locations
                                    .single()
                                    .copy(
                                        sections =
                                            listOf(
                                                section.copy(
                                                    accessRules =
                                                        rule(
                                                            libraryRule,
                                                            directAccessibility = true,
                                                        )
                                                )
                                            )
                                    )
                            ),
                    )
            )

        val state =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = packageWithoutStaticAccess,
                        selectedMapName = "overworld",
                        luaRuleValues = mapOf(libraryRule to 3),
                        luaLocationStates =
                            mapOf(
                                section.fullId to
                                    LuaLocationState(
                                        chestCount = 1,
                                        availableChestCount = 1,
                                        accessibilityLevel = 6,
                                    )
                            ),
                    )
                )
                .contentState
                .markers
                .single()
                .state

        assertEquals(TrackerCheckStateViewState.Inspectable, state)
    }

    @Test
    fun stagedLocationAccessibilityCannotMakeAnUnavailableCheckAvailable() {
        val importedPackage = fakeImportedPackage()
        val section = importedPackage.loadedPackage.locations.single().sections.single()
        val packageWithoutStaticAccess =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        items =
                            importedPackage.loadedPackage.items.map {
                                it.copy(initiallyActive = false)
                            }
                    )
            )

        val state =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = packageWithoutStaticAccess,
                        selectedMapName = "overworld",
                        luaLocationStates =
                            mapOf(
                                section.fullId to
                                    LuaLocationState(
                                        chestCount = 1,
                                        availableChestCount = 1,
                                        accessibilityLevel = 6,
                                    )
                            ),
                    )
                )
                .contentState
                .markers
                .single()
                .state

        assertEquals(TrackerCheckStateViewState.Unavailable, state)
    }
}
