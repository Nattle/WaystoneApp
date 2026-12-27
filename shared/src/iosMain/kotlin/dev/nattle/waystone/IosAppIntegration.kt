package dev.nattle.waystone

import platform.Foundation.NSBundle
import platform.Foundation.NSLog
import platform.Foundation.NSURL
import platform.UIKit.UIApplication

internal fun iosAppVersion(): String {
    val bundle = NSBundle.mainBundle
    val version = bundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String
    val build = bundle.objectForInfoDictionaryKey("CFBundleVersion") as? String
    return when {
        !version.isNullOrBlank() && !build.isNullOrBlank() -> "Version $version (build $build)"
        !version.isNullOrBlank() -> "Version $version"
        else -> ""
    }
}

internal fun openExternalUrl(value: String) {
    val url = NSURL.URLWithString(value)
    if (url == null) {
        NSLog("Waystone: refused invalid external URL")
        return
    }
    NSLog("Waystone: opening external URL $value")
    UIApplication.sharedApplication.openURL(
        url,
        options = emptyMap<Any?, Any>(),
        completionHandler = null,
    )
}
