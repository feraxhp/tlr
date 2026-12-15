package com.feraxhp.tlr.transit.data.entities

import androidx.room.PrimaryKey
import androidx.room.Entity


/**
 * Stores an architectural section polygon of a TransMilenio station or portal
 * (`wagon`, `platform`, `building`, `connector`, or `entrance`) from `consulta_esquemas_estaciones`.
 */
@Entity(tableName = "tm_wagons")
data class TmWagonEntity(
    @PrimaryKey val objectId: Int,
    val stationId: Int,
    val stationName: String,
    val trunkLine: String,
    val wagonName: String,
    val sectionCategory: String,
    val wagonLetter: String,
    val wagonId: Int,
    val platformId: Int,
    val latitude: Double,
    val longitude: Double,
    val geometryJson: String,
)
