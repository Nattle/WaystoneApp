package dev.nattle.waystone

import kotlin.test.Test
import kotlin.test.assertEquals
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerMode
import platform.UIKit.UIDocumentPickerViewController

class IosDocumentPickerTest {
    @Test
    fun firstSelectionCompletesOnceAcrossBothDelegateCallbacksAndCancellation() {
        val selected = mutableListOf<String?>()
        var cancelled = 0
        val delegate = ZipDocumentPickerDelegate({ selected += it.path }, { cancelled++ })
        val picker = picker()
        delegate.documentPicker(
            picker,
            didPickDocumentsAtURLs =
                listOf(NSURL.fileURLWithPath("/first.zip"), NSURL.fileURLWithPath("/second.zip")),
        )
        delegate.documentPicker(picker, didPickDocumentAtURL = NSURL.fileURLWithPath("/third.zip"))
        delegate.documentPickerWasCancelled(picker)
        assertEquals(listOf<String?>("/first.zip"), selected)
        assertEquals(0, cancelled)
    }

    @Test
    fun emptySelectionCancelsOnceAndIgnoresLaterSelections() {
        var selected = 0
        var cancelled = 0
        val delegate = ZipDocumentPickerDelegate({ selected++ }, { cancelled++ })
        val picker = picker()
        delegate.documentPicker(picker, didPickDocumentsAtURLs = emptyList<NSURL>())
        delegate.documentPickerWasCancelled(picker)
        delegate.documentPicker(picker, didPickDocumentAtURL = NSURL.fileURLWithPath("/later.zip"))
        assertEquals(0, selected)
        assertEquals(1, cancelled)
    }

    private fun picker() =
        UIDocumentPickerViewController(
            documentTypes = listOf("public.zip-archive"),
            inMode = UIDocumentPickerMode.UIDocumentPickerModeOpen,
        )
}
