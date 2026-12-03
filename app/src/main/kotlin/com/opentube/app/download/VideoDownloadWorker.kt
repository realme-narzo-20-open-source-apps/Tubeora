package com.opentube.app.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.opentube.app.MainActivity
import com.opentube.app.OpenTubeApp
import com.opentube.app.data.model.DownloadStatus
import com.opentube.app.data.network.StreamSelector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class VideoDownloadWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  private val notificationManager =
    appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

  override suspend fun getForegroundInfo(): ForegroundInfo {
    val title = inputData.getString(KEY_TITLE) ?: "Tubeora download"
    val videoId = inputData.getString(KEY_VIDEO_ID) ?: "video"
    return buildForegroundInfo(videoId, title, 0, "Preparing download…")
  }

  override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
    val videoId = inputData.getString(KEY_VIDEO_ID) ?: return@withContext Result.failure()
    val videoUrl = inputData.getString(KEY_VIDEO_URL) ?: return@withContext Result.failure()
    val title = inputData.getString(KEY_TITLE) ?: "Video"
    val targetHeight = inputData.getInt(KEY_TARGET_HEIGHT, 720)
    val audioOnly = inputData.getBoolean(KEY_AUDIO_ONLY, false)
    val thumbnailUrl = inputData.getString(KEY_THUMBNAIL_URL)

    val container = (applicationContext as OpenTubeApp).container
    val dao = container.database.downloadDao()

    ensureChannels()
    try {
      setForeground(buildForegroundInfo(videoId, title, 0, "Fetching streams…"))
    } catch (_: Throwable) {
      // Foreground start might be deferred in rare test contexts; continue safely.
    }

    val tmpDir = File(applicationContext.filesDir, "offline_tmp/$videoId").apply { mkdirs() }
    val mediaDir = File(applicationContext.filesDir, "offline_media").apply { mkdirs() }
    val thumbDir = File(applicationContext.filesDir, "offline_thumbs").apply { mkdirs() }

    try {
      dao.updateProgress(videoId, DownloadStatus.DOWNLOADING.name, 1, 0L, 0L, null)

      val details = container.youTubeRepository.getVideoDetails(videoUrl).getOrElse { err ->
        throw IOException(err.message ?: "Failed to resolve video streams", err)
      }

      val thumbFile = File(thumbDir, "$videoId.jpg")
      if (!thumbFile.exists() && !thumbnailUrl.isNullOrBlank()) {
        downloadThumbnailQuietly(container.okHttpClient, thumbnailUrl, thumbFile)
        val current = dao.getById(videoId)
        if (current != null && current.thumbnailPath != thumbFile.absolutePath && thumbFile.exists()) {
          dao.upsert(current.copy(thumbnailPath = thumbFile.absolutePath))
        }
      }

      val plan = StreamSelector.selectDownloadPlan(
        videoStreams = details.videoStreams,
        muxedStreams = details.muxedStreams,
        audioStreams = details.audioStreams,
        targetHeight = targetHeight,
        audioOnly = audioOnly,
        profile = container.deviceProfile,
      ) ?: throw IOException("No downloadable streams available for this video")

      val finalFile = File(mediaDir, "$videoId.${plan.outputExtension}")
      val stagingOut = File(tmpDir, "staged.${plan.outputExtension}")
      var lastNotifyMs = 0L
      var lastPct = -1

      suspend fun reportProgress(status: DownloadStatus, pct: Int, doneBytes: Long, totalBytes: Long, detail: String) {
        val now = System.currentTimeMillis()
        if (pct != lastPct && (now - lastNotifyMs >= 350L || pct == 100 || pct <= 2)) {
          lastNotifyMs = now
          lastPct = pct
          dao.updateProgress(videoId, status.name, pct.coerceIn(0, 100), doneBytes, totalBytes, null)
          runCatching { setForeground(buildForegroundInfo(videoId, title, pct, detail)) }
        }
      }

      if (audioOnly || plan.isProgressiveMuxed || plan.audioStream == null || plan.videoStream == null) {
        val singleStreamUrl = if (audioOnly) plan.audioStream?.url else plan.videoStream?.url
        val streamUrl = singleStreamUrl ?: throw IOException("Missing stream URL")
        val partFile = File(tmpDir, "single.part")

        downloadWithResume(
          client = container.okHttpClient,
          url = streamUrl,
          targetFile = partFile,
          isCancelled = { isStopped },
        ) { downloaded, total ->
          val pct = if (total > 0L) ((downloaded * 98L) / total).toInt() else 10
          reportProgress(DownloadStatus.DOWNLOADING, pct, downloaded, total, "Downloading $pct%")
        }

        if (stagingOut.exists()) stagingOut.delete()
        if (!partFile.renameTo(stagingOut)) {
          partFile.copyTo(stagingOut, overwrite = true)
          partFile.delete()
        }
      } else {
        val videoStream = plan.videoStream
        val audioStream = plan.audioStream
        val videoPart = File(tmpDir, "video.part")
        val audioPart = File(tmpDir, "audio.part")

        val estVideo = videoStream.contentLengthBytes.coerceAtLeast(1L)
        val estAudio = audioStream.contentLengthBytes.coerceAtLeast(1L)
        val estCombined = estVideo + estAudio

        var videoDownloaded = 0L
        var videoTotal = estVideo

        downloadWithResume(
          client = container.okHttpClient,
          url = videoStream.url,
          targetFile = videoPart,
          isCancelled = { isStopped },
        ) { downloaded, total ->
          videoDownloaded = downloaded
          if (total > 0L) videoTotal = total
          val pct = if (videoTotal > 0L) ((downloaded * 75L) / videoTotal).toInt() else 15
          reportProgress(
            DownloadStatus.DOWNLOADING,
            pct.coerceIn(1, 75),
            downloaded,
            maxOf(estCombined, videoTotal),
            "Downloading video $pct%",
          )
        }

        downloadWithResume(
          client = container.okHttpClient,
          url = audioStream.url,
          targetFile = audioPart,
          isCancelled = { isStopped },
        ) { downloaded, total ->
          val audioTotal = if (total > 0L) total else estAudio
          val pct = 75 + if (audioTotal > 0L) ((downloaded * 15L) / audioTotal).toInt() else 5
          reportProgress(
            DownloadStatus.DOWNLOADING,
            pct.coerceIn(75, 90),
            videoDownloaded + downloaded,
            videoTotal + audioTotal,
            "Downloading audio $pct%",
          )
        }

        dao.updateProgress(videoId, DownloadStatus.MUXING.name, 91, estCombined, estCombined, null)
        runCatching { setForeground(buildForegroundInfo(videoId, title, 91, "Merging video & audio…")) }

        if (stagingOut.exists()) stagingOut.delete()
        MediaMuxerHelper.mux(
          videoFile = videoPart,
          audioFile = audioPart,
          outputFile = stagingOut,
          onProgress = { ratio ->
            val pct = 91 + (ratio * 9f).toInt()
            // Light synchronous update; DB finalizes right below
            if (pct != lastPct && (System.currentTimeMillis() - lastNotifyMs >= 400L)) {
              lastNotifyMs = System.currentTimeMillis()
              lastPct = pct
              runCatching {
                notificationManager.notify(
                  notificationIdFor(videoId),
                  buildNotification(videoId, title, pct.coerceIn(91, 99), "Finalizing MP4…"),
                )
              }
            }
          },
          isCancelled = { isStopped },
        )
      }

      if (!stagingOut.exists() || stagingOut.length() <= 0L) {
        throw IOException("Output media file missing or empty")
      }
      if (finalFile.exists()) finalFile.delete()
      if (!stagingOut.renameTo(finalFile)) {
        stagingOut.copyTo(finalFile, overwrite = true)
      }
      tmpDir.deleteRecursively()

      dao.markCompleted(
        videoId = videoId,
        filePath = finalFile.absolutePath,
        fileSizeBytes = finalFile.length(),
        qualityLabel = plan.qualityLabel,
      )
      postCompletedNotification(videoId, title, plan.qualityLabel)
      Result.success()
    } catch (e: CancellationException) {
      val current = dao.getById(videoId)
      if (current != null && current.statusEnum() != DownloadStatus.PAUSED) {
        dao.updateProgress(videoId, DownloadStatus.PAUSED.name, current.progressPercent, current.downloadedBytes, current.totalBytes, null)
      }
      throw e
    } catch (e: InterruptedException) {
      val current = dao.getById(videoId)
      if (current != null && current.statusEnum() != DownloadStatus.PAUSED) {
        dao.updateProgress(videoId, DownloadStatus.PAUSED.name, current.progressPercent, current.downloadedBytes, current.totalBytes, null)
      }
      Result.failure()
    } catch (e: Throwable) {
      val existing = dao.getById(videoId)
      if (existing != null) {
        dao.updateProgress(
          videoId = videoId,
          status = DownloadStatus.FAILED.name,
          progressPercent = existing.progressPercent,
          downloadedBytes = existing.downloadedBytes,
          totalBytes = existing.totalBytes,
          errorMessage = e.message ?: "Download failed",
        )
      }
      Result.failure()
    }
  }

  private suspend fun downloadWithResume(
    client: okhttp3.OkHttpClient,
    url: String,
    targetFile: File,
    isCancelled: () -> Boolean,
    onProgress: suspend (Long, Long) -> Unit,
  ) {
    val existingSize = if (targetFile.exists()) targetFile.length() else 0L
    val reqBuilder = Request.Builder()
      .url(url)
      .header("User-Agent", com.opentube.app.data.network.DownloaderImpl.DEFAULT_USER_AGENT)
    if (existingSize > 0L) {
      reqBuilder.header("Range", "bytes=$existingSize-")
    }

    client.newCall(reqBuilder.build()).execute().use { response ->
      if (response.code == 416 && existingSize > 0L) {
        // Range not satisfiable -> file is already completely downloaded
        onProgress(existingSize, existingSize)
        return
      }
      if (!response.isSuccessful) {
        throw IOException("HTTP ${response.code} downloading stream")
      }
      val body = response.body ?: throw IOException("Empty stream body")
      val append = response.code == 206 && existingSize > 0L
      val bodyLen = body.contentLength()
      val totalBytes = when {
        append && bodyLen > 0L -> existingSize + bodyLen
        bodyLen > 0L -> bodyLen
        else -> -1L
      }

      var downloaded = if (append) existingSize else 0L
      body.byteStream().use { input ->
        FileOutputStream(targetFile, append).use { output ->
          val buffer = ByteArray(64 * 1024)
          while (true) {
            if (isCancelled()) throw InterruptedException("Cancelled")
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            downloaded += read
            onProgress(downloaded, totalBytes)
          }
          output.flush()
        }
      }
      onProgress(downloaded, maxOf(totalBytes, downloaded))
    }
  }

  private fun downloadThumbnailQuietly(
    client: okhttp3.OkHttpClient,
    url: String,
    dest: File,
  ) {
    runCatching {
      val req = Request.Builder().url(url).build()
      client.newCall(req).execute().use { resp ->
        if (resp.isSuccessful) {
          resp.body?.byteStream()?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
          }
        }
      }
    }
  }

  private fun ensureChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val progressChannel = NotificationChannel(
        CHANNEL_PROGRESS,
        "Downloads",
        NotificationManager.IMPORTANCE_LOW,
      )
      val doneChannel = NotificationChannel(
        CHANNEL_DONE,
        "Completed Downloads",
        NotificationManager.IMPORTANCE_DEFAULT,
      )
      notificationManager.createNotificationChannel(progressChannel)
      notificationManager.createNotificationChannel(doneChannel)
    }
  }

  private fun buildForegroundInfo(
    videoId: String,
    title: String,
    progressPercent: Int,
    statusText: String,
  ): ForegroundInfo {
    val notification = buildNotification(videoId, title, progressPercent, statusText)
    val id = notificationIdFor(videoId)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } else {
      ForegroundInfo(id, notification)
    }
  }

  private fun buildNotification(
    videoId: String,
    title: String,
    progressPercent: Int,
    statusText: String,
  ) = NotificationCompat.Builder(applicationContext, CHANNEL_PROGRESS)
    .setSmallIcon(android.R.drawable.stat_sys_download)
    .setContentTitle(title)
    .setContentText(statusText)
    .setOnlyAlertOnce(true)
    .setOngoing(true)
    .setProgress(100, progressPercent.coerceIn(0, 100), progressPercent <= 0)
    .addAction(
      android.R.drawable.ic_menu_close_clear_cancel,
      "Pause",
      WorkManager.getInstance(applicationContext).createCancelPendingIntent(id),
    )
    .build()

  private fun postCompletedNotification(videoId: String, title: String, qualityLabel: String) {
    val intent = Intent(applicationContext, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(EXTRA_OPEN_DOWNLOADS, true)
    }
    val pendingIntent = PendingIntent.getActivity(
      applicationContext,
      videoId.hashCode(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(applicationContext, CHANNEL_DONE)
      .setSmallIcon(android.R.drawable.stat_sys_download_done)
      .setContentTitle("Download complete")
      .setContentText("$title · $qualityLabel")
      .setAutoCancel(true)
      .setContentIntent(pendingIntent)
      .build()
    notificationManager.notify(notificationIdFor(videoId) + 10000, notification)
  }

  private fun notificationIdFor(videoId: String): Int = 3000 + (videoId.hashCode() and 0x0FFF)

  companion object {
    const val KEY_VIDEO_ID = "video_id"
    const val KEY_VIDEO_URL = "video_url"
    const val KEY_TITLE = "title"
    const val KEY_TARGET_HEIGHT = "target_height"
    const val KEY_AUDIO_ONLY = "audio_only"
    const val KEY_THUMBNAIL_URL = "thumbnail_url"
    const val EXTRA_OPEN_DOWNLOADS = "open_downloads"
    private const val CHANNEL_PROGRESS = "download_progress"
    private const val CHANNEL_DONE = "download_done"
  }
}
