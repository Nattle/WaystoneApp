package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaItemState
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemLayoutGroup
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemStage
import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.item_status_progressive_off
import waystone.shared.generated.resources.item_status_progressive_stage

class TrackerReducerItemPresentationTest : TrackerReducerTestFixture() {
    @Test
    fun rendersTheImplicitOffStageBeforeProgressiveStages() {
        val importedPackage = fakeImportedPackage()
        val stickImage = byteArrayOf(4, 5, 6)
        val swordImage = byteArrayOf(7, 8, 9)
        val packageWithItems =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        items =
                            listOf(
                                TrackerItem(
                                    id = "sword",
                                    displayName = "Sword",
                                    codes = setOf("sword"),
                                    imagePath = null,
                                    kind = TrackerItemKind.Progressive,
                                    maxQuantity = null,
                                    initiallyActive = false,
                                    allowDisabled = true,
                                    stages =
                                        listOf(
                                            TrackerItemStage(
                                                "Stick",
                                                setOf("stick"),
                                                "images/stick.png",
                                            ),
                                            TrackerItemStage(
                                                "Sword",
                                                setOf("sword"),
                                                "images/sword.png",
                                            ),
                                        ),
                                ),
                                TrackerItem(
                                    "bomb",
                                    "Bombs",
                                    setOf("bomb"),
                                    "images/bomb.png",
                                    TrackerItemKind.Consumable,
                                    9,
                                    false,
                                ),
                            ),
                        itemLayoutRows = listOf(listOf("sword", "bomb")),
                    ),
                itemImageAssets =
                    mapOf(
                        "images/stick.png" to stickImage,
                        "images/sword.png" to swordImage,
                    ),
            )

        fun itemRowsAt(progressiveCount: Int) =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = packageWithItems,
                        receivedItemCounts = mapOf("sword" to progressiveCount, "bomb" to 3),
                    )
                )
                .contentState
                .itemRows

        val offRows = itemRowsAt(progressiveCount = 0)
        val firstStageRows = itemRowsAt(progressiveCount = 1)
        val secondStageRows = itemRowsAt(progressiveCount = 2)

        assertEquals(1, offRows.size)
        assertEquals(listOf("Stick", "Bombs"), offRows.single().map { it.label })
        assertEquals("images/stick.png", offRows.single().first().imagePath)
        assertFalse(offRows.single().first().isActive)
        assertTrue(offRows.single().first().applyDisabledImageFilter)
        assertEquals(
            Res.string.item_status_progressive_off.asUiText("Stick", 2),
            offRows.single().first().status,
        )

        assertEquals("Stick", firstStageRows.single().first().label)
        assertEquals("images/stick.png", firstStageRows.single().first().imagePath)
        assertTrue(firstStageRows.single().first().isActive)
        assertTrue(stickImage.contentEquals(firstStageRows.single().first().imageBytes!!))
        assertEquals(
            Res.string.item_status_progressive_stage.asUiText("Stick", 1, 2),
            firstStageRows.single().first().status,
        )

        assertEquals("Sword", secondStageRows.single().first().label)
        assertEquals("images/sword.png", secondStageRows.single().first().imagePath)
        assertTrue(secondStageRows.single().first().isActive)
        assertTrue(swordImage.contentEquals(secondStageRows.single().first().imageBytes!!))
        assertEquals(3, secondStageRows.single().last().quantity)
    }

    @Test
    fun inactiveToggleUsesDisabledImageAndModifierPipeline() {
        val importedPackage = fakeImportedPackage()
        val disabledBytes = byteArrayOf(9, 8, 7)
        val packageWithToggle =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        items =
                            listOf(
                                TrackerItem(
                                    id = "rival",
                                    displayName = "Rival",
                                    codes = setOf("rival"),
                                    imagePath = "images/rival.png",
                                    kind = TrackerItemKind.Toggle,
                                    maxQuantity = null,
                                    initiallyActive = false,
                                    allowDisabled = true,
                                    imageModifiers =
                                        "@disabled,overlay|images/active.png|@disabled",
                                    disabledImagePath = "images/rival-off.png",
                                    disabledImageModifiers = "overlay|images/inactive.png",
                                )
                            ),
                        itemLayoutRows = listOf(listOf("rival")),
                    ),
                itemImageAssets = mapOf("images/rival-off.png" to disabledBytes),
            )

        val item =
            reducer
                .reduce(TrackerDomainState(loadedPackage = packageWithToggle))
                .contentState
                .itemRows
                .single()
                .single()

        assertFalse(item.isActive)
        assertEquals("images/rival-off.png", item.imagePath)
        assertTrue(disabledBytes.contentEquals(item.imageBytes!!))
        assertEquals("overlay|images/inactive.png", item.imageModifiers)
        assertFalse(item.applyDisabledImageFilter)
    }

    @Test
    fun rendersNonDisableableProgressivesAtTheirFirstStageImmediately() {
        val importedPackage = fakeImportedPackage()
        val progressive =
            TrackerItem(
                id = "sword",
                displayName = "Sword",
                codes = setOf("sword"),
                imagePath = null,
                kind = TrackerItemKind.Progressive,
                maxQuantity = null,
                initiallyActive = false,
                allowDisabled = false,
                stages =
                    listOf(
                        TrackerItemStage("Stick", setOf("stick"), "images/stick.png"),
                        TrackerItemStage("Sword", setOf("sword"), "images/sword.png"),
                    ),
            )
        val packageWithProgressive =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        items = listOf(progressive),
                        itemLayoutRows = listOf(listOf("sword")),
                    )
            )

        fun itemAt(progressiveCount: Int) =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = packageWithProgressive,
                        receivedItemCounts = mapOf("sword" to progressiveCount),
                    )
                )
                .contentState
                .itemRows
                .single()
                .single()

        assertEquals("Stick", itemAt(progressiveCount = 0).label)
        assertTrue(itemAt(progressiveCount = 0).isActive)
        assertEquals("Sword", itemAt(progressiveCount = 1).label)
    }

    @Test
    fun rendersLuaSnapshotsForItemsWithoutStages() {
        val importedPackage = fakeImportedPackage()
        val packageWithItems =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        items =
                            listOf(
                                TrackerItem(
                                    "toggle",
                                    "Toggle",
                                    setOf("toggle"),
                                    null,
                                    TrackerItemKind.Toggle,
                                    null,
                                    false,
                                ),
                                TrackerItem(
                                    "static",
                                    "Static",
                                    setOf("static"),
                                    null,
                                    TrackerItemKind.Static,
                                    null,
                                    true,
                                ),
                                TrackerItem(
                                    "ammo",
                                    "Ammo",
                                    setOf("ammo"),
                                    null,
                                    TrackerItemKind.Consumable,
                                    9,
                                    true,
                                ),
                            ),
                        itemLayoutRows = listOf(listOf("toggle", "static", "ammo")),
                    )
            )

        val items =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = packageWithItems,
                        luaItemStates =
                            mapOf(
                                "toggle" to LuaItemState(true, 0, 0),
                                "static" to LuaItemState(true, 0, 0),
                                "ammo" to LuaItemState(true, 0, 3),
                            ),
                    )
                )
                .contentState
                .itemRows
                .single()

        assertEquals(listOf("Toggle", "Static", "Ammo"), items.map { it.label })
        assertTrue(items.all { it.isActive })
        assertEquals(3, items.last().quantity)
        assertTrue(items.first().canToggleActiveState)
        assertFalse(items[1].canToggleActiveState)
        assertFalse(items.last().canToggleActiveState)
    }

    @Test
    fun preservesPackDeclaredItemGroupsAndSizingRegardlessOfPackUid() {
        val importedPackage = fakeImportedPackage()
        val packageWithLayout =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        pack = importedPackage.loadedPackage.pack.copy(uid = "celeste_poptracker"),
                        itemLayoutGroups =
                            listOf(
                                TrackerItemLayoutGroup(
                                    title = "Abilities",
                                    rows = listOf(listOf("laurels")),
                                    itemSize = 4,
                                )
                            ),
                    )
            )

        val groups =
            reducer
                .reduce(TrackerDomainState(loadedPackage = packageWithLayout))
                .contentState
                .itemGroups

        assertEquals(listOf("Abilities".asUiText()), groups.map { it.title })
        assertEquals(listOf("laurels"), groups.single().rows.single().map { it.id })
        assertEquals(4, groups.single().itemSize)
    }
}
