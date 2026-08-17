package com.feraxhp.tlr.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver


fun getReadDatabase(context: Context): ReadDatabase {
    val file = context.getDatabasePath("read.db")

    return Room.databaseBuilder<ReadDatabase>(
        context.applicationContext,
        file.absolutePath
    ).setDriver(BundledSQLiteDriver())
        .build()
}