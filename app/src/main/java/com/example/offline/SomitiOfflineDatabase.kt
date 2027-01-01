package com.example.offline

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PendingOperationEntity::class, OfflineSnapshotEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SomitiOfflineDatabase : RoomDatabase() {
    abstract fun offlineDao(): OfflineDao

    companion object {
        @Volatile
        private var INSTANCE: SomitiOfflineDatabase? = null

        fun getInstance(context: Context): SomitiOfflineDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SomitiOfflineDatabase::class.java,
                    "somiti_offline_sync.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
