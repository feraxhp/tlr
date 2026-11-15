package com.feraxhp.tlr.ui.components.history

import com.feraxhp.tlr.data.entities.Transaction

sealed interface HistoryItem {
    val time: Long

    data class TripGroup(
        val transactions: List<Transaction>
    ) : HistoryItem {
        override val time: Long get() = transactions.last().time
        val startTime: Long get() = transactions.first().time
        val endTime: Long get() = transactions.last().time
        val totalCost: Int get() = transactions.sumOf { it.cost }
        val transfersCount: Int get() = transactions.size - 1
        val finalBalance: Int get() = transactions.last().finalBalance
    }

    data class Reload(
        val transaction: Transaction
    ) : HistoryItem {
        override val time: Long get() = transaction.time
    }

    data class Other(
        val transaction: Transaction
    ) : HistoryItem {
        override val time: Long get() = transaction.time
    }
}

/**
 * Agrupa una lista de transacciones en viajes con transbordo y recargas.
 *
 * En el sistema TuLlave / SITP:
 * - Una ventana de transbordo dura hasta 125 minutos desde el primer viaje.
 * - Se permite un máximo de 2 transbordos (hasta 3 abordajes en total por grupo).
 * - Los transbordos tienen costo $0 (o tarifa reducida de transbordo).
 */
fun groupTransactions(transactions: List<Transaction>): List<HistoryItem> {
    if (transactions.isEmpty()) return emptyList()

    val sortedBusTravels = transactions
        .filter { it.type == "Bus Travel" }
        .sortedBy { it.time }

    val otherTransactions = transactions
        .filter { it.type != "Bus Travel" }

    val tripGroups = mutableListOf<HistoryItem.TripGroup>()
    var currentGroup = mutableListOf<Transaction>()

    val maxWindowMs = 125 * 60 * 1000L

    for (tx in sortedBusTravels) {
        if (currentGroup.isEmpty()) {
            currentGroup.add(tx)
        } else {
            val firstTx = currentGroup.first()
            val timeDiff = tx.time - firstTx.time
            val isWithinWindow = (timeDiff in 0..maxWindowMs)
            val hasCapacity = currentGroup.size < 3
            // Un transbordo es gratuito ($0) o tarifa reducida (<= $500)
            val isTransferCost = (tx.cost <= 0) || (firstTx.cost > 500 && tx.cost <= 500)

            if (isWithinWindow && hasCapacity && isTransferCost) {
                currentGroup.add(tx)
            } else {
                tripGroups.add(HistoryItem.TripGroup(currentGroup))
                currentGroup = mutableListOf(tx)
            }
        }
    }
    if (currentGroup.isNotEmpty()) {
        tripGroups.add(HistoryItem.TripGroup(currentGroup))
    }

    val allItems = mutableListOf<HistoryItem>()
    allItems.addAll(tripGroups)
    for (other in otherTransactions) {
        if (other.type == "Card Reload") {
            allItems.add(HistoryItem.Reload(other))
        } else {
            allItems.add(HistoryItem.Other(other))
        }
    }

    return allItems.sortedByDescending { it.time }
}
