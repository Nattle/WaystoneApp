package dev.nattle.waystone

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerAcceptanceReceipt
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionController
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionIdentity
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionSnapshot
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonObject
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults

class IosTrackerSessionControllerTest {
    @Test
    fun activationMigratesLegacyProgressAndPersistsBatchesWithoutTransientMarkerSelection() =
        withIosPackageFixture { loader, file ->
            val suite = "waystone.controller-test.${NSUUID.UUID().UUIDString}"
            val defaults = NSUserDefaults(suiteName = suite)
            val store = IosTrackerSessionStore(defaults)
            val imported = loader.restorePackage(file, "standard").getOrThrow()
            try {
                var notifications = 0
                val controller =
                    TrackerSessionController(
                        store,
                        loadedPackage = { loader.currentLoadedPackage },
                        catalogSource = { loader.currentCatalogSource },
                        onSavedSessionsChanged = { notifications++ },
                    )
                controller.handle(TrackerViewEvent.ServerChanged("example.test"))
                controller.handle(TrackerViewEvent.PortChanged("38281"))
                controller.handle(TrackerViewEvent.SlotChanged("Slot"))
                controller.handle(TrackerViewEvent.PackageImportCompleted(imported))
                assertNull(controller.handle(TrackerViewEvent.ConnectClicked))
                val savedId = assertNotNull(store.activeSavedSessionId())
                val legacyIdentity =
                    TrackerSessionIdentity(
                        "wss://example.test:38281",
                        "Boundary game",
                        "seed",
                        0,
                        1,
                    )
                val legacy =
                    TrackerSessionSnapshot(
                        selectedMapName = "old",
                        receivedItemCodes = setOf("previous"),
                    )
                store.saveSnapshot(legacyIdentity.storageKey(), legacy)
                val restored =
                    assertIs<TrackerViewEvent.SessionRestored>(
                        controller.handle(
                            TrackerViewEvent.ArchipelagoEventObserved(
                                ArchipelagoEvent.Connected(1, 0, "seed", JsonObject(emptyMap()))
                            )
                        )
                    )
                assertEquals(legacy, restored.snapshot)
                val key = legacyIdentity.copy(savedSessionId = savedId).storageKey()
                assertEquals(legacy, store.restoreSnapshot(key))
                assertEquals(2, notifications)
                val map = TrackerViewEvent.MapSelected("new")
                controller.handle(map)
                assertEquals("old", store.restoreSnapshot(key).selectedMapName)
                controller.handleAccepted(TrackerAcceptanceReceipt(1, 1, map))
                controller.handleAccepted(TrackerAcceptanceReceipt(1, 1, map))
                controller.handle(TrackerViewEvent.MarkerSelected("transient"))
                assertEquals("new", store.restoreSnapshot(key).selectedMapName)
                assertNull(store.restoreSnapshot(key).selectedMarkerId)
                val batch =
                    TrackerViewEvent.ArchipelagoEventsObserved(
                        listOf(
                            ArchipelagoEvent.ItemReceived(0, 1, "item", 1),
                            ArchipelagoEvent.LocationChecked(2, "check"),
                        )
                    )
                controller.handle(batch)
                assertEquals(emptySet(), store.restoreSnapshot(key).receivedItemIndexes)
                controller.handleAccepted(TrackerAcceptanceReceipt(2, 1, batch))
                assertEquals(setOf(0), store.restoreSnapshot(key).receivedItemIndexes)
                assertEquals(setOf("2", "check"), store.restoreSnapshot(key).checkedLocationKeys)
                controller.handle(TrackerViewEvent.ResetTrackerStateClicked)
                assertEquals(setOf(0), store.restoreSnapshot(key).receivedItemIndexes)
                controller.handleAccepted(
                    TrackerAcceptanceReceipt(3, 2, TrackerViewEvent.ResetTrackerStateClicked)
                )
                assertEquals(TrackerSessionSnapshot(), store.restoreSnapshot(key))
                assertNotNull(store.restorePackageRef())
                controller.handle(TrackerViewEvent.TrackerModeSelected(TrackerMode.TextClientOnly))
                assertNull(store.restorePackageRef())
            } finally {
                imported.luaSession?.close()
                defaults.removePersistentDomainForName(suite)
            }
        }
}
