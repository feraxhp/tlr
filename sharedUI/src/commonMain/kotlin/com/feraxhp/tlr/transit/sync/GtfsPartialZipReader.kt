package com.feraxhp.tlr.transit.sync


const val DEFAULT_PARTIAL_ZIP_MAX_BYTES: Long = 512L * 1024L

/**
 * Lightweight entries extracted from the head of TransMilenio's official `GTFS.zip` via
 * sequential ZIP streaming before aborting the connection (typically ~13 KB compressed).
 */
data class GtfsPartialZipEntries(
    val routesTxt: String,
    val calendarDatesTxt: String?,
    val bytesRead: Long,
)

/**
 * Abstraction for streaming only the tiny header entries (`calendar_dates.txt` + `routes.txt`)
 * from a remote GTFS ZIP archive with a strict wire-byte ceiling.
 */
fun interface GtfsPartialZipFetcher {
    suspend fun fetchPartialEntries(
        zipUrl: String,
        maxBytes: Long,
    ): GtfsPartialZipEntries
}

/**
 * Platform implementation that opens a streaming HTTP GET to [zipUrl], extracts `calendar_dates.txt`
 * and `routes.txt` via sequential ZIP decompression, and closes the underlying TCP socket immediately
 * without downloading the remaining ~115 MB (`stop_times.txt`, `shapes.txt`, etc.).
 */
expect suspend fun fetchGtfsPartialZipEntries(
    zipUrl: String,
    maxBytes: Long = DEFAULT_PARTIAL_ZIP_MAX_BYTES,
): GtfsPartialZipEntries
