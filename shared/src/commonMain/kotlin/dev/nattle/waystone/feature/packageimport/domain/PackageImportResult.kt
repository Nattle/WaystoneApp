package dev.nattle.waystone.feature.packageimport.domain

import dev.nattle.waystone.core.files.AppFileRef

sealed interface PackageImportResult {
    data class Imported(val file: AppFileRef) : PackageImportResult

    data class Failed(val reason: PackageImportFailure) : PackageImportResult
}

enum class PackageImportFailure {
    InvalidArchive,
    UnsafeArchivePath,
    UnsupportedPlatform,
}
