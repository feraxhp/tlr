package com.feraxhp.tlr.transit.sync

import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

import co.touchlab.kermit.Logger
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess

import com.feraxhp.tlr.transit.BogotaTransitCalendar
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.loadBundledTransitRouteIndex
import com.feraxhp.tlr.transit.parseTransitRouteIndexJson
import com.feraxhp.tlr.transit.remote.createTransitHttpClient


const val GTFS_PAGES_META_URL        = "https://feraxhp.github.io/tlr/meta.json"
const val GTFS_PAGES_INDEX_URL       = "https://feraxhp.github.io/tlr/transit_gtfs_index.json"
const val GTFS_UPSTREAM_MANIFEST_URL = "https://gtfs.transmilenio.gov.co/manifest.json"
const val GTFS_UPSTREAM_ZIP_URL      = "https://gtfs.transmilenio.gov.co/GTFS.zip"

private const val DEFAULT_MIN_VALID_FULL_ROUTES  = 500
private const val DEFAULT_MIN_VALID_PATCH_ROUTES = 100
private const val SYNC_THROTTLE_UP_TO_DATE_MS    = 6L * 60L * 60L * 1_000L
private const val SYNC_THROTTLE_STALE_RETRY_MS   = 30L * 60L * 1_000L

private val MANIFEST_DATE_REGEX = Regex("(\\d{4})-(\\d{2})-(\\d{2})")

private val syncJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

enum class GtfsIndexSource {
    BUNDLED,
    REMOTE_FULL,
    PARTIAL_PATCH,
}

sealed interface GtfsSyncStatus {
    data object Idle : GtfsSyncStatus
    data object Syncing : GtfsSyncStatus
    data class UpToDate(
        val version: String,
        val source: GtfsIndexSource,
    ) : GtfsSyncStatus
    data class OutdatedWarning(
        val activeVersion: String,
        val reason: String,
    ) : GtfsSyncStatus
}

@Serializable
data class GtfsPublishedMeta(
    val schemaVersion: Int = 1,
    val version: String = "",
    val gtfsLastModified: String = "",
    val generatedAt: String = "",
    val routeCount: Int = 0,
    val holidaysCount: Int = 0,
    val sizeBytes: Long = 0L,
)

data class GtfsUpstreamManifestInfo(
    val version: String,
    val lastModified: String,
)

data class GtfsLoadResult(
    val index: TransitRouteIndex,
    val source: GtfsIndexSource,
)

data class GtfsSyncOutcome(
    val index: TransitRouteIndex,
    val updated: Boolean,
    val status: GtfsSyncStatus,
)

interface GtfsRemoteClient {
    suspend fun fetchPublishedMeta(): GtfsPublishedMeta
    suspend fun fetchPublishedIndexJson(): String
    suspend fun fetchUpstreamManifest(): GtfsUpstreamManifestInfo
    suspend fun fetchPartialZipEntries(maxBytes: Long = DEFAULT_PARTIAL_ZIP_MAX_BYTES): GtfsPartialZipEntries
}

@Serializable
private data class UpstreamManifestDto(
    val files: List<UpstreamManifestFileDto> = emptyList(),
)

@Serializable
private data class UpstreamManifestFileDto(
    @SerialName("file_name") val fileName: String = "",
    @SerialName("last_modified") val lastModified: String = "",
)

/**
 * Default Ktor + partial-ZIP [GtfsRemoteClient] querying GitHub Pages first and falling back
 * to TransMilenio's official `manifest.json` + streaming head of `GTFS.zip`.
 */
