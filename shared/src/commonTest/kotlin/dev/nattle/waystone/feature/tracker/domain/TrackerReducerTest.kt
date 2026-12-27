package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.PackUpdate
import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.app_name
import waystone.shared.generated.resources.connection_status_disconnected
import waystone.shared.generated.resources.content_body_format
import waystone.shared.generated.resources.content_loading_package
import waystone.shared.generated.resources.package_import_action_loading
import waystone.shared.generated.resources.package_import_imported
import waystone.shared.generated.resources.package_import_none
import waystone.shared.generated.resources.package_import_restoring
import waystone.shared.generated.resources.package_update_apply
import waystone.shared.generated.resources.update_prompt_available_body_downloaded

class TrackerReducerTest : TrackerReducerTestFixture() {
    @Test
    fun reducesIdleState() {
        val viewState = reducer.reduce(TrackerDomainState())

        assertFalse(viewState.isReady)
        assertEquals(Res.string.package_import_none.asUiText(), viewState.importState.body)
        assertEquals(
            Res.string.connection_status_disconnected.asUiText(),
            viewState.connectionState.body,
        )
        assertFalse(viewState.connectionState.isActionEnabled)
    }

    @Test
    fun reducesReadyState() {
        val viewState = reducer.reduce(TrackerDomainState(started = true))

        assertTrue(viewState.isReady)
        assertEquals(Res.string.app_name.asUiText(), viewState.title)
    }

    @Test
    fun describesDownloadedUpdateAsReadyToApply() {
        val update =
            PackUpdate(
                packageUid = "tunic",
                packName = "Tunic",
                currentVersion = "2.2.2",
                availableVersion = "2.2.3",
                downloadUrl = "https://example.com/tunic.zip",
                sha256 = "a".repeat(64),
                isDownloaded = true,
            )

        val prompt =
            reducer
                .reduce(
                    TrackerDomainState(
                        packageUpdatePrompt = PackageUpdatePrompt.UpdateAvailable(update)
                    )
                )
                .packageUpdatePrompt!!

        assertEquals(Res.string.package_update_apply, prompt.confirmLabel)
        assertEquals(
            Res.string.update_prompt_available_body_downloaded.asUiText("Tunic", "2.2.2", "2.2.3"),
            prompt.body,
        )
    }

    @Test
    fun reducesErrorState() {
        val viewState = reducer.reduce(TrackerDomainState(visibleError = "Startup failed"))

        assertEquals("Startup failed".asUiText(), viewState.visibleError)
    }

    @Test
    fun reducesImportedPackageState() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    importedPackageName = "TunicTracker.zip",
                    loadedPackage = fakeImportedPackage(),
                    selectedMapName = "overworld",
                    mapBackStack = listOf("frogs_domain"),
                )
            )

        assertEquals(
            Res.string.package_import_imported.asUiText("Tunic"),
            viewState.importState.body,
        )
        assertEquals("Tunic", viewState.importState.importedPackageName)
        assertTrue(viewState.connectionState.isActionEnabled)
        assertEquals(
            Res.string.content_body_format.asUiText("Overworld", 1, 0),
            viewState.contentState.body,
        )
        assertEquals("overworld", viewState.contentState.selectedMapName)
        assertTrue(viewState.contentState.canNavigateBack)
        assertEquals("maps/overworld.png", viewState.contentState.mapImage?.path)
        assertEquals(3, viewState.contentState.mapImage?.bytes?.size)
        assertEquals(1, viewState.contentState.markers.size)
        assertEquals(
            TrackerCheckStateViewState.Available,
            viewState.contentState.markers.single().state,
        )
    }

    @Test
    fun prefersManifestIdentityOverOpaqueDocumentName() {
        val importedPackage = fakeImportedPackage()
        val identifiedPackage =
            importedPackage.copy(
                file = importedPackage.file.copy(displayName = "msf:18"),
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        pack =
                            importedPackage.loadedPackage.pack.copy(
                                name = "Tunic Randomizer - Item & Map Tracker",
                                packageVersion = "2.1.5",
                            )
                    ),
            )

        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    importedPackageName = "msf:18",
                    loadedPackage = identifiedPackage,
                )
            )

        assertEquals(
            Res.string.package_import_imported.asUiText(
                "Tunic Randomizer - Item & Map Tracker · v2.1.5"
            ),
            viewState.importState.body,
        )
        assertEquals(
            "Tunic Randomizer - Item & Map Tracker · v2.1.5",
            viewState.importState.importedPackageName,
        )
    }

    @Test
    fun reducesSavedPackageLoadingState() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    packageLoad = TrackerPackageLoad(displayName = "TunicTracker.zip")
                )
            )

        assertEquals(
            Res.string.package_import_restoring.asUiText("TunicTracker.zip"),
            viewState.importState.body,
        )
        assertEquals(
            Res.string.package_import_action_loading.asUiText(),
            viewState.importState.actionLabel,
        )
        assertTrue(viewState.importState.isLoading)
        assertFalse(viewState.importState.isActionEnabled)
        assertEquals(Res.string.content_loading_package.asUiText(), viewState.contentState.body)
    }
}
