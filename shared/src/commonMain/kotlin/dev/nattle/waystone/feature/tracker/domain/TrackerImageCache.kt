package dev.nattle.waystone.feature.tracker.domain

internal fun TrackerDomainState.withMapImage(
    path: String,
    bytes: ByteArray,
): TrackerDomainState {
    val currentPackage = loadedPackage ?: return this
    if (currentPackage.mapImageAssets[path] === bytes) return copy(visibleError = null)
    val recentAssets = LinkedHashMap(currentPackage.mapImageAssets)
    recentAssets.remove(path)
    recentAssets[path] = bytes
    recentAssets.trimToByteLimit(MAP_IMAGE_CACHE_BYTES)
    return copy(
        loadedPackage = currentPackage.copy(mapImageAssets = recentAssets),
        visibleError = null,
    )
}

internal fun TrackerDomainState.withItemImage(
    path: String,
    bytes: ByteArray,
): TrackerDomainState {
    val currentPackage = loadedPackage ?: return this
    if (currentPackage.itemImageAssets[path] === bytes) return this
    val recentAssets = LinkedHashMap(currentPackage.itemImageAssets)
    recentAssets.remove(path)
    recentAssets[path] = bytes
    recentAssets.trimToByteLimit(ITEM_IMAGE_CACHE_BYTES)
    return copy(loadedPackage = currentPackage.copy(itemImageAssets = recentAssets))
}

internal fun TrackerDomainState.withMapOverlayImage(
    path: String,
    bytes: ByteArray,
): TrackerDomainState {
    val currentPackage = loadedPackage ?: return this
    if (currentPackage.mapOverlayImageAssets[path] === bytes) return this
    val recentAssets = LinkedHashMap(currentPackage.mapOverlayImageAssets)
    recentAssets.remove(path)
    recentAssets[path] = bytes
    recentAssets.trimToByteLimit(MAP_OVERLAY_IMAGE_CACHE_BYTES)
    return copy(
        loadedPackage = currentPackage.copy(mapOverlayImageAssets = recentAssets),
        visibleError = null,
    )
}

internal fun TrackerDomainState.withItemImages(assets: Map<String, ByteArray>): TrackerDomainState {
    val currentPackage = loadedPackage ?: return this
    val newAssets = assets.filterKeys { it !in currentPackage.itemImageAssets }
    if (newAssets.isEmpty()) return this
    val recentAssets = LinkedHashMap(currentPackage.itemImageAssets)
    recentAssets.putAll(newAssets)
    recentAssets.trimToByteLimit(ITEM_IMAGE_CACHE_BYTES)
    return copy(loadedPackage = currentPackage.copy(itemImageAssets = recentAssets))
}

internal fun LinkedHashMap<String, ByteArray>.trimToByteLimit(maxBytes: Long) {
    var usedBytes = values.sumOf { it.size.toLong() }
    while (usedBytes > maxBytes && size > 1) {
        val oldestPath = keys.first()
        usedBytes -= remove(oldestPath)?.size?.toLong() ?: 0L
    }
}

private const val MAP_IMAGE_CACHE_BYTES = 16L * 1024L * 1024L

private const val MAP_OVERLAY_IMAGE_CACHE_BYTES = 8L * 1024L * 1024L

private const val ITEM_IMAGE_CACHE_BYTES = 32L * 1024L * 1024L
