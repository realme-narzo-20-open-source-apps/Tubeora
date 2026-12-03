package com.opentube.app.core

import android.content.Context
import com.opentube.app.data.local.AppDatabase
import com.opentube.app.data.local.SettingsStore
import com.opentube.app.data.network.DownloaderImpl
import com.opentube.app.data.network.NewPipeYouTubeService
import com.opentube.app.data.network.SponsorBlockClient
import com.opentube.app.data.network.YouTubeRepository
import com.opentube.app.download.DownloadController
import com.opentube.app.player.PlayerController
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
  private val appContext = context.applicationContext

  val deviceProfile: DeviceProfile = DeviceOptimizer.inspect(appContext)
  val settingsStore: SettingsStore = SettingsStore(appContext)
  val database: AppDatabase = AppDatabase.build(appContext)

  val okHttpClient: OkHttpClient = OkHttpClient.Builder()
    .connectionPool(ConnectionPool(6, 2, TimeUnit.MINUTES))
    .connectTimeout(12, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()

  val downloaderImpl: DownloaderImpl = DownloaderImpl(okHttpClient)
  val youTubeRepository: YouTubeRepository = NewPipeYouTubeService(deviceProfile, settingsStore)
  val sponsorBlockClient: SponsorBlockClient = SponsorBlockClient(okHttpClient)

  val downloadController: DownloadController = DownloadController(
    context = appContext,
    downloadDao = database.downloadDao(),
    settingsStore = settingsStore,
  )

  val playerController: PlayerController = PlayerController(
    context = appContext,
    deviceProfile = deviceProfile,
    settingsStore = settingsStore,
    historyDao = database.historyDao(),
    downloadDao = database.downloadDao(),
  )
}
