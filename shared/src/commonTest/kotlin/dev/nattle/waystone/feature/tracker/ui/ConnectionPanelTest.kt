package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ConnectionPanelTest {
    @Test
    fun portsAcceptOnlyAsciiDigitsIncludingAnEmptyEditingDraft() {
        listOf("", "38281", "0", "65535").forEach { assertTrue(isValidPortInput(it)) }
        listOf("host:38281", "38 281", "-1", "1.5", "１２３", "١٢٣").forEach {
            assertFalse(isValidPortInput(it))
        }
    }

    @Test
    fun clickingTheDefaultServerClearsTheField() {
        assertEquals(
            "",
            defaultTextForFocusChange(
                currentText = "archipelago.gg",
                defaultValue = "archipelago.gg",
                isFocused = true,
            ),
        )
    }

    @Test
    fun leavingAnEmptyServerFieldRestoresTheDefault() {
        assertEquals(
            "archipelago.gg",
            defaultTextForFocusChange(
                currentText = "",
                defaultValue = "archipelago.gg",
                isFocused = false,
            ),
        )
    }

    @Test
    fun pendingLocalEditKeepsDraftWhenOlderModelValueArrives() {
        val draft = TextFieldValue(text = "archipelago.gg", selection = TextRange(6))

        val reconciled =
            reconcileTextFieldValue(
                currentValue = draft,
                externalValue = "arch",
                hasPendingLocalEdit = true,
            )

        assertSame(draft, reconciled)
    }

    @Test
    fun fieldWithoutPendingEditAcceptsExternalValue() {
        val reconciled =
            reconcileTextFieldValue(
                currentValue = TextFieldValue("local draft"),
                externalValue = "restored value",
                hasPendingLocalEdit = false,
            )

        assertEquals("restored value", reconciled.text)
        assertEquals(TextRange("restored value".length), reconciled.selection)
    }

    @Test
    fun matchingExternalValuePreservesCursorSelection() {
        val draft = TextFieldValue(text = "Player1", selection = TextRange(3))

        val reconciled =
            reconcileTextFieldValue(
                currentValue = draft,
                externalValue = "Player1",
                hasPendingLocalEdit = false,
            )

        assertSame(draft, reconciled)
    }
}
