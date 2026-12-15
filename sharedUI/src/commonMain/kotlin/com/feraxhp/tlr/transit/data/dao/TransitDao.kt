package com.feraxhp.tlr.transit.data.dao

import kotlinx.coroutines.flow.Flow

import androidx.room.OnConflictStrategy
import androidx.room.Transaction
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Dao

import com.feraxhp.tlr.transit.data.entities.TmTrunkLineEntity
import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity
import com.feraxhp.tlr.transit.data.entities.SitpZoneEntity
import com.feraxhp.tlr.transit.data.entities.TmWagonEntity


@Dao
interface TransitDao {
    @Query("SELECT * FROM tm_stations")
    fun observeTmStations(): Flow<List<TmStationEntity>>

    @Query("SELECT * FROM tm_wagons")
    fun observeTmWagons(): Flow<List<TmWagonEntity>>

    @Query("SELECT * FROM tm_trunk_lines")
    fun observeTmTrunkLines(): Flow<List<TmTrunkLineEntity>>

    @Query("SELECT * FROM sitp_stops")
    fun observeSitpStops(): Flow<List<SitpStopEntity>>

    @Query("SELECT * FROM sitp_zones")
    fun observeSitpZones(): Flow<List<SitpZoneEntity>>

    @Query("SELECT COUNT(*) FROM tm_stations")
    suspend fun countTmStations(): Int

    @Query("SELECT COUNT(*) FROM tm_wagons")
    suspend fun countTmWagons(): Int

    @Query("SELECT COUNT(*) FROM tm_trunk_lines")
    suspend fun countTmTrunkLines(): Int

    @Query("SELECT COUNT(*) FROM sitp_stops")
    suspend fun countSitpStops(): Int

    @Query("SELECT COUNT(*) FROM sitp_zones")
    suspend fun countSitpZones(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTmStations(items: List<TmStationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTmWagons(items: List<TmWagonEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTmTrunkLines(items: List<TmTrunkLineEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSitpStops(items: List<SitpStopEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSitpZones(items: List<SitpZoneEntity>)

    @Query("DELETE FROM tm_stations")
    suspend fun clearTmStations()

    @Query("DELETE FROM tm_wagons")
    suspend fun clearTmWagons()

    @Query("DELETE FROM tm_trunk_lines")
    suspend fun clearTmTrunkLines()

    @Query("DELETE FROM sitp_stops")
    suspend fun clearSitpStops()

    @Query("DELETE FROM sitp_zones")
    suspend fun clearSitpZones()

    @Transaction
    suspend fun replaceTmStations(items: List<TmStationEntity>) {
        clearTmStations()
        insertTmStations(items)
    }

    @Transaction
    suspend fun replaceTmWagons(items: List<TmWagonEntity>) {
        clearTmWagons()
        insertTmWagons(items)
    }

    @Transaction
    suspend fun replaceTmTrunkLines(items: List<TmTrunkLineEntity>) {
        clearTmTrunkLines()
        insertTmTrunkLines(items)
    }

    @Transaction
    suspend fun replaceSitpStops(items: List<SitpStopEntity>) {
        clearSitpStops()
        insertSitpStops(items)
    }

    @Transaction
    suspend fun replaceSitpZones(items: List<SitpZoneEntity>) {
        clearSitpZones()
        insertSitpZones(items)
    }
}
