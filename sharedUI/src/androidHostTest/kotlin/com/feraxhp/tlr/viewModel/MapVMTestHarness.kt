package com.feraxhp.tlr.viewModel

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate

import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModel
import androidx.room.InvalidationTracker
import com.russhwolf.settings.Settings
import kotlin.reflect.KClass

import com.feraxhp.tlr.transit.favorites.TransitFavoritesRepository
import com.feraxhp.tlr.transit.realtime.TransitRealtimePreferences
import com.feraxhp.tlr.transit.realtime.GtfsRtTripUpdatesSnapshot
import com.feraxhp.tlr.transit.realtime.GtfsRtPositionsSnapshot
import com.feraxhp.tlr.transit.realtime.TransitRealtimeConfig
import com.feraxhp.tlr.transit.realtime.RealtimeFetchResult
import com.feraxhp.tlr.transit.realtime.TransitRealtimeApi
import com.feraxhp.tlr.transit.sync.GtfsUpstreamManifestInfo
import com.feraxhp.tlr.transit.sync.InMemoryGtfsCacheStorage
import com.feraxhp.tlr.transit.sync.GtfsPartialZipEntries
import com.feraxhp.tlr.transit.sync.GtfsIndexSyncService
import com.feraxhp.tlr.transit.sync.GtfsPublishedMeta
import com.feraxhp.tlr.transit.sync.GtfsRemoteClient
import com.feraxhp.tlr.transit.data.entities.TmTrunkLineEntity
import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity
import com.feraxhp.tlr.transit.data.entities.SitpZoneEntity
import com.feraxhp.tlr.transit.data.entities.TmWagonEntity
import com.feraxhp.tlr.transit.data.TransitSyncMetadata
import com.feraxhp.tlr.transit.data.TransitDatabase
import com.feraxhp.tlr.transit.data.dao.TransitDao
import com.feraxhp.tlr.transit.remote.TransmilenioApi
import com.feraxhp.tlr.transit.parseTransitRouteIndexJson
import com.feraxhp.tlr.transit.TransitRepository
import com.feraxhp.tlr.map.style.MapVisualPreferences


internal data class MapVMFixture(
    val vm: MapVM,
    val dao: FakeTransitDao,
    val gtfsClient: StubGtfsRemoteClient,
    val realtimeApi: StubTransitRealtimeApi,
    val visualPrefs: MapVisualPreferences,
    val realtimePrefs: TransitRealtimePreferences,
    val favoritesRepo: TransitFavoritesRepository,
)

