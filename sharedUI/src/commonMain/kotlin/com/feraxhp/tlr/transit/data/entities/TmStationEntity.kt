package com.feraxhp.tlr.transit.data.entities

import androidx.room.PrimaryKey
import androidx.room.Entity


@Entity(tableName = "tm_stations")
data class TmStationEntity(
    @PrimaryKey val objectId: Int,
    val stationNumber: String,
    val name: String,
    val trunkLine: String,
    val trunkId: String,
    val address: String,
    val stationType: Int,
    val wagonCount: Int,
    val hasBikeParking: Boolean,
    val bikeCapacity: Int,
    val hasWifi: Boolean,
    val latitude: Double,
    val longitude: Double,
)
