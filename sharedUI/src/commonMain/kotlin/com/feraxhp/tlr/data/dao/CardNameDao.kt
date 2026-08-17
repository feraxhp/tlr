package com.feraxhp.tlr.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.feraxhp.tlr.data.entities.CardName
import kotlinx.coroutines.flow.Flow

@Dao
interface CardNameDao {

    @Insert
    suspend fun insertCardName(cardName: CardName)

    @Query("SELECT name FROM CardName WHERE cardNumber == :cardNumber")
    suspend fun getName(cardNumber: String): String

    @Query("SELECT name FROM CardName WHERE name == :cardName")
    suspend fun getNumber(cardName: String): String

    @Delete
    suspend fun delete(cardName: CardName)

    @Update
    suspend fun update(cardName: CardName)

    @Query("SELECT * FROM CardName")
    fun getAll(): Flow<List<CardName>>
}