package com.feraxhp.tlr.data.entities

import androidx.room.Entity

@Entity(
    tableName = "Transaction",
    primaryKeys = ["cardNumber", "time"]
)
data class Transaction (
    val cardNumber: String,
    val time: Long,
    val type: String,
    val finalBalance: Int,
    val cost: Int
)