/**
 * Runs [block] against a fully wired [MapVM] backed by deterministic in-memory fakes
 * (no network, SQLite, or Android Context) and disposes its `viewModelScope` afterwards.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun withMapVM(
    bundledIndexJson: String = SAMPLE_MAP_VM_INDEX_JSON,
    gtfsClient: StubGtfsRemoteClient = StubGtfsRemoteClient(),
    todayBogota: LocalDate = LocalDate(2026, 12, 22),
    seedDefaultData: Boolean = true,
    block: suspend MapVMFixture.() -> Unit,
) {
    Dispatchers.setMain(Dispatchers.Unconfined)
    val store = ViewModelStore()
    try {
        runBlocking {
            val dao           = FakeTransitDao()
            val database      = FakeTransitDatabase(dao)
            val syncMetadata  = TransitSyncMetadata(settings = TestMapSettings())
            val offlineApi    = TransmilenioApi(httpClientFactory = { error("Network disabled in unit tests") })
            val repository    = TransitRepository(database = database, api = offlineApi, metadata = syncMetadata)
            val realtimeApi   = StubTransitRealtimeApi()
            val realtimePrefs = TransitRealtimePreferences(settings = TestMapSettings())
            val visualPrefs   = MapVisualPreferences(settings = TestMapSettings())
            val favoritesRepo = TransitFavoritesRepository(
                settings = TestMapSettings(),
                nowMillisProvider = { 1_700_000_000_000L },
            )
            val gtfsSync = GtfsIndexSyncService(
                cacheStorage = InMemoryGtfsCacheStorage(),
                remoteClient = gtfsClient,
                bundledLoader = { parseTransitRouteIndexJson(bundledIndexJson) },
                bogotaTodayProvider = { todayBogota },
                nowMillisProvider = { 1_700_000_000_000L },
                minValidFullRoutes = 1,
                minValidPatchRoutes = 1,
            )

            if (seedDefaultData) {
                dao.seedDefaultBogotaFixture()
            }

            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
                    return MapVM(
                        repository = repository,
                        realtimeApi = realtimeApi,
                        realtimePreferences = realtimePrefs,
                        mapVisualPreferences = visualPrefs,
                        favoritesRepository = favoritesRepo,
                        gtfsSyncService = gtfsSync,
                    ) as T
                }
            }

            val vm = ViewModelProvider.create(store, factory)[MapVM::class]
            val fixture = MapVMFixture(
                vm = vm,
                dao = dao,
                gtfsClient = gtfsClient,
                realtimeApi = realtimeApi,
                visualPrefs = visualPrefs,
                realtimePrefs = realtimePrefs,
                favoritesRepo = favoritesRepo,
            )

            if (seedDefaultData) {
                vm.transitCacheSummary.awaitMatching {
                    (it.routesCount > 0) && (it.tmStationsCount > 0)
                }
            }

            fixture.block()
        }
    } finally {
        store.clear()
        Dispatchers.resetMain()
    }
}

internal suspend fun <T> StateFlow<T>.awaitMatching(
    timeoutSeconds: Long = 5L,
    predicate: (T) -> Boolean,
): T = withTimeout(timeoutSeconds.seconds) {
    first(predicate)
}

internal class FakeTransitDao : TransitDao {
    val stationsFlow   = MutableStateFlow<List<TmStationEntity>>(emptyList())
    val wagonsFlow     = MutableStateFlow<List<TmWagonEntity>>(emptyList())
    val trunkLinesFlow = MutableStateFlow<List<TmTrunkLineEntity>>(emptyList())
    val sitpStopsFlow  = MutableStateFlow<List<SitpStopEntity>>(emptyList())
    val sitpZonesFlow  = MutableStateFlow<List<SitpZoneEntity>>(emptyList())

    override fun observeTmStations(): Flow<List<TmStationEntity>>     = stationsFlow
    override fun observeTmWagons(): Flow<List<TmWagonEntity>>         = wagonsFlow
    override fun observeTmTrunkLines(): Flow<List<TmTrunkLineEntity>> = trunkLinesFlow
    override fun observeSitpStops(): Flow<List<SitpStopEntity>>       = sitpStopsFlow
    override fun observeSitpZones(): Flow<List<SitpZoneEntity>>       = sitpZonesFlow

    override suspend fun countTmStations(): Int   = stationsFlow.value.size
    override suspend fun countTmWagons(): Int     = wagonsFlow.value.size
    override suspend fun countTmTrunkLines(): Int = trunkLinesFlow.value.size
    override suspend fun countSitpStops(): Int    = sitpStopsFlow.value.size
    override suspend fun countSitpZones(): Int    = sitpZonesFlow.value.size

    override suspend fun insertTmStations(items: List<TmStationEntity>)     { stationsFlow.value = items }
    override suspend fun insertTmWagons(items: List<TmWagonEntity>)         { wagonsFlow.value = items }
    override suspend fun insertTmTrunkLines(items: List<TmTrunkLineEntity>) { trunkLinesFlow.value = items }
    override suspend fun insertSitpStops(items: List<SitpStopEntity>)       { sitpStopsFlow.value = items }
    override suspend fun insertSitpZones(items: List<SitpZoneEntity>)       { sitpZonesFlow.value = items }

    override suspend fun clearTmStations()   { stationsFlow.value = emptyList() }
    override suspend fun clearTmWagons()     { wagonsFlow.value = emptyList() }
    override suspend fun clearTmTrunkLines() { trunkLinesFlow.value = emptyList() }
    override suspend fun clearSitpStops()    { sitpStopsFlow.value = emptyList() }
    override suspend fun clearSitpZones()    { sitpZonesFlow.value = emptyList() }

    fun seedDefaultBogotaFixture() {
        stationsFlow.value = listOf(
            tmStation(1, "1001", "Héroes",          "Autonorte", "B", "Autopista Norte Cl 80", 4.6680, -74.0600),
            tmStation(2, "1002", "Calle 100",       "Autonorte", "B", "Autopista Norte Cl 100", 4.6850, -74.0570),
            tmStation(3, "1003", "Portal Norte",    "Autonorte", "B", "Autopista Norte Cl 170", 4.7540, -74.0460),
            tmStation(4, "2001", "Banderas",        "Américas",  "F", "Av Américas Kr 78",      4.6310, -74.1450),
            tmStation(5, "2002", "Portal Américas", "Américas",  "F", "Av Villavicencio Kr 86", 4.6290, -74.1730),
        )
        sitpStopsFlow.value = listOf(
            sitpStop(101, "001A00", "Parque El Virrey",   "Kr 15 Cl 88",  4.6720, -74.0550),
            sitpStop(102, "002A00", "Unicentro Bogotá",   "Kr 15 Cl 127", 4.7020, -74.0420),
            sitpStop(103, "003A00", "Tibanicá Sur",       "Dg 45 Sur",    4.6000, -74.1800),
            sitpStop(104, "004A00", "Paradero Sin Rutas", "Cl 999",       4.6690, -74.0590),
            sitpStop(105, "005A00", "Chapinero Centro",   "Kr 13 Cl 63",  4.6490, -74.0640),
            sitpStop(106, "006A00", "Calle 72 Oriental",  "Kr 7 Cl 72",   4.6560, -74.0560),
        )
    }
}

internal class FakeTransitDatabase(
    private val dao: TransitDao,
) : TransitDatabase() {
    override fun transitDao(): TransitDao = dao
    override fun clearAllTables() = Unit
    override fun createInvalidationTracker(): InvalidationTracker =
        InvalidationTracker(this, emptyMap(), emptyMap(), "tm_stations")
}

internal class StubTransitRealtimeApi(
    var positionsProvider: (Set<String>) -> RealtimeFetchResult<GtfsRtPositionsSnapshot> = {
        RealtimeFetchResult.NotModified()
    },
) : TransitRealtimeApi {
    val requestedRouteIdSets = mutableListOf<Set<String>>()

    override suspend fun fetchPositions(
        config: TransitRealtimeConfig,
        gtfsRouteIds: Set<String>,
        lastContentLength: Long?,
        lastEtag: String?,
        forceDownload: Boolean,
        nowEpochMillis: Long,
    ): RealtimeFetchResult<GtfsRtPositionsSnapshot> {
        requestedRouteIdSets.add(gtfsRouteIds)
        return positionsProvider(gtfsRouteIds)
    }

    override suspend fun fetchTripUpdates(
        config: TransitRealtimeConfig,
        gtfsRouteIds: Set<String>,
        lastContentLength: Long?,
        lastEtag: String?,
        forceDownload: Boolean,
        nowEpochMillis: Long,
    ): RealtimeFetchResult<GtfsRtTripUpdatesSnapshot> = RealtimeFetchResult.NotModified()

    override fun close() = Unit
}

internal class StubGtfsRemoteClient(
    var publishedMeta: Result<GtfsPublishedMeta> = Result.success(
        GtfsPublishedMeta(version = "20261222", routeCount = 6),
    ),
    var publishedIndexJson: Result<String> = Result.success(SAMPLE_MAP_VM_INDEX_JSON),
    var upstreamManifest: Result<GtfsUpstreamManifestInfo> = Result.failure(
        IllegalStateException("Offline stub"),
    ),
    var partialZipEntries: Result<GtfsPartialZipEntries> = Result.failure(
        IllegalStateException("Offline stub"),
    ),
) : GtfsRemoteClient {
    var metaCalls: Int  = 0
    var indexCalls: Int = 0
    var lastBypassCache: Boolean = false

    override suspend fun fetchPublishedMeta(bypassCache: Boolean): GtfsPublishedMeta {
        metaCalls++
        lastBypassCache = bypassCache
        return publishedMeta.getOrThrow()
    }

    override suspend fun fetchPublishedIndexJson(bypassCache: Boolean): String {
        indexCalls++
        lastBypassCache = bypassCache
        return publishedIndexJson.getOrThrow()
    }

    override suspend fun fetchUpstreamManifest(): GtfsUpstreamManifestInfo =
        upstreamManifest.getOrThrow()

    override suspend fun fetchPartialZipEntries(maxBytes: Long): GtfsPartialZipEntries =
        partialZipEntries.getOrThrow()
}

internal class TestMapSettings : Settings {
    private val store = LinkedHashMap<String, Any>()

    override val keys: Set<String> get() = store.keys
    override val size: Int get() = store.size
    override fun clear() = store.clear()
    override fun remove(key: String) { store.remove(key) }
    override fun hasKey(key: String): Boolean = key in store

    override fun putInt(key: String, value: Int) { store[key] = value }
    override fun getInt(key: String, defaultValue: Int): Int = store[key] as? Int ?: defaultValue
    override fun getIntOrNull(key: String): Int? = store[key] as? Int

    override fun putLong(key: String, value: Long) { store[key] = value }
    override fun getLong(key: String, defaultValue: Long): Long = store[key] as? Long ?: defaultValue
    override fun getLongOrNull(key: String): Long? = store[key] as? Long

    override fun putString(key: String, value: String) { store[key] = value }
    override fun getString(key: String, defaultValue: String): String = store[key] as? String ?: defaultValue
    override fun getStringOrNull(key: String): String? = store[key] as? String

    override fun putFloat(key: String, value: Float) { store[key] = value }
    override fun getFloat(key: String, defaultValue: Float): Float = store[key] as? Float ?: defaultValue
    override fun getFloatOrNull(key: String): Float? = store[key] as? Float

    override fun putDouble(key: String, value: Double) { store[key] = value }
    override fun getDouble(key: String, defaultValue: Double): Double = store[key] as? Double ?: defaultValue
    override fun getDoubleOrNull(key: String): Double? = store[key] as? Double

    override fun putBoolean(key: String, value: Boolean) { store[key] = value }
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = store[key] as? Boolean ?: defaultValue
    override fun getBooleanOrNull(key: String): Boolean? = store[key] as? Boolean
}

private fun tmStation(
    id: Int,
    number: String,
    name: String,
    trunk: String,
    trunkId: String,
    address: String,
    lat: Double,
    lon: Double,
) = TmStationEntity(
    objectId = id,
    stationNumber = number,
    name = name,
    trunkLine = trunk,
    trunkId = trunkId,
    address = address,
    stationType = 1,
    wagonCount = 3,
    hasBikeParking = false,
    bikeCapacity = 0,
    hasWifi = true,
    latitude = lat,
    longitude = lon,
)

private fun sitpStop(
    id: Int,
    cenefa: String,
    name: String,
    address: String,
    lat: Double,
    lon: Double,
) = SitpStopEntity(
    objectId = id,
    cenefa = cenefa,
    name = name,
    address = address,
    locality = "Chapinero",
    zone = "Chapinero",
    latitude = lat,
    longitude = lon,
)

/**
 * Compact GTFS fixture with:
 * - Direct TM corridor (`B12`: tm:1001 -> tm:1002 -> tm:1003; `B75`: tm:1001 -> tm:1003)
 * - Transfer TM leg (`F19`: tm:1002 -> tm:2001 -> tm:2002)
 * - Dual paired route (`MK86` with `M86`/`K86` aliases and a Sunday Ciclovía variant `13599`)
 * - SITP urban route (`A001` serving `sitp:001A00`, `sitp:002A00`, `sitp:005A00`, `sitp:006A00`,
 *   `sitp:003A00`; note `sitp:004A00` is intentionally orphan with zero routes)
 */
