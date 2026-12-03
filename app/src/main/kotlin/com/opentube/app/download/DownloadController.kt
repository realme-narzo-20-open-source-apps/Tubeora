package com.opentube.app.download

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.opentube.app.data.local.DownloadDao
import com.opentube.app.data.local.DownloadedVideoEntity
import com.opentube.app.data.local.SettingsStore
import com.opentube.app.data.model.DownloadMediaType
import com.opentube.app.data.model.DownloadStatus
import com.opentube.app.data.model.VideoSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class DownloadController(
  private val context: Context,
  private val downloadDao: DownloadDao,
  private val settingsStore: SettingsStore,
) {
  private val workManager = WorkManager.getInstance(context.applicationContext)

  fun observeDownloads(): Flow<List<DownloadedVideoEntity>> = downloadDao.observeAll()

  fun observeCompletedDownloads(): Flow<List<DownloadedVideoEntity>> = downloadDao.observeCompleted()

  fun observeByVideoId(videoId: String): Flow<DownloadedVideoEntity?> = downloadDao.observeById(videoId)

  suspend fun getCompletedDownload(videoId: String): DownloadedVideoEntity? {
    val item = downloadDao.getById(videoId) ?: return null
    if (item.statusEnum() == DownloadStatus.COMPLETED && File(item.filePath).exists()) {
      return item
    }
    return null
  }

  suspend fun enqueueDownload(
    video: VideoSummary,
    targetHeight: Int,
    audioOnly: Boolean,
    qualityLabel: String,
    estimatedBytes: Long,
  ) {
    val existing = downloadDao.getById(video.id)
    if (existing != null && existing.statusEnum() == DownloadStatus.COMPLETED && File(existing.filePath).exists()) {
      return
    }

    val mediaType = if (audioOnly) DownloadMediaType.AUDIO_M4A else DownloadMediaType.VIDEO_MP4
    val entity = DownloadedVideoEntity(
      videoId = video.id,
      videoUrl = video.url,
      title = video.title,
      channelName = video.channelName,
      channelUrl = video.channelUrl,
      durationSeconds = video.durationSeconds,
      qualityLabel = qualityLabel,
      targetHeight = targetHeight,
      mediaType = mediaType.name,
      filePath = existing?.filePath ?: "",
      thumbnailPath = existing?.thumbnailPath ?: "",
      status = DownloadStatus.QUEUED.name,
      progressPercent = existing?.progressPercent ?: 0,
      downloadedBytes = existing?.downloadedBytes ?: 0L,
      totalBytes = estimatedBytes,
      fileSizeBytes = 0L,
      errorMessage = null,
      createdAtMs = existing?.createdAtMs ?: System.currentTimeMillis(),
      lastPlayedPositionMs = existing?.lastPlayedPositionMs ?: 0L,
    )
    downloadDao.upsert(entity)
    scheduleWork(video.id, video.url, video.title, targetHeight, audioOnly, video.thumbnailUrl)
  }

  suspend fun pauseDownload(videoId: String) {
    val item = downloadDao.getById(videoId) ?: return
    downloadDao.updateProgress(
      videoId = videoId,
      status = DownloadStatus.PAUSED.name,
      progressPercent = item.progressPercent,
      downloadedBytes = item.downloadedBytes,
      totalBytes = item.totalBytes,
      errorMessage = null,
    )
    workManager.cancelUniqueWork(uniqueWorkName(videoId))
  }

  suspend fun resumeDownload(videoId: String) {
    val item = downloadDao.getById(videoId) ?: return
    val audioOnly = item.mediaTypeEnum() == DownloadMediaType.AUDIO_M4A
    downloadDao.updateProgress(
      videoId = videoId,
      status = DownloadStatus.QUEUED.name,
      progressPercent = item.progressPercent,
      downloadedBytes = item.downloadedBytes,
      totalBytes = item.totalBytes,
      errorMessage = null,
    )
    scheduleWork(
      videoId = item.videoId,
      videoUrl = item.videoUrl,
      title = item.title,
      targetHeight = item.targetHeight,
      audioOnly = audioOnly,
      thumbnailUrl = null,
    )
  }

  suspend fun deleteDownload(videoId: String) = withContext(Dispatchers.IO) {
    workManager.cancelUniqueWork(uniqueWorkName(videoId))
    val item = downloadDao.getById(videoId)
    if (item != null) {
      if (item.filePath.isNotBlank()) runCatching { File(item.filePath).delete() }
      if (item.thumbnailPath.isNotBlank()) runCatching { File(item.thumbnailPath).delete() }
    }
    runCatching { File(context.filesDir, "offline_tmp/$videoId").deleteRecursively() }
    downloadDao.deleteById(videoId)
  }

  suspend fun exportToSharedStorage(videoId: String): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val item = downloadDao.getById(videoId) ?: error("Download not found")
      val source = File(item.filePath)
      require(source.exists()) { "Downloaded file not found on disk" }
      val isAudio = item.mediaTypeEnum() == DownloadMediaType.AUDIO_M4A
      val ext = source.extension.ifBlank { if (isAudio) "m4a" else "mp4" }
      val sanitizedTitle = item.title.replace(Regex("[^a-zA-Z0-9._ -]"), "_").take(60).trim()
      val displayName = "${sanitizedTitle.ifBlank { videoId }}.$ext"
      val mime = when (ext.lowercase()) {
        "m4a" -> "audio/mp4"
        "webm" -> if (isAudio) "audio/webm" else "video/webm"
        else -> "video/mp4"
      }

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val collection = if (isAudio) {
          MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
          MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val relDir = if (isAudio) "${Environment.DIRECTORY_MUSIC}/Tubeora" else "${Environment.DIRECTORY_MOVIES}/Tubeora"
        val values = ContentValues().apply {
          put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
          put(MediaStore.MediaColumns.MIME_TYPE, mime)
          put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
          put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: error("Could not create MediaStore entry")
        resolver.openOutputStream(uri)?.use { out ->
          source.inputStream().use { input -> input.copyTo(out) }
        } ?: error("Failed to open output stream")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        "Saved to $relDir/$displayName"
      } else {
        val publicDir = File(
          Environment.getExternalStoragePublicDirectory(
            if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES,
          ),
          "Tubeora",
        ).apply { mkdirs() }
        val dest = File(publicDir, displayName)
        source.copyTo(dest, overwrite = true)
        "Saved to ${dest.absolutePath}"
      }
    }
  }

  private fun scheduleWork(
    videoId: String,
    videoUrl: String,
    title: String,
    targetHeight: Int,
    audioOnly: Boolean,
    thumbnailUrl: String?,
  ) {
    val wifiOnly = settingsStore.settings.value.wifiOnlyDownloads
    val constraints = Constraints.Builder()
      .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
      .build()

    val data = Data.Builder()
      .putString(VideoDownloadWorker.KEY_VIDEO_ID, videoId)
      .putString(VideoDownloadWorker.KEY_VIDEO_URL, videoUrl)
      .putString(VideoDownloadWorker.KEY_TITLE, title)
      .putInt(VideoDownloadWorker.KEY_TARGET_HEIGHT, targetHeight)
      .putBoolean(VideoDownloadWorker.KEY_AUDIO_ONLY, audioOnly)
      .apply { if (!thumbnailUrl.isNullOrBlank()) putString(VideoDownloadWorker.KEY_THUMBNAIL_URL, thumbnailUrl) }
      .build()

    val request = OneTimeWorkRequestBuilder<VideoDownloadWorker>()
      .setConstraints(constraints)
      .setInputData(data)
      .addTag("download_$videoId")
      .build()

    workManager.enqueueUniqueWork(
      uniqueWorkName(videoId),
      ExistingWorkPolicy.REPLACE,
      request,
    )
  }

  private fun uniqueWorkName(videoId: String) = "opentube_dl_$videoId"
}
