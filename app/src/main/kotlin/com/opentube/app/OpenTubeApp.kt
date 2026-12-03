package com.opentube.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.opentube.app.core.AppContainer
import org.schabi.newpipe.extractor.NewPipe
import java.io.File

class OpenTubeApp : Application(), ImageLoaderFactory {

  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    NewPipe.init(container.downloaderImpl)
  }

  override fun newImageLoader(): ImageLoader {
    val profile = container.deviceProfile
    return ImageLoader.Builder(this)
      .okHttpClient(container.okHttpClient)
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(profile.coilMemoryCachePercent)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(File(cacheDir, "image_cache"))
          .maxSizeBytes(profile.coilDiskCacheMb * 1024L * 1024L)
          .build()
      }
      .allowHardware(true)
      .crossfade(150)
      .build()
  }
}
