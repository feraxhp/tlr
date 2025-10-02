package com.feraxhp.tlr.data.entities

import androidx.room.Entity
import com.feraxhp.tlr.reader.ReadTransaction
import com.feraxhp.tlr.utils.isLessThan
import kotlin.time.Clock
import kotlin.time.ExperimentalTime


data class BalanceResult(
    val success: Boolean,
    val type: String,
    val error: String? = null,
    val balance: Int? = null,
    val cardNumber: String? = null,
    val transactionHistory:  List<ReadTransaction>? = null,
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

@Entity(
    tableName = "Balance",
    primaryKeys = ["cardNumber", "time"]
)
data class Balance(
    val time: Long,
    val type: String,
    val balance: Int,
    val cardNumber: String,
){
    fun isMergeable(balance: Balance): Boolean {
        return  this.time.isLessThan(balance.time) &&
                this.type == balance.type &&
                this.balance == balance.balance &&
                this.cardNumber == balance.cardNumber
    }
}