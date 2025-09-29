package com.feraxhp.tlr.data.entities

import androidx.room.Entity
import kotlin.time.Clock
import kotlin.time.ExperimentalTime


data class BalanceResult(
    val success: Boolean,
    val type: String,
    val error: String? = null,
    val balance: Int? = null,
    val cardNumber: String? = null,
) {
    @OptIn(ExperimentalTime::class)
    fun toBalance(): Balance {
        if (!success) throw AssertionError("The operation did not succeed")

        return Balance(
            Clock.System.now().toEpochMilliseconds(),
            type, balance!!, cardNumber!!
        )
    }
}

@Entity(tableName = "Balance")
data class Balance(
    val time: Long,
    val type: String,
    val balance: Int,
    val cardNumber: String,
)
