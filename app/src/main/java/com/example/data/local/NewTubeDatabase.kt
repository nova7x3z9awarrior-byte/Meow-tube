package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SubscriptionEntity::class,
        WatchHistoryEntity::class,
        SavedVideoEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NewTubeDatabase : RoomDatabase() {
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun watchHistoryDao(): WatchHistoryDao
    abstract fun savedVideoDao(): SavedVideoDao

    companion object {
        @Volatile
        private var INSTANCE: NewTubeDatabase? = null

        fun getInstance(context: Context): NewTubeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NewTubeDatabase::class.java,
                    "newtube_database"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
