package com.opentube.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.opentube.app.data.model.DownloadMediaType
import com.opentube.app.data.model.DownloadStatus

@Entity(tableName = "downloaded_videos")
data class DownloadedVideoEntity(
  @PrimaryKey val videoId: String,
  val videoUrl: String,
  val title: String,
  val channelName: String,
  val channelUrl: String,
  val durationSeconds: Long,
  val qualityLabel: String,
  val targetHeight: Int,
  val mediaType: String,
  val filePath: String,
  val thumbnailPath: String,
  val status: String,
  val progressPercent: Int,
  val downloadedBytes: Long,
  val totalBytes: Long,
  val fileSizeBytes: Long,
  val errorMessage: String? = null,
  val createdAtMs: Long = System.currentTimeMillis(),
  val lastPlayedPositionMs: Long = 0L,
) {
  fun statusEnum(): DownloadStatus =
    runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.FAILED)

  fun mediaTypeEnum(): DownloadMediaType =
    runCatching { DownloadMediaType.valueOf(mediaType) }.getOrDefault(DownloadMediaType.VIDEO_MP4)
}

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
  @PrimaryKey val channelUrl: String,
  val channelName: String,
  val avatarUrl: String?,
  val subscriberCount: Long,
  val subscribedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
  @PrimaryKey val videoId: String,
  val videoUrl: String,
  val title: String,
  val channelName: String,
  val channelUrl: String,
  val thumbnailUrl: String?,
  val durationSeconds: Long,
  val positionMs: Long,
  val watchedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
  @PrimaryKey val query: String,
  val searchedAtMs: Long = System.currentTimeMillis(),
)
