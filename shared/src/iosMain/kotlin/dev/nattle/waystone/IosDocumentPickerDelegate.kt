package dev.nattle.waystone

import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.darwin.NSObject

internal class ZipDocumentPickerDelegate(
    private val onSelected: (NSURL) -> Unit,
    private val onCancelled: () -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    private var completed = false

    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        completeWith(didPickDocumentsAtURLs.firstOrNull() as? NSURL)
    }

    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentAtURL: NSURL,
    ) {
        completeWith(didPickDocumentAtURL)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        if (completed) return
        completed = true
        onCancelled()
    }

    private fun completeWith(url: NSURL?) {
        if (completed) return
        completed = true
        if (url == null) onCancelled() else onSelected(url)
    }
}
