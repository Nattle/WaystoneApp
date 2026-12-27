package dev.nattle.waystone.core.files

interface PlatformFileStore {
    suspend fun copyImportedPackage(source: AppFileRef): Result<AppFileRef>
}
