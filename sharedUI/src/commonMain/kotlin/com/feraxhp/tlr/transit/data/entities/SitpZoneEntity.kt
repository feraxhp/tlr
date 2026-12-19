package com.feraxhp.tlr.transit.data.entities

import androidx.room.PrimaryKey
import androidx.room.Entity


/**
 * Cached official SITP zonal area polygon from `Tecnica/consulta_zonas_SITP_nuevas`.
 */
@Entity(tableName = "sitp_zones")
data class SitpZoneEntity(
    @PrimaryKey val objectId: Int,
    val letter: String,
    val name: String,
    val zoneTitle: String,
    val colorHex: String,
    val centerLon: Double,
    val centerLat: Double,
    val geometryJson: String,
)
