package com.feraxhp.tlr.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.feraxhp.tlr.data.dao.BalanceDao
import com.feraxhp.tlr.data.dao.CardNameDao
import com.feraxhp.tlr.data.dao.TransactionDao
import com.feraxhp.tlr.data.dao.TransactionTypeConverter
import com.feraxhp.tlr.data.entities.Balance
import com.feraxhp.tlr.data.entities.CardName
import com.feraxhp.tlr.data.entities.Transaction


@Database(entities = [
    Balance::class,
    CardName::class,
    Transaction::class
], version = 1, exportSchema = false)
@TypeConverters(TransactionTypeConverter::class)
abstract class ReadDatabase: RoomDatabase() {
    abstract fun balanceDao(): BalanceDao
    abstract fun cardNameDao(): CardNameDao
    abstract fun transactionDao(): TransactionDao
}
