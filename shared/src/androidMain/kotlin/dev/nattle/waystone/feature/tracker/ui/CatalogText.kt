package dev.nattle.waystone.feature.tracker.ui

import java.text.Normalizer

internal actual fun decomposeCatalogText(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)

internal actual fun composeCatalogText(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFC)
