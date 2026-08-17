package com.feraxhp.tlr.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey


@Entity(tableName = "CardName")
data class CardName(
    @PrimaryKey
    val cardNumber: String,
    val name: String
)
