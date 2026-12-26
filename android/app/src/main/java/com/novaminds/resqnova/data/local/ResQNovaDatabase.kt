package com.novaminds.resqnova.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        QueuedEmergencyAlert::class,
        RideRecord::class,
        RelayLogEntry::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ResQNovaDatabase : RoomDatabase() {
    abstract fun dao(): ResQNovaDao

    companion object {
        @Volatile
        private var INSTANCE: ResQNovaDatabase? = null

        fun getInstance(context: Context): ResQNovaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ResQNovaDatabase::class.java,
                    "resq_nova_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { INSTANCE = it }
            }
        }
    }
}
