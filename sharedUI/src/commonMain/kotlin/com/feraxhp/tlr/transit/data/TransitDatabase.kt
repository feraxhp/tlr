package com.feraxhp.tlr.transit.data

import androidx.room.RoomDatabase
import androidx.room.Database

import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity
import com.feraxhp.tlr.transit.data.entities.TmWagonEntity
import com.feraxhp.tlr.transit.data.dao.TransitDao


/**
 * Dedicated cache database for Bogotá transit infrastructure (TransMilenio stations,
 * station vagones/platforms, and SITP zonal stops), isolated from user NFC card data.
 */
@Database(
    entities = [
        TmStationEntity::class,
        TmWagonEntity::class,
        SitpStopEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class TransitDatabase : RoomDatabase() {
    abstract fun transitDao(): TransitDao
}
