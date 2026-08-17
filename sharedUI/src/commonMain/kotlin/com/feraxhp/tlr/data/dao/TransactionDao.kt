package com.feraxhp.tlr.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.TypeConverter
import com.feraxhp.tlr.data.entities.Transaction
import com.feraxhp.tlr.reader.TransactionType
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transactions: List<Transaction>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: Transaction)

    @Query("SELECT * FROM `Transfer` where cardNumber = :cardNumber AND type = :type ORDER BY time DESC LIMIT 3")
    fun lastTransactions(cardNumber: String, type: TransactionType = TransactionType.BUS_TRAVEL): Flow<List<Transaction>>

    @Query("SELECT * FROM `Transfer` where cardNumber = :cardNumber")
    fun transactions(cardNumber: String): Flow<List<Transaction>>
}


class TransactionTypeConverter {
    @TypeConverter
    fun fromTransactionType(type: TransactionType): String {
        return type.label
    }

    @TypeConverter
    fun toTransactionType(label: String): TransactionType {
        return TransactionType.entries.firstOrNull { it.label == label }
            ?: throw IllegalArgumentException("Unknown TransactionType label: $label")
    }
}