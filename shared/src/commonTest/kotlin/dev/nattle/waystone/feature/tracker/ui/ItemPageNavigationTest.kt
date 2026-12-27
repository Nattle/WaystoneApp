package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemTab
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGroupViewState
import kotlin.test.Test
import kotlin.test.assertEquals

class ItemPageNavigationTest {
    private fun branch(group: String, id: String, title: String = id) =
        TrackerItemTab(
            groupId = group,
            groupTitle = null,
            id = id,
            title = title,
            index = 0,
        )

    private fun page(vararg tabs: TrackerItemTab) =
        TrackerItemGroupViewState(
            title = null,
            rows = emptyList(),
            tabPath = tabs.toList(),
        )

    private val groups =
        listOf(
            page(),
            page(
                branch("chapter", "a"),
                branch("room-a", "start"),
                branch("pages-a-start", "a1", "Page 1"),
            ),
            page(
                branch("chapter", "a"),
                branch("room-a", "start"),
                branch("pages-a-start", "a2", "Page 1"),
            ),
            page(branch("chapter", "a"), branch("room-a", "end")),
            page(branch("chapter", "b"), branch("room-b", "end")),
        )

    @Test
    fun showsOnlyTheSelectedAncestorBranchAndKeepsPrimaryInventory() {
        val entries = itemPageEntries(groups, emptyMap())
        assertEquals(
            listOf(0, 1),
            entries.filterIsInstance<ItemPageEntry.Content>().map { it.index },
        )
        assertEquals(
            listOf("a", "start", "a1"),
            entries.filterIsInstance<ItemPageEntry.Selector>().map { it.selectedId },
        )
        val changed =
            itemPageEntries(
                groups,
                mapOf("chapter" to "b", "room-a" to "start", "pages-a-start" to "a2"),
            )
        assertEquals(
            listOf(0, 4),
            changed.filterIsInstance<ItemPageEntry.Content>().map { it.index },
        )
        assertEquals(
            listOf("chapter", "room-b"),
            changed.filterIsInstance<ItemPageEntry.Selector>().map { it.choices.first().groupId },
        )
    }

    @Test
    fun duplicateTitlesUseDistinctIdsAndStaleSelectionsFallBack() {
        val entries = itemPageEntries(groups, mapOf("pages-a-start" to "a2"))
        assertEquals(
            listOf(0, 2),
            entries.filterIsInstance<ItemPageEntry.Content>().map { it.index },
        )
        assertEquals(
            listOf(0, 1),
            itemPageEntries(groups, mapOf("chapter" to "removed", "room-a" to "removed"))
                .filterIsInstance<ItemPageEntry.Content>()
                .map { it.index },
        )
    }
}
