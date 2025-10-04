package com.feraxhp.tlr.data.entities

import androidx.compose.runtime.Composable
import androidx.room.Entity
import org.jetbrains.compose.ui.tooling.preview.Preview

@Entity(
    tableName = "Transfer",
    primaryKeys = ["cardNumber", "time"]
)
data class Transaction (
    val cardNumber: String,
    val time: Long,
    val type: String,
    val finalBalance: Int,
    val cost: Int
)