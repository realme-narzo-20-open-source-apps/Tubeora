package com.opentube.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    DownloadedVideoEntity::class,
    SubscriptionEntity::class,
    WatchHistoryEntity::class,
    SearchHistoryEntity::class,
  ],
  version = 1,
  exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun downloadDao(): DownloadDao
  abstract fun subscriptionDao(): SubscriptionDao
  abstract fun historyDao(): HistoryDao
  abstract fun searchHistoryDao(): SearchHistoryDao

  companion object {
    fun build(context: Context): AppDatabase =
      Room.databaseBuilder(
        context.applicationContext,
        AppDatabase::class.java,
        "opentube.db",
      ).build()
  }
}
