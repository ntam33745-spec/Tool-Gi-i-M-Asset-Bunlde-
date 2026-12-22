package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [BundleHistoryEntity::class, KeyProfileEntity::class],
    version = 1,
    exportSchema = false
)
abstract class HyperLockDatabase : RoomDatabase() {
    abstract fun dao(): HyperLockDao

    companion object {
        @Volatile
        private var INSTANCE: HyperLockDatabase? = null

        fun getInstance(context: Context): HyperLockDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HyperLockDatabase::class.java,
                    "hyperlock_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
