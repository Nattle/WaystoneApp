package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemTab
import dev.nattle.waystone.core.ui.UiText
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGroupViewState

internal sealed interface ItemPageEntry {
    data class Content(val index: Int, val group: TrackerItemGroupViewState) : ItemPageEntry

    data class Selector(
        val choices: List<TrackerItemTab>,
        val selectedId: String,
        val title: UiText?,
    ) : ItemPageEntry
}

internal fun itemPageEntries(
    groups: List<TrackerItemGroupViewState>,
    selections: Map<String, String>,
): List<ItemPageEntry> {
    fun path(group: TrackerItemGroupViewState): List<TrackerItemTab> =
        group.tabPath.ifEmpty {
            group.tabGroupId
                ?.let { id ->
                    listOf(
                        TrackerItemTab(
                            groupId = id,
                            groupTitle = null,
                            id = "$id/${group.tabTitle.orEmpty()}",
                            title = group.tabTitle,
                            index = 0,
                        )
                    )
                }
                .orEmpty()
        }
    val paths = groups.map(::path)
    fun visit(indices: List<Int>, depth: Int): List<ItemPageEntry> = buildList {
        val emitted = mutableSetOf<String>()
        indices.forEach { index ->
            val branch = paths[index].getOrNull(depth)
            if (branch == null) {
                add(ItemPageEntry.Content(index, groups[index]))
            } else if (emitted.add(branch.groupId)) {
                val siblings = indices.filter {
                    paths[it].getOrNull(depth)?.groupId == branch.groupId
                }
                val choices = siblings.map { paths[it][depth] }.distinctBy { it.id }
                val selected =
                    selections[branch.groupId]?.takeIf { id -> choices.any { it.id == id } }
                        ?: choices.first().id
                add(
                    ItemPageEntry.Selector(
                        choices,
                        selected,
                        branch.groupTitle?.asUiText() ?: groups[index].tabGroupTitle,
                    )
                )
                addAll(visit(siblings.filter { paths[it][depth].id == selected }, depth + 1))
            }
        }
    }
    return visit(groups.indices.toList(), 0)
}
