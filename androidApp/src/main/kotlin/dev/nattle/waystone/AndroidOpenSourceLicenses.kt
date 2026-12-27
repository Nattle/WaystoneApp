package dev.nattle.waystone

import android.content.Context
import dev.nattle.waystone.feature.licenses.domain.OssLicenseCatalog
import dev.nattle.waystone.feature.licenses.domain.OssLicenseGroup
import dev.nattle.waystone.feature.licenses.domain.packSanityLicenseGroup
import dev.nattle.waystone.feature.licenses.domain.universalTrackerLicenseGroups

/** Android-only bridge for the dependency metadata produced by the Google OSS licenses plugin. */
internal fun Context.openSourceLicenseGroups(): List<OssLicenseGroup> {
    val dependencyLicenses =
        OssLicenseCatalog.parse(
            metadata =
                resources.openRawResource(R.raw.third_party_license_metadata).bufferedReader().use {
                    it.readText()
                },
            licenseData =
                resources.openRawResource(R.raw.third_party_licenses).use { it.readBytes() },
        )
    return dependencyLicenses +
        packSanityLicenseGroup { name ->
            assets.open("packsanity/notices/$name").bufferedReader().use { it.readText() }
        } +
        universalTrackerLicenseGroups { name ->
            assets.open("modules/notices/$name").bufferedReader().use { it.readText() }
        }
}
