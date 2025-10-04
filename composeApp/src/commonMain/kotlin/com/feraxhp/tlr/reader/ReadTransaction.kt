package com.feraxhp.tlr.reader

import com.feraxhp.tlr.data.entities.Transaction
import kotlin.time.ExperimentalTime

data class ReadTransaction(
    val cardNumber: String,
    val datetime: ReadTime,
    val type: TransactionType,
    val finalBalance: Int,
    val cost: Int
) {
    @OptIn(ExperimentalTime::class)
    fun toTransaction(): Transaction {
        return Transaction(
            cardNumber = cardNumber,
            time = datetime.toInstant().toEpochMilliseconds(),
            type = type.label,
            finalBalance = finalBalance,
            cost = cost
        )
    }
}

enum class TransactionType(val label: String) {
    BUS_TRAVEL("Bus Travel"),
    CARD_RELOAD("Card Reload"),
    CARD_RELOAD_CANCELLED("Card Reload Cancelled"),
    UNKNOWN("Unknown"),
}