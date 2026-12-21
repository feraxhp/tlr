package com.feraxhp.tlr.transit.sync


/**
 * Persists downloaded GTFS full-index JSON snapshots, published metadata, and lightweight
 * partial route-ID patches locally so cold starts load immediately without waiting on network.
 */
interface GtfsCacheStorage {
    fun readCachedIndexJson(): String?
    fun writeCachedIndexJson(rawJson: String)
    fun readCachedMetaJson(): String?
    fun writeCachedMetaJson(rawJson: String)
    fun readCachedPatchJson(): String?
    fun writeCachedPatchJson(rawJson: String)
    fun hasCachedData(): Boolean
    fun clearAll()
}

/**
 * In-memory [GtfsCacheStorage] implementation used as a safe default in unit tests and previews.
 */
class InMemoryGtfsCacheStorage : GtfsCacheStorage {
    private var indexJson: String? = null
    private var metaJson: String?  = null
    private var patchJson: String? = null

    override fun readCachedIndexJson(): String? = indexJson

    override fun writeCachedIndexJson(rawJson: String) {
        indexJson = rawJson
    }

    override fun readCachedMetaJson(): String? = metaJson

    override fun writeCachedMetaJson(rawJson: String) {
        metaJson = rawJson
    }

    override fun readCachedPatchJson(): String? = patchJson

    override fun writeCachedPatchJson(rawJson: String) {
        patchJson = rawJson
    }

    override fun hasCachedData(): Boolean = (indexJson != null) || (patchJson != null)

    override fun clearAll() {
        indexJson = null
        metaJson  = null
        patchJson = null
    }
}
