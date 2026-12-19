package com.feraxhp.tlr.transit.data.entities

import androidx.room.PrimaryKey
import androidx.room.Entity


/**
 * Cached official TransMilenio trunk corridor polyline from `consulta_trazados_troncales`.
 */
@Entity(tableName = "tm_trunk_lines")
data class TmTrunkLineEntity(
    @PrimaryKey val objectId: Int,
    val trunkId: String,
    val name: String,
    val letter: String,
    val trunkName: String,
    val lineType: String,
    val geometryJson: String,
)
