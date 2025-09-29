package com.feraxhp.tlr.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.feraxhp.tlr.data.dao.BalanceDao
import com.feraxhp.tlr.data.dao.CardNameDao
import com.feraxhp.tlr.data.entities.Balance
import com.feraxhp.tlr.data.entities.CardName


@Database(entities = [
    Balance::class,
    CardName::class
], version = 1)
abstract class ReadDatabase: RoomDatabase() {
    abstract fun balanceDao(): BalanceDao
    abstract fun cardNameDao(): CardNameDao
}
