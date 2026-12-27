package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.pack_protection_acknowledge
import waystone.shared.generated.resources.pack_protection_body
import waystone.shared.generated.resources.pack_protection_title

class PackProtectionPresentationTest {
    @Test
    fun protectionMapsToLocalizedWarningAndAcknowledgementAction() {
        val reducer = TrackerReducer()
        assertNull(reducer.reduce(TrackerDomainState()).packProtectionPrompt)
        val prompt =
            assertNotNull(
                reducer
                    .reduce(
                        TrackerDomainState(
                            packProtection = PackProtectionFailure("id", "name", null, "limit")
                        )
                    )
                    .packProtectionPrompt
            )
        assertEquals(Res.string.pack_protection_title.asUiText(), prompt.title)
        assertEquals(Res.string.pack_protection_body.asUiText(), prompt.body)
        assertEquals(Res.string.pack_protection_acknowledge, prompt.confirmLabel)
        assertEquals(
            TrackerAction.AcknowledgePackProtection,
            TrackerActionMapper().map(TrackerViewEvent.PackProtectionAcknowledged),
        )
    }
}
