package com.feraxhp.tlr.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.feraxhp.tlr.data.entities.Balance
import kotlinx.coroutines.flow.Flow


@Dao
interface BalanceDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(balance: Balance)

    @Delete
    suspend fun delete(balance: Balance)

    @Query("SELECT * FROM Balance ORDER BY time DESC LIMIT 1")
    suspend fun getLast(): Balance?

    @Query("SELECT * FROM Balance ORDER BY time DESC LIMIT 1")
    fun getLastAsFlow(): Flow<Balance?>

    @Query("SELECT * FROM Balance")
    fun getAll(): Flow<List<Balance>>

    @Query("SELECT DISTINCT cardNumber FROM Balance")
    fun getCardNumbers(): Flow<List<String>>
}
