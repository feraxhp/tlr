package com.feraxhp.tlr.reader

import com.feraxhp.tlr.data.entities.Transaction

data class TransactionResult (
    val success: Boolean,
    val error: String? = null,
    val transactions: List<ReadTransaction>? = null
) {
    fun toTransactionList(): List<Transaction> {
        return transactions?.map { it.toTransaction() } ?: emptyList()
    }
}