internal const val SAMPLE_MAP_VM_INDEX_JSON = """
{
  "version": "20261222",
  "holidays": ["2026-12-25"],
  "routes": [
    {"id":"101","s":"B12","n":"Portal Norte","a":1,"c":"#1E88E5","p":["tm:1001","tm:1002","tm:1003"],"g":"","h":{"w":[240,1380],"s":[270,1380],"d":[300,1320]}},
    {"id":"102","s":"B75","n":"Portal Norte Expreso","a":1,"c":"#1565C0","p":["tm:1001","tm:1003"],"g":"","h":{"w":[240,1380],"s":[270,1380],"d":[300,1320]}},
    {"id":"103","s":"F19","n":"Banderas Américas","a":1,"c":"#E53935","p":["tm:1002","tm:2001","tm:2002"],"g":"","h":{"w":[240,1380],"s":[270,1380],"d":[300,1320]}},
    {"id":"13522","s":"MK86","n":"M86 Hda Santa Barbara || K86 Aeropuerto","a":6,"c":"#D32F2F","p":["tm:1001","tm:1002","sitp:001A00","sitp:002A00"],"g":"","h":{"w":[240,1380],"s":[270,1380],"d":[300,1320]}},
    {"id":"13599","s":"MK86","n":"M86 Hda Santa Barbara || K86 Aeropuerto Ciclovía","a":6,"c":"#D32F2F","p":["tm:1001","sitp:005A00","sitp:002A00"],"g":"","h":{"d":[420,840]}},
    {"id":"201","s":"A001","n":"Chapinero Unicentro","a":3,"c":"#2E7D32","p":["sitp:005A00","sitp:006A00","sitp:001A00","sitp:002A00","sitp:003A00"],"g":"","h":{"w":[240,1380],"s":[270,1380],"d":[300,1320]}}
  ]
}
"""

