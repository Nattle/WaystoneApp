package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaHostedItem
import dev.nattle.packsanity.feature.packruntime.data.LuaItemState
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemGrid
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemGridCell
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemLayoutGroup
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemStage
import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.pack_setting_status_disabled

class TrackerReducerItemControlsTest : TrackerReducerTestFixture() {
    @Test
    fun exposesOrdinaryItemControlsWithRuntimeStageBoundsAndIndependentToggleStates() {
        val imported = fakeImportedPackage()
        val stages =
            listOf(
                TrackerItemStage("First", setOf("first"), "first.png"),
                TrackerItemStage("Last", setOf("last"), "last.png"),
            )
        fun item(
            id: String,
            kind: TrackerItemKind,
            disabled: Boolean = true,
            loop: Boolean = false,
        ) =
            TrackerItem(
                id,
                id,
                setOf(id),
                null,
                kind,
                null,
                false,
                stages =
                    if (
                        kind == TrackerItemKind.Progressive ||
                            kind == TrackerItemKind.ProgressiveToggle
                    )
                        stages
                    else emptyList(),
                allowDisabled = disabled,
                loops = loop,
                baseItemCode = "base",
            )
        val items =
            listOf(
                item("loop", TrackerItemKind.Progressive, false, true),
                item("bounded", TrackerItemKind.Progressive, false),
                item("off", TrackerItemKind.Progressive),
                item("composite", TrackerItemKind.CompositeToggle),
                item("progressiveToggle", TrackerItemKind.ProgressiveToggle),
                item("badged", TrackerItemKind.ToggleBadged),
                item("static", TrackerItemKind.Static),
            )
        fun reduce(states: Map<String, LuaItemState>) =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage =
                            imported.copy(
                                loadedPackage =
                                    imported.loadedPackage.copy(
                                        items = items,
                                        itemLayoutRows = listOf(items.map { it.id }),
                                    )
                            ),
                        luaItemStates = states,
                    )
                )
                .contentState
                .itemRows
                .flatten()
                .associateBy { it.id }
        val controls =
            reduce(
                mapOf(
                    "off" to LuaItemState(true, 1, 0),
                    "composite" to LuaItemState(true, 2, 0),
                    "progressiveToggle" to LuaItemState(false, 1, 0),
                )
            )
        assertTrue(controls.getValue("loop").packSettingCanDecrease)
        assertTrue(controls.getValue("loop").packSettingCanIncrease)
        assertFalse(controls.getValue("bounded").packSettingCanDecrease)
        assertTrue(controls.getValue("off").packSettingCanDecrease)
        assertEquals(TrackerPackSettingControl.Stage, controls.getValue("loop").packSettingControl)
        assertFalse(controls.getValue("composite").packSettingLeftEnabled)
        assertTrue(controls.getValue("composite").packSettingRightEnabled)
        assertEquals(
            TrackerPackSettingControl.ProgressiveToggle,
            controls.getValue("progressiveToggle").packSettingControl,
        )
        assertEquals("Last", controls.getValue("progressiveToggle").label)
        assertEquals(
            TrackerPackSettingControl.ToggleBadged,
            controls.getValue("badged").packSettingControl,
        )
        assertEquals(null, controls.getValue("static").packSettingControl)
        val last =
            reduce(mapOf("bounded" to LuaItemState(true, 1, 0), "off" to LuaItemState(false, 0, 0)))
        assertFalse(last.getValue("bounded").packSettingCanIncrease)
        assertFalse(last.getValue("off").packSettingCanDecrease)
        assertTrue(last.getValue("off").packSettingCanIncrease)
    }

    @Test
    fun preservesOrdinaryItemControlsAndResolvesCustomGridHeadersWithoutFakeBlankItems() {
        val imported = fakeImportedPackage()
        val loaded =
            imported.loadedPackage.copy(
                itemLayoutGroups =
                    listOf(
                        TrackerItemLayoutGroup(
                            title = "Inventory",
                            rows = listOf(List(20) { "dash" }),
                        ),
                        TrackerItemLayoutGroup(
                            title = "Table",
                            rows = listOf(listOf("header", "", "dash", "dash")),
                            grid =
                                TrackerItemGrid(
                                    144,
                                    36,
                                    listOf(
                                        TrackerItemGridCell("header", 5, 5, 26, 26),
                                        TrackerItemGridCell("", 41, 5, 26, 26),
                                        TrackerItemGridCell("dash", 77, 5, 26, 26),
                                        TrackerItemGridCell("dash", 113, 5, 26, 26),
                                    ),
                                ),
                        ),
                    )
            )
        val content =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage =
                            imported.copy(
                                loadedPackage = loaded,
                                itemImageAssets = mapOf("header.png" to byteArrayOf(1)),
                            ),
                        luaHostedItems =
                            mapOf(
                                "header" to LuaHostedItem("Column", "header.png", null, "!", false)
                            ),
                    )
                )
                .contentState
        val inventory = content.itemGroups.first()
        assertEquals(null, inventory.grid)
        assertEquals(20, inventory.rows.single().size)
        assertTrue(inventory.rows.single().all { it.canToggleActiveState && it.label == "Laurels" })
        val cells = content.itemGroups.last().grid!!.cells
        assertEquals(4, cells.size)
        assertEquals("header.png", cells.first().item!!.imagePath)
        assertEquals("!", cells.first().item!!.overlayText)
        assertEquals(null, cells[1].item)
        assertEquals(41, cells[1].x)
        assertEquals(listOf("laurels", "laurels"), cells.drop(2).map { it.item!!.id })
    }

    @Test
    fun exposesExplicitTouchControlsForPackSettings() {
        val imported = fakeImportedPackage()
        val settings =
            listOf(
                TrackerItem(
                    id = "toggle",
                    displayName = "Toggle",
                    codes = setOf("toggle"),
                    imagePath = null,
                    kind = TrackerItemKind.Toggle,
                    maxQuantity = null,
                    initiallyActive = false,
                ),
                TrackerItem(
                    id = "counter",
                    displayName = "Counter",
                    codes = setOf("counter"),
                    imagePath = null,
                    kind = TrackerItemKind.Consumable,
                    maxQuantity = 9,
                    initiallyActive = false,
                ),
                TrackerItem(
                    id = "stages",
                    displayName = "Stages",
                    codes = setOf("stages"),
                    imagePath = null,
                    kind = TrackerItemKind.Progressive,
                    maxQuantity = null,
                    initiallyActive = false,
                    stages =
                        listOf(
                            TrackerItemStage("One", emptySet(), null),
                            TrackerItemStage("Two", emptySet(), null),
                        ),
                ),
                TrackerItem(
                    id = "sides",
                    displayName = "Show Goal",
                    codes = setOf("show_goal"),
                    imagePath = null,
                    kind = TrackerItemKind.CompositeToggle,
                    maxQuantity = null,
                    initiallyActive = true,
                    stages =
                        listOf(
                            TrackerItemStage(null, emptySet(), null),
                            TrackerItemStage(null, emptySet(), null),
                            TrackerItemStage(null, emptySet(), null),
                            TrackerItemStage(null, emptySet(), null),
                        ),
                ),
            )
        val state =
            TrackerDomainState(
                loadedPackage =
                    imported.copy(
                        loadedPackage =
                            imported.loadedPackage.copy(
                                items = imported.loadedPackage.items + settings,
                                packSettingsLayoutRows = listOf(settings.map { it.id }),
                            )
                    )
            )

        val group = reducer.reduce(state).contentState.itemGroups.last()

        assertTrue(group.isPackSettings)
        assertEquals(
            listOf(
                TrackerPackSettingControl.Toggle,
                TrackerPackSettingControl.Quantity,
                TrackerPackSettingControl.Stage,
                TrackerPackSettingControl.Composite,
            ),
            group.rows.single().map { it.packSettingControl },
        )
        assertEquals(
            listOf(true, false, false, true),
            group.rows.single().map { it.packSettingCanDecrease },
        )
        assertEquals(
            listOf(true, true, true, true),
            group.rows.single().map { it.packSettingCanIncrease },
        )

        val atBounds =
            reducer
                .reduce(
                    state.copy(
                        receivedItemCounts = mapOf("counter" to 9),
                        packSettingStages = mapOf("stages" to 1),
                    )
                )
                .contentState
                .itemGroups
                .last()
                .rows
                .single()
        assertEquals(listOf(true, true, true, true), atBounds.map { it.packSettingCanDecrease })
        assertEquals(listOf(true, false, false, true), atBounds.map { it.packSettingCanIncrease })
        val composite = atBounds.single { it.id == "sides" }
        assertFalse(composite.packSettingLeftEnabled)
        assertFalse(composite.packSettingRightEnabled)
        assertEquals(Res.string.pack_setting_status_disabled.asUiText(), composite.status)
    }
}
