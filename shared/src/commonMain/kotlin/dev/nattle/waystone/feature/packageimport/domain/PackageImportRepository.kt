package dev.nattle.waystone.feature.packageimport.domain

import dev.nattle.waystone.core.files.AppFileRef

interface PackageImportRepository {
    suspend fun importPackage(source: AppFileRef): PackageImportResult
}
