package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class TrackerItemImageProjectionTest : TrackerCombinerTestFixture() {
    @Test
    fun updatesGridAndHostedImagesAndRemovesEvictedBytesWithoutChangingChecks() {
        val oldBytes = byteArrayOf(1)
        val newBytes = byteArrayOf(2)
        val overlayBytes = byteArrayOf(3)
        val imported = fakeImportedPackage().copy(itemImageAssets = mapOf("old.png" to oldBytes))
        val before = TrackerDomainState(loadedPackage = imported)
        val after =
            before.copy(
                loadedPackage =
                    imported.copy(
                        itemImageAssets =
                            mapOf("new.png" to newBytes, "overlay.png" to overlayBytes)
                    )
            )
        fun item(path: String, bytes: ByteArray?) =
            TrackerItemViewState(
                "item",
                "Item",
                "status".asUiText(),
                path,
                bytes,
                false,
                true,
                imageModifiers = "overlay|overlay.png",
            )
        val oldItem = item("old.png", oldBytes)
        val newItem = item("new.png", null)
        val marker =
            TrackerMarkerViewState(
                "marker",
                "Marker",
                0,
                0,
                TrackerCheckStateViewState.Available,
                hostedItemGroups =
                    listOf(TrackerMarkerHostedItemGroupViewState("Hosted", listOf(newItem))),
            )
        val view =
            TrackerViewState(
                contentState =
                    TrackerContentViewState(
                        itemRows = listOf(listOf(oldItem)),
                        itemGroups =
                            listOf(
                                TrackerItemGroupViewState(
                                    null,
                                    emptyList(),
                                    grid =
                                        TrackerItemGridViewState(
                                            20,
                                            20,
                                            listOf(
                                                TrackerItemGridCellViewState(
                                                    0,
                                                    0,
                                                    20,
                                                    20,
                                                    null,
                                                    newItem,
                                                )
                                            ),
                                        ),
                                )
                            ),
                        markers = listOf(marker),
                    )
            )
        val result =
            TrackerReducer().reduceNext(TrackerReduction(before, view), after).view.contentState
        assertNull(result.itemRows.single().single().imageBytes)
        assertSame(newBytes, result.itemGroups.single().grid!!.cells.single().item!!.imageBytes)
        val hosted = result.markers.single().hostedItemGroups.single().items.single()
        assertSame(newBytes, hosted.imageBytes)
        assertSame(overlayBytes, hosted.overlayImageAssets["overlay.png"])
        assertSame(view.contentState.checks, result.checks)
        assertEquals(newItem.status, hosted.status)
    }

    @Test
    fun failedReductionCannotBeReusedForTheNextImageUpdate() {
        val reducer = TrackerReducer()
        val state =
            TrackerDomainState(
                started = true,
                workspaceGeneration = 3,
                setupPackageLoadCount = 2,
                loadedPackage = fakeImportedPackage(),
            )
        val failed = reducer.failedReduction(state, "projection failed")
        assertEquals(state.workspaceGeneration, failed.view.workspaceGeneration)
        assertEquals(state.started, failed.view.isReady)
        assertEquals(state.setupPackageLoadCount, failed.view.importState.setupPackageLoadCount)
        assertNull(failed.domain)
        val updated =
            state.copy(
                loadedPackage =
                    state.loadedPackage!!.copy(
                        itemImageAssets = mapOf("images/dash.png" to byteArrayOf(1))
                    )
            )

        val next = reducer.reduceNext(failed, updated)
        assertEquals(reducer.reduce(updated), next.view)
        assertSame(updated, next.domain)
    }

    @Test
    fun fallsBackForProgressWorkspaceAndPackageChanges() {
        val before = TrackerDomainState(loadedPackage = fakeImportedPackage())
        val view = TrackerReducer().reduce(before)
        val images =
            before.copy(
                loadedPackage =
                    before.loadedPackage!!.copy(
                        itemImageAssets = mapOf("images/dash.png" to byteArrayOf(1))
                    )
            )
        assertEquals(TrackerReducer().reduce(images), reduceItemImageAssets(before, images, view))
        assertNull(
            reduceItemImageAssets(
                before,
                images.copy(receivedItemCounts = mapOf("dash" to 1)),
                view,
            )
        )
        assertNull(reduceItemImageAssets(before, images.copy(workspaceGeneration = 1), view))
        assertNull(
            reduceItemImageAssets(
                before,
                images.copy(
                    loadedPackage = images.loadedPackage!!.copy(selectedVariantUid = "other")
                ),
                view,
            )
        )
    }
}