internal const val SAMPLE_NEWER_REMOTE_INDEX_JSON = """
{
  "version": "20261223",
  "holidays": ["2026-12-25", "2027-01-01"],
  "routes": [
    {"id":"101","s":"B12","n":"Portal Norte","a":1,"c":"#1E88E5","p":["tm:1001","tm:1002","tm:1003"],"g":"","h":{"w":[240,1380]}},
    {"id":"102","s":"B75","n":"Portal Norte Expreso","a":1,"c":"#1565C0","p":["tm:1001","tm:1003"],"g":"","h":{"w":[240,1380]}},
    {"id":"103","s":"F19","n":"Banderas Américas","a":1,"c":"#E53935","p":["tm:1002","tm:2001","tm:2002"],"g":"","h":{"w":[240,1380]}},
    {"id":"13999","s":"MK86","n":"M86 Hda Santa Barbara || K86 Aeropuerto","a":6,"c":"#D32F2F","p":["tm:1001","tm:1002","sitp:001A00","sitp:002A00"],"g":"","h":{"w":[240,1380]}},
    {"id":"201","s":"A001","n":"Chapinero Unicentro","a":3,"c":"#2E7D32","p":["sitp:005A00","sitp:006A00","sitp:001A00","sitp:002A00","sitp:003A00"],"g":"","h":{"w":[240,1380]}}
  ]
}
"""
