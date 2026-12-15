package com.feraxhp.tlr.transit.data

import android.content.Context

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.room.Room


fun getTransitDatabase(context: Context): TransitDatabase {
    val file = context.getDatabasePath("transit.db")

    return Room.databaseBuilder<TransitDatabase>(
        context = context.applicationContext,
        name = file.absolutePath,
    )
        .setDriver(BundledSQLiteDriver())
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
}
