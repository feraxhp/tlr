package com.feraxhp.tlr.transit.data.entities

import androidx.room.PrimaryKey
import androidx.room.Entity


@Entity(tableName = "sitp_stops")
data class SitpStopEntity(
    @PrimaryKey val objectId: Int,
    val cenefa: String,
    val name: String,
    val address: String,
    val locality: String,
    val zone: String,
    val latitude: Double,
    val longitude: Double,
)
