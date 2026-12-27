package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.package_network_error_archive_download
import waystone.shared.generated.resources.package_network_error_network_https
import waystone.shared.generated.resources.package_network_error_network_limit
import waystone.shared.generated.resources.package_network_error_redirect_https
import waystone.shared.generated.resources.package_network_error_redirect_trust
import waystone.shared.generated.resources.package_network_error_update_checksum
import waystone.shared.generated.resources.package_network_error_update_download_https
import waystone.shared.generated.resources.package_network_error_update_source_https

class PackageNetworkErrorPresentationTest {
    @Test
    fun updateDialogAndBannerLocalizeHttpErrorsWithoutChangingDiagnosticArguments() {
        val message = "Could not download tracker\n世界.zip (502)"
        val expected =
            Res.string.package_network_error_archive_download.asUiText("tracker\n世界.zip", "502")
        val retry = PackageUpdateInteractor.Request.Check(fakeImportedPackage().loadedPackage.pack)
        val prompt = PackageUpdatePrompt.Failed(message, retry)
        val state = TrackerDomainState(visibleError = message, packageUpdatePrompt = prompt)

        val view = TrackerReducer().reduce(state)

        assertEquals(expected, view.visibleError)
        assertEquals(expected, view.packageUpdatePrompt?.body)
        assertEquals(prompt, state.packageUpdatePrompt)
        assertEquals(message, state.visibleError)
    }

    @Test
    fun transportAndIntegrityFailuresHaveLocalizedPresentation() {
        assertEquals(
            Res.string.package_network_error_redirect_trust.asUiText(),
            "Redirect target is not a trusted tracker update host".toTrackerErrorUiText(),
        )
        assertEquals(
            Res.string.package_network_error_update_checksum.asUiText(),
            "Tracker update checksum did not match".toTrackerErrorUiText(),
        )
        assertEquals(
            Res.string.package_network_error_network_limit.asUiText("128"),
            "Network response exceeded 128 MiB".toTrackerErrorUiText(),
        )
    }

    @Test
    fun httpsDiagnosticsTranslateTheRequestLabelAlongWithTheSentence() {
        assertEquals(
            Res.string.package_network_error_network_https.asUiText(),
            "Network request must use a valid HTTPS URL".toTrackerErrorUiText(),
        )
        assertEquals(
            Res.string.package_network_error_redirect_https.asUiText(),
            "Redirect target must use a valid HTTPS URL".toTrackerErrorUiText(),
        )
        assertEquals(
            Res.string.package_network_error_update_source_https.asUiText(),
            "Tracker update source must use a valid HTTPS URL".toTrackerErrorUiText(),
        )
        assertEquals(
            Res.string.package_network_error_update_download_https.asUiText(),
            "Tracker update download must use a valid HTTPS URL".toTrackerErrorUiText(),
        )
    }

    @Test
    fun opaqueUpdateErrorsRemainUnchangedInTheDialogAndBanner() {
        val message = "Host-owned diagnostic\nδ: 17"
        val retry = PackageUpdateInteractor.Request.Check(fakeImportedPackage().loadedPackage.pack)
        val view =
            TrackerReducer()
                .reduce(
                    TrackerDomainState(
                        visibleError = message,
                        packageUpdatePrompt = PackageUpdatePrompt.Failed(message, retry),
                    )
                )

        assertEquals(message.asUiText(), view.visibleError)
        assertEquals(message.asUiText(), view.packageUpdatePrompt?.body)
    }
}
