package com.seve.app.data.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [EraseLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SeveDatabase : RoomDatabase() {
    abstract fun eraseLogDao(): EraseLogDao
}
