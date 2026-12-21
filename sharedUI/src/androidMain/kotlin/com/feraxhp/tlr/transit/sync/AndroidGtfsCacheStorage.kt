package com.feraxhp.tlr.transit.sync

import android.content.Context

import co.touchlab.kermit.Logger

import java.io.File


/**
 * Atomic file-backed [GtfsCacheStorage] persisted under the app's private `filesDir/gtfs_cache`
 * directory so Android never evicts active transit route snapshots under low-disk pressure.
 */
class AndroidGtfsCacheStorage(context: Context) : GtfsCacheStorage {
    private val cacheDir  = File(context.applicationContext.filesDir, CACHE_DIR_NAME)
    private val indexFile = File(cacheDir, INDEX_FILE_NAME)
    private val metaFile  = File(cacheDir, META_FILE_NAME)
    private val patchFile = File(cacheDir, PATCH_FILE_NAME)

    override fun readCachedIndexJson(): String? = readSafely(indexFile)

    override fun writeCachedIndexJson(rawJson: String) {
        writeAtomically(indexFile, rawJson)
    }

    override fun readCachedMetaJson(): String? = readSafely(metaFile)

    override fun writeCachedMetaJson(rawJson: String) {
        writeAtomically(metaFile, rawJson)
    }

    override fun readCachedPatchJson(): String? = readSafely(patchFile)

    override fun writeCachedPatchJson(rawJson: String) {
        writeAtomically(patchFile, rawJson)
    }

    override fun hasCachedData(): Boolean =
        (indexFile.exists() && indexFile.isFile) || (patchFile.exists() && patchFile.isFile)

    override fun clearAll() {
        runCatching {
            indexFile.delete()
            metaFile.delete()
            patchFile.delete()
        }.onFailure { err ->
            Logger.withTag(TAG).w(err) { "Failed to clear GTFS cache files" }
        }
    }

    private fun readSafely(file: File): String? {
        if (!file.exists() || !file.isFile) return null
        return runCatching { file.readText(Charsets.UTF_8) }
            .onFailure { err ->
                Logger.withTag(TAG).w(err) { "Failed to read cached file ${file.name}" }
            }
            .getOrNull()
    }

    private fun writeAtomically(target: File, content: String) {
        runCatching {
            if (!cacheDir.exists()) {
                cacheDir.mkdirs()
            }
            val tmpFile = File(cacheDir, "${target.name}.tmp")
            tmpFile.writeText(content, Charsets.UTF_8)
            if (!tmpFile.renameTo(target)) {
                tmpFile.copyTo(target, overwrite = true)
                tmpFile.delete()
            }
        }.onFailure { err ->
            Logger.withTag(TAG).w(err) { "Failed to persist cached file ${target.name}" }
        }
    }

    companion object {
        private const val TAG             = "AndroidGtfsCacheStorage"
        private const val CACHE_DIR_NAME  = "gtfs_cache"
        private const val INDEX_FILE_NAME = "transit_gtfs_index_cache.json"
        private const val META_FILE_NAME  = "transit_gtfs_meta_cache.json"
        private const val PATCH_FILE_NAME = "transit_gtfs_patch_cache.json"
    }
}
