package com.feraxhp.tlr.transit.sync


/**
 * Persists downloaded GTFS full-index JSON snapshots and lightweight partial route-ID patches
 * locally so cold starts load immediately without waiting on network requests.
 */
interface GtfsCacheStorage {
    fun readCachedIndexJson(): String?
    fun writeCachedIndexJson(rawJson: String)
    fun readCachedPatchJson(): String?
    fun writeCachedPatchJson(rawJson: String)
    fun clearAll()
}

/**
 * In-memory [GtfsCacheStorage] implementation used as a safe default in unit tests and previews.
 */
class InMemoryGtfsCacheStorage : GtfsCacheStorage {
    private var indexJson: String? = null
    private var patchJson: String? = null

    override fun readCachedIndexJson(): String? = indexJson

    override fun writeCachedIndexJson(rawJson: String) {
        indexJson = rawJson
    }

    override fun readCachedPatchJson(): String? = patchJson

    override fun writeCachedPatchJson(rawJson: String) {
        patchJson = rawJson
    }

    override fun clearAll() {
        indexJson = null
        patchJson = null
    }
}