class KtorGtfsRemoteClient(
    httpClientFactory: () -> HttpClient = ::createTransitHttpClient,
    private val partialZipFetcher: GtfsPartialZipFetcher = GtfsPartialZipFetcher { url, maxBytes ->
        fetchGtfsPartialZipEntries(zipUrl = url, maxBytes = maxBytes)
    },
    private val pagesMetaUrl: String = GTFS_PAGES_META_URL,
    private val pagesIndexUrl: String = GTFS_PAGES_INDEX_URL,
    private val upstreamManifestUrl: String = GTFS_UPSTREAM_MANIFEST_URL,
    private val upstreamZipUrl: String = GTFS_UPSTREAM_ZIP_URL,
) : GtfsRemoteClient {
    private val httpClientLazy = lazy(httpClientFactory)
    private val httpClient: HttpClient get() = httpClientLazy.value

    override suspend fun fetchPublishedMeta(): GtfsPublishedMeta {
        val response = httpClient.get(pagesMetaUrl)
        if (!response.status.isSuccess()) {
            error("GitHub Pages meta.json returned HTTP ${response.status.value}")
        }
        val meta = syncJson.decodeFromString<GtfsPublishedMeta>(response.bodyAsText())
        if (extractComparableVersionNumber(meta.version) == null) {
            error("Invalid version in published meta.json: '${meta.version}'")
        }
        return meta
    }

    override suspend fun fetchPublishedIndexJson(): String {
        val response = httpClient.get(pagesIndexUrl)
        if (!response.status.isSuccess()) {
            error("GitHub Pages transit_gtfs_index.json returned HTTP ${response.status.value}")
        }
        return response.bodyAsText()
    }

    override suspend fun fetchUpstreamManifest(): GtfsUpstreamManifestInfo {
        val response = httpClient.get(upstreamManifestUrl)
        if (!response.status.isSuccess()) {
            error("Upstream TransMilenio manifest.json returned HTTP ${response.status.value}")
        }
        val dto   = syncJson.decodeFromString<UpstreamManifestDto>(response.bodyAsText())
        val entry = dto.files.firstOrNull { it.fileName.equals("GTFS.zip", ignoreCase = true) }
            ?: error("GTFS.zip entry missing in upstream manifest.json")
        val dateMatch = MANIFEST_DATE_REGEX.find(entry.lastModified)
            ?: error("Could not parse date from GTFS last_modified='${entry.lastModified}'")
        val version = "${dateMatch.groupValues[1]}${dateMatch.groupValues[2]}${dateMatch.groupValues[3]}"
        return GtfsUpstreamManifestInfo(
            version = version,
            lastModified = entry.lastModified,
        )
    }

    override suspend fun fetchPartialZipEntries(maxBytes: Long): GtfsPartialZipEntries {
        return partialZipFetcher.fetchPartialEntries(
            zipUrl = upstreamZipUrl,
            maxBytes = maxBytes,
        )
    }
}

/**
 * Coordinates the 3-tier resilient GTFS route index synchronization:
 *
 * 1. **Tier 1 (GitHub Pages full snapshot):** Fetches lightweight `meta.json` (~300 B) and,
 *    when newer, downloads the prebuilt `transit_gtfs_index.json` (~400 KB gzipped) with full
 *    geometries, stops, schedules, and holidays.
 * 2. **Tier 2 (Direct ~13 KB partial ZIP fallback):** Triggered when Tier 1 is unreachable or
 *    stale relative to today's Bogotá date. Checks TransMilenio's `manifest.json` (~1 KB) and,
 *    if upstream published a newer `GTFS.zip`, streams only `calendar_dates.txt` + `routes.txt`
 *    (strictly capped at 512 KB, typically ~13 KB) and dynamically aliases rotated `route_id`s
 *    onto matching canonical routes.
 * 3. **Tier 3 (Outdated warning):** If both Tier 1 and Tier 2 fail, emits
 *    [GtfsSyncStatus.OutdatedWarning] so the map UI alerts the user that routes may be stale
 *    and offers a one-tap retry.
 */
