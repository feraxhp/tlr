package com.feraxhp.tlr.viewModel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel

import com.feraxhp.tlr.transit.TransitGeoJsonBundle
import com.feraxhp.tlr.transit.TransitRepository
import com.feraxhp.tlr.transit.TransitSyncState
import com.feraxhp.tlr.transit.TransitGeoJson


val LocalMapVM = staticCompositionLocalOf<MapVM> { error("MapVM has not been provided") }

/**
 * Activity-scoped ViewModel managing Bogotá transit station synchronization, selection state,
 * SITP zone overlay visibility, and GeoJSON serialization for the MapLibre overlay layers.
 *
 * Runs a lightweight fingerprint check once per app launch (surviving configuration
 * changes such as light/dark theme switches without re-triggering network calls).
 */
class MapVM(
    private val repository: TransitRepository,
) : ViewModel() {
    val syncState: StateFlow<TransitSyncState> = repository.syncState

    private val _selectedStationKey = MutableStateFlow<String?>(null)
    val selectedStationKey: StateFlow<String?> = _selectedStationKey.asStateFlow()

    private val _showSitpZones = MutableStateFlow(false)
    val showSitpZones: StateFlow<Boolean> = _showSitpZones.asStateFlow()

    val geoJsonBundle: StateFlow<TransitGeoJsonBundle> = combine(
        repository.tmStations,
        repository.tmWagons,
        repository.tmTrunkLines,
        repository.sitpStops,
        repository.sitpZones,
    ) { stations, wagons, trunkLines, sitpStops, sitpZones ->
        TransitGeoJson.buildBundle(
            stations = stations,
            wagons = wagons,
            trunkLines = trunkLines,
            sitpStops = sitpStops,
            sitpZones = sitpZones,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TransitGeoJsonBundle(),
        )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.syncIfNeeded()
        }
    }

    fun selectStation(stationKey: String?) {
        _selectedStationKey.value = stationKey
    }

    fun toggleSitpZones() {
        _showSitpZones.update { !it }
    }

    fun forceRefresh() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.syncIfNeeded(force = true)
        }
    }

    override fun onCleared() {
        repository.close()
    }
}
