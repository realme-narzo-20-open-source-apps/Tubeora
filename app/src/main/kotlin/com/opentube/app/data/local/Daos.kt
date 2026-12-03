package com.opentube.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
  @Query("SELECT * FROM downloaded_videos ORDER BY createdAtMs DESC")
  fun observeAll(): Flow<List<DownloadedVideoEntity>>

  @Query("SELECT * FROM downloaded_videos WHERE status = 'COMPLETED' ORDER BY createdAtMs DESC")
  fun observeCompleted(): Flow<List<DownloadedVideoEntity>>

  @Query("SELECT * FROM downloaded_videos WHERE videoId = :videoId LIMIT 1")
  fun observeById(videoId: String): Flow<DownloadedVideoEntity?>

  @Query("SELECT * FROM downloaded_videos WHERE videoId = :videoId LIMIT 1")
  suspend fun getById(videoId: String): DownloadedVideoEntity?

  @Query("SELECT * FROM downloaded_videos")
  suspend fun getAllOnce(): List<DownloadedVideoEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: DownloadedVideoEntity)

  @Query(
    """
    UPDATE downloaded_videos
    SET status = :status, progressPercent = :progressPercent,
        downloadedBytes = :downloadedBytes, totalBytes = :totalBytes,
        errorMessage = :errorMessage
    WHERE videoId = :videoId
    """,
  )
  suspend fun updateProgress(
    videoId: String,
    status: String,
    progressPercent: Int,
    downloadedBytes: Long,
    totalBytes: Long,
    errorMessage: String? = null,
  )

  @Query(
    """
    UPDATE downloaded_videos
    SET status = 'COMPLETED', progressPercent = 100,
        filePath = :filePath, fileSizeBytes = :fileSizeBytes,
        downloadedBytes = :fileSizeBytes, totalBytes = :fileSizeBytes,
        qualityLabel = :qualityLabel, errorMessage = NULL
    WHERE videoId = :videoId
    """,
  )
  suspend fun markCompleted(
    videoId: String,
    filePath: String,
    fileSizeBytes: Long,
    qualityLabel: String,
  )

  @Query("UPDATE downloaded_videos SET lastPlayedPositionMs = :positionMs WHERE videoId = :videoId")
  suspend fun updateLastPlayedPosition(videoId: String, positionMs: Long)

  @Query("DELETE FROM downloaded_videos WHERE videoId = :videoId")
  suspend fun deleteById(videoId: String)
}

@Dao
interface SubscriptionDao {
  @Query("SELECT * FROM subscriptions ORDER BY subscribedAtMs DESC")
  fun observeAll(): Flow<List<SubscriptionEntity>>

  @Query("SELECT * FROM subscriptions ORDER BY subscribedAtMs DESC")
  suspend fun getAllOnce(): List<SubscriptionEntity>

  @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelUrl = :channelUrl)")
  fun observeIsSubscribed(channelUrl: String): Flow<Boolean>

  @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelUrl = :channelUrl)")
  suspend fun isSubscribed(channelUrl: String): Boolean

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: SubscriptionEntity)

  @Query("DELETE FROM subscriptions WHERE channelUrl = :channelUrl")
  suspend fun deleteByUrl(channelUrl: String)
}

@Dao
interface HistoryDao {
  @Query("SELECT * FROM watch_history ORDER BY watchedAtMs DESC LIMIT 100")
  fun observeRecent(): Flow<List<WatchHistoryEntity>>

  @Query("SELECT * FROM watch_history WHERE videoId = :videoId LIMIT 1")
  suspend fun getById(videoId: String): WatchHistoryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: WatchHistoryEntity)

  @Query("UPDATE watch_history SET positionMs = :positionMs, watchedAtMs = :watchedAtMs WHERE videoId = :videoId")
  suspend fun updatePosition(videoId: String, positionMs: Long, watchedAtMs: Long)

  @Query("DELETE FROM watch_history WHERE videoId = :videoId")
  suspend fun deleteById(videoId: String)

  @Query("DELETE FROM watch_history")
  suspend fun clearAll()
}

@Dao
interface SearchHistoryDao {
  @Query("SELECT * FROM search_history ORDER BY searchedAtMs DESC LIMIT 20")
  fun observeRecent(): Flow<List<SearchHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: SearchHistoryEntity)

  @Query("DELETE FROM search_history WHERE query = :query")
  suspend fun deleteByQuery(query: String)

  @Query("DELETE FROM search_history")
  suspend fun clearAll()
}
