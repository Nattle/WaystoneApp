package dev.nattle.waystone.feature.tracker.ui

import platform.Foundation.NSString
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.precomposedStringWithCanonicalMapping

@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun decomposeCatalogText(text: String): String =
    (text as NSString).decomposedStringWithCanonicalMapping

@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun composeCatalogText(text: String): String =
    (text as NSString).precomposedStringWithCanonicalMapping
