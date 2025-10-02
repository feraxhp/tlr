package com.feraxhp.tlr.reader

data class ReadTransaction(
    val datetime: ReadTime,
    val type: TransactionType,
    val finalBalance: Int,
    val cost: Int
)

enum class TransactionType(val label: String) {
    BUS_TRAVEL("Bus Travel"),
    CARD_RELOAD("Card Reload"),
    CARD_RELOAD_CANCELLED("Card Reload Cancelled"),
    UNKNOWN("Unknown"),
}