@OptIn(ExperimentalTime::class)
class GtfsIndexSyncService(
    private val cacheStorage: GtfsCacheStorage = InMemoryGtfsCacheStorage(),
    private val remoteClient: GtfsRemoteClient = KtorGtfsRemoteClient(),
    private val bundledLoader: suspend () -> TransitRouteIndex = ::loadBundledTransitRouteIndex,
    private val bogotaTodayProvider: () -> LocalDate = { BogotaTransitCalendar.nowBogota().date },
    private val nowMillisProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val minValidFullRoutes: Int = DEFAULT_MIN_VALID_FULL_ROUTES,
    private val minValidPatchRoutes: Int = DEFAULT_MIN_VALID_PATCH_ROUTES,
) {
    private val logger    = Logger.withTag(TAG)
    private val syncMutex = Mutex()

    private val _status = MutableStateFlow<GtfsSyncStatus>(GtfsSyncStatus.Idle)
    val status: StateFlow<GtfsSyncStatus> = _status.asStateFlow()

    private var activeSource: GtfsIndexSource = GtfsIndexSource.BUNDLED
    private var lastVerifiedEpochMs: Long     = 0L

    /**
     * Loads the freshest locally available GTFS route index without touching the network:
     * picks the newer of the bundled snapshot vs. cached remote full index, then overlays
     * any newer cached partial `route_id` patch on top.
     */
    suspend fun loadInitialIndex(): GtfsLoadResult {
        val bundled = bundledLoader()
        var best    = bundled
        var source  = GtfsIndexSource.BUNDLED

        cacheStorage.readCachedIndexJson()?.let { cachedRaw ->
            runCatching { parseTransitRouteIndexJson(cachedRaw) }
                .onSuccess { cached ->
                    if ((cached.routes.size >= minValidFullRoutes) && isGtfsVersionNewer(cached.version, best.version)) {
                        best   = cached
                        source = GtfsIndexSource.REMOTE_FULL
                        logger.i { "Loaded cached remote GTFS index v${cached.version} (${cached.routes.size} routes)" }
                    }
                }
                .onFailure { err ->
                    logger.w(err) { "Ignoring corrupted cached GTFS full index" }
                }
        }

        cacheStorage.readCachedPatchJson()?.let { cachedPatchRaw ->
            runCatching { syncJson.decodeFromString<GtfsRouteIdPatch>(cachedPatchRaw) }
                .onSuccess { patch ->
                    if ((patch.routes.size >= minValidPatchRoutes) && isGtfsVersionNewer(patch.version, best.version)) {
                        val applied = best.applyRouteIdPatch(patch)
                        best   = applied.index
                        source = GtfsIndexSource.PARTIAL_PATCH
                        logger.i {
                            "Applied cached partial GTFS patch v${patch.version} " +
                                "(+${applied.addedRouteIdsCount} route IDs, +${applied.updatedHolidaysCount} holidays)"
                        }
                    }
                }
                .onFailure { err ->
                    logger.w(err) { "Ignoring corrupted cached GTFS partial patch" }
                }
        }

        activeSource = source
        return GtfsLoadResult(index = best, source = source)
    }

    /**
     * Runs the 3-tier synchronization check against [currentIndex] and returns the resulting
     * [TransitRouteIndex] plus updated [GtfsSyncStatus].
     */
    suspend fun syncIfNeeded(
        currentIndex: TransitRouteIndex,
        force: Boolean = false,
    ): GtfsSyncOutcome = syncMutex.withLock {
        val nowMs        = nowMillisProvider()
        val todayVersion = formatLocalDateVersion(bogotaTodayProvider())

        if (!force && (lastVerifiedEpochMs > 0L)) {
            val elapsedMs = nowMs - lastVerifiedEpochMs
            val isCurrentToday = !isGtfsVersionNewer(todayVersion, currentIndex.version)
            val throttleMs = if (isCurrentToday) SYNC_THROTTLE_UP_TO_DATE_MS else SYNC_THROTTLE_STALE_RETRY_MS
            if ((elapsedMs >= 0L) && (elapsedMs < throttleMs)) {
                val upToDate = GtfsSyncStatus.UpToDate(
                    version = currentIndex.version,
                    source = activeSource,
                )
                _status.value = upToDate
                return@withLock GtfsSyncOutcome(
                    index = currentIndex,
                    updated = false,
                    status = upToDate,
                )
            }
        }

        _status.value = GtfsSyncStatus.Syncing

        var workingIndex  = currentIndex
        var workingSource = activeSource
        var didUpdate     = false

        // --- Tier 1: GitHub Pages prebuilt full index ---
        var tier1Reachable = false
        var tier1Stale     = false
        var tier1Error: String? = null

        val tier1Result = runCatching {
            val meta = remoteClient.fetchPublishedMeta()
            if (isGtfsVersionNewer(meta.version, workingIndex.version)) {
                val rawJson = remoteClient.fetchPublishedIndexJson()
                val parsed  = parseTransitRouteIndexJson(rawJson)
                if (parsed.routes.size < minValidFullRoutes) {
                    error("Published GTFS index failed sanity check (${parsed.routes.size} routes)")
                }
                cacheStorage.writeCachedIndexJson(rawJson)
                workingIndex  = parsed
                workingSource = GtfsIndexSource.REMOTE_FULL
                didUpdate     = true
                logger.i { "Tier 1 synced full GTFS index v${parsed.version} (${parsed.routes.size} routes)" }
            } else {
                logger.d { "Tier 1 meta.json v${meta.version} is not newer than active v${workingIndex.version}" }
            }
            meta
        }

        tier1Result
            .onSuccess { meta ->
                tier1Reachable = true
                val latestKnown = pickNewerGtfsVersion(workingIndex.version, meta.version)
                tier1Stale = isGtfsVersionNewer(todayVersion, latestKnown)
            }
            .onFailure { err ->
                tier1Error = err.message ?: err::class.simpleName ?: "GitHub Pages error"
                logger.w(err) { "Tier 1 (GitHub Pages) sync failed; falling back to Tier 2 partial ZIP" }
            }

        if (tier1Reachable && !tier1Stale) {
            activeSource        = workingSource
            lastVerifiedEpochMs = nowMs
            val ok = GtfsSyncStatus.UpToDate(version = workingIndex.version, source = workingSource)
            _status.value = ok
            return@withLock GtfsSyncOutcome(index = workingIndex, updated = didUpdate, status = ok)
        }

        // --- Tier 2: Direct TransMilenio manifest + ~13 KB partial ZIP fallback ---
        val tier2Result = runCatching {
            val manifest = remoteClient.fetchUpstreamManifest()
            if (!isGtfsVersionNewer(manifest.version, workingIndex.version)) {
                logger.d {
                    "Tier 2 manifest confirmed upstream GTFS v${manifest.version} <= active v${workingIndex.version}; skipping partial ZIP"
                }
                return@runCatching false
            }

            val entries = remoteClient.fetchPartialZipEntries(DEFAULT_PARTIAL_ZIP_MAX_BYTES)
            val patch   = parseGtfsRouteIdPatch(
                version = manifest.version,
                gtfsLastModified = manifest.lastModified,
                routesTxt = entries.routesTxt,
                calendarDatesTxt = entries.calendarDatesTxt,
            )
            if (patch.routes.size < minValidPatchRoutes) {
                error("Partial GTFS routes.txt failed sanity check (${patch.routes.size} routes)")
            }

            val applied = workingIndex.applyRouteIdPatch(patch)
            cacheStorage.writeCachedPatchJson(syncJson.encodeToString(patch))
            workingIndex  = applied.index
            workingSource = GtfsIndexSource.PARTIAL_PATCH
            didUpdate     = true
            logger.i {
                "Tier 2 patched GTFS v${patch.version} from ${entries.bytesRead} bytes " +
                    "(+${applied.addedRouteIdsCount} rotated route IDs, +${applied.updatedHolidaysCount} holidays)"
            }
            true
        }

        if (tier2Result.isSuccess) {
            activeSource        = workingSource
            lastVerifiedEpochMs = nowMs
            val ok = GtfsSyncStatus.UpToDate(version = workingIndex.version, source = workingSource)
            _status.value = ok
            return@withLock GtfsSyncOutcome(index = workingIndex, updated = didUpdate, status = ok)
        }

        val err        = tier2Result.exceptionOrNull()
        val tier2Error = err?.message ?: err?.let { it::class.simpleName } ?: "Upstream GTFS error"
        logger.w(err) { "Tier 2 (partial GTFS ZIP) sync also failed" }

        // --- Tier 3: Both tiers failed (or Tier 1 stale + Tier 2 failed) -> warn user ---
        val reason = buildString {
            if (tier1Error != null) {
                append("GitHub Pages: ").append(tier1Error)
            } else if (tier1Stale) {
                append("GitHub Pages desactualizado (v").append(workingIndex.version).append(")")
            }
            if (isNotEmpty()) append(" · ")
            append("GTFS directo: ").append(tier2Error)
        }.ifBlank { "No fue posible verificar actualizaciones de rutas" }

        activeSource = workingSource
        val warning = GtfsSyncStatus.OutdatedWarning(
            activeVersion = workingIndex.version,
            reason = reason,
        )
        _status.value = warning
        GtfsSyncOutcome(
            index = workingIndex,
            updated = didUpdate,
            status = warning,
        )
    }

    fun clearCache() {
        cacheStorage.clearAll()
        lastVerifiedEpochMs = 0L
        activeSource        = GtfsIndexSource.BUNDLED
    }

    companion object {
        private const val TAG = "GtfsIndexSyncService"

        internal fun formatLocalDateVersion(date: LocalDate): String {
            val year  = date.year.toString().padStart(4, '0')
            val month = date.month.number.toString().padStart(2, '0')
            val day   = date.day.toString().padStart(2, '0')
            return "$year$month$day"
        }
    }
}
