package dev.nattle.waystone.feature.packageimport.domain

import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.mvi.FlowInteractor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PackageImportInteractor(private val repository: PackageImportRepository) :
    FlowInteractor<AppFileRef, PackageImportResult> {
    override fun interact(upstream: Flow<AppFileRef>): Flow<PackageImportResult> =
        upstream.map(repository::importPackage)
}
