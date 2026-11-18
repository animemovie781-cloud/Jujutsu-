package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WatchlistEntity::class,
        WatchHistoryEntity::class,
        SearchHistoryEntity::class,
        UserPreferenceEntity::class,
        DownloadItemEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class CineStreamDatabase : RoomDatabase() {
    abstract fun cineStreamDao(): CineStreamDao

    companion object {
        @Volatile
        private var INSTANCE: CineStreamDatabase? = null

        fun getInstance(context: Context): CineStreamDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CineStreamDatabase::class.java,
                    "cinestream_db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
