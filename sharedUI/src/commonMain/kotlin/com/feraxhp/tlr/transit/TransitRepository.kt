package com.feraxhp.tlr.transit

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex

import co.touchlab.kermit.Logger

import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity
import com.feraxhp.tlr.transit.data.entities.TmWagonEntity
import com.feraxhp.tlr.transit.data.TransitSyncMetadata
import com.feraxhp.tlr.transit.data.TransitDatabase
import com.feraxhp.tlr.transit.remote.TransmilenioApi


sealed interface TransitSyncState {
    data object Idle : TransitSyncState
    data object Checking : TransitSyncState
    data object Downloading : TransitSyncState
    data object UpToDate : TransitSyncState
    data class Error(val message: String) : TransitSyncState
}

/**
 * Coordinates cached Room transit data with lightweight fingerprint-based synchronization
 * against TransMilenio's official GIS endpoints.
 */
class TransitRepository(
    database: TransitDatabase,
    private val api: TransmilenioApi = TransmilenioApi(),
    private val metadata: TransitSyncMetadata = TransitSyncMetadata(),
) {
    companion object {
        private const val TAG = "TransitRepository"
    }

    private val dao = database.transitDao()
    private val syncMutex = Mutex()

    private val _syncState = MutableStateFlow<TransitSyncState>(TransitSyncState.Idle)
    val syncState: StateFlow<TransitSyncState> = _syncState.asStateFlow()

    val tmStations: Flow<List<TmStationEntity>> = dao.observeTmStations()
    val tmWagons: Flow<List<TmWagonEntity>> = dao.observeTmWagons()
    val sitpStops: Flow<List<SitpStopEntity>> = dao.observeSitpStops()

    /**
     * Checks remote fingerprints for all transit datasets and downloads only those whose
     * remote fingerprint differs from the local cache (or when [force] is true).
     */
    suspend fun syncIfNeeded(force: Boolean = false) = syncMutex.withLock {
        _syncState.value = TransitSyncState.Checking

        try {
            coroutineScope {
                val stationsFpJob = async { api.fetchTmStationsFingerprint() }
                val wagonsFpJob   = async { api.fetchTmWagonsFingerprint() }
                val sitpFpJob     = async { api.fetchSitpStopsFingerprint() }

                val remoteStationsFp = stationsFpJob.await()
                val remoteWagonsFp   = wagonsFpJob.await()
                val remoteSitpFp     = sitpFpJob.await()

                val needsStations = force ||
                    remoteStationsFp != metadata.tmStationsFingerprint ||
                    dao.countTmStations() == 0
                val needsWagons = force ||
                    remoteWagonsFp != metadata.tmWagonsFingerprint ||
                    dao.countTmWagons() == 0
                val needsSitp = force ||
                    remoteSitpFp != metadata.sitpStopsFingerprint ||
                    dao.countSitpStops() == 0

                if (!needsStations && !needsWagons && !needsSitp) {
                    Logger.d(tag = TAG) { "All transit datasets are up to date; skipping downloads." }
                    _syncState.value = TransitSyncState.UpToDate
                    return@coroutineScope
                }

                _syncState.value = TransitSyncState.Downloading

                val stationsJob = if (needsStations) async { api.fetchTmStations() } else null
                val wagonsJob   = if (needsWagons) async { api.fetchTmWagons() } else null
                val sitpJob     = if (needsSitp) async { api.fetchSitpStops() } else null

                stationsJob?.await()?.let { stations ->
                    dao.replaceTmStations(stations)
                    metadata.tmStationsFingerprint = remoteStationsFp
                    Logger.i(tag = TAG) { "Synced ${stations.size} TransMilenio stations." }
                }

                wagonsJob?.await()?.let { wagons ->
                    dao.replaceTmWagons(wagons)
                    metadata.tmWagonsFingerprint = remoteWagonsFp
                    Logger.i(tag = TAG) { "Synced ${wagons.size} TransMilenio vagones/platforms." }
                }

                sitpJob?.await()?.let { stops ->
                    dao.replaceSitpStops(stops)
                    metadata.sitpStopsFingerprint = remoteSitpFp
                    Logger.i(tag = TAG) { "Synced ${stops.size} SITP zonal stops." }
                }

                _syncState.value = TransitSyncState.UpToDate
            }
        } catch (error: Exception) {
            Logger.w(throwable = error, tag = TAG) { "Transit sync failed; retaining cached data." }
            _syncState.value = TransitSyncState.Error(error.message ?: "Sync failed")
        }
    }

    fun close() {
        api.close()
    }
}
