package com.opentube.app.core

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build

data class HardwareCodecSupport(
  val avc: Boolean,
  val hevc: Boolean,
  val vp9: Boolean,
  val av1: Boolean,
)

data class DeviceProfile(
  val deviceModel: String,
  val displayLabel: String,
  val totalRamMb: Long,
  val screenWidthPx: Int,
  val screenHeightPx: Int,
  val codecSupport: HardwareCodecSupport,
  val recommendedMaxHeight: Int,
  val preferHardwareAvc: Boolean,
  val avoidSoftwareAv1: Boolean,
  val exoMinBufferMs: Int,
  val exoMaxBufferMs: Int,
  val exoBufferForPlaybackMs: Int,
  val exoBufferForPlaybackAfterRebufferMs: Int,
  val exoBackBufferMs: Int,
  val exoTargetBufferBytes: Int,
  val coilMemoryCachePercent: Double,
  val coilDiskCacheMb: Long,
  val isLowOrMidRamProfile: Boolean,
)

object DeviceOptimizer {

  fun inspect(context: Context): DeviceProfile {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    val totalRamMb = if (memInfo.totalMem > 0L) memInfo.totalMem / (1024L * 1024L) else 4096L

    val metrics = context.resources.displayMetrics
    val widthPx = minOf(metrics.widthPixels, metrics.heightPixels)
    val heightPx = maxOf(metrics.widthPixels, metrics.heightPixels)

    val codecSupport = detectHardwareCodecs()
    return buildDeviceProfile(
      model = Build.MODEL.orEmpty(),
      hardware = Build.HARDWARE.orEmpty(),
      totalRamMb = totalRamMb,
      screenWidthPx = widthPx,
      screenHeightPx = heightPx,
      codecSupport = codecSupport,
    )
  }

  fun buildDeviceProfile(
    model: String,
    hardware: String,
    totalRamMb: Long,
    screenWidthPx: Int,
    screenHeightPx: Int,
    codecSupport: HardwareCodecSupport,
  ): DeviceProfile {
    val isNarzo20 = model.equals("RMX2193", ignoreCase = true) ||
      hardware.contains("mt6768", ignoreCase = true) ||
      hardware.contains("mt6769", ignoreCase = true)
    val isLowOrMidRam = totalRamMb <= 4608L
    val isHdDisplay = screenWidthPx <= 760

    val recommendedMaxHeight = when {
      isNarzo20 || isHdDisplay || isLowOrMidRam -> 720
      else -> 1080
    }

    val displayLabel = when {
      model.equals("RMX2193", ignoreCase = true) -> "Realme Narzo 20 (RMX2193 · Helio G85)"
      model.isNotBlank() -> model
      else -> "Android Device"
    }

    return DeviceProfile(
      deviceModel = model,
      displayLabel = displayLabel,
      totalRamMb = totalRamMb,
      screenWidthPx = screenWidthPx,
      screenHeightPx = screenHeightPx,
      codecSupport = codecSupport,
      recommendedMaxHeight = recommendedMaxHeight,
      preferHardwareAvc = true,
      avoidSoftwareAv1 = !codecSupport.av1,
      exoMinBufferMs = if (isLowOrMidRam) 15_000 else 20_000,
      exoMaxBufferMs = if (isLowOrMidRam) 45_000 else 60_000,
      exoBufferForPlaybackMs = 1_500,
      exoBufferForPlaybackAfterRebufferMs = 3_000,
      exoBackBufferMs = if (isLowOrMidRam) 10_000 else 15_000,
      exoTargetBufferBytes = if (isLowOrMidRam) 24 * 1024 * 1024 else 40 * 1024 * 1024,
      coilMemoryCachePercent = if (isLowOrMidRam) 0.14 else 0.20,
      coilDiskCacheMb = if (isLowOrMidRam) 64L else 128L,
      isLowOrMidRamProfile = isLowOrMidRam,
    )
  }

  fun detectHardwareCodecs(): HardwareCodecSupport {
    return try {
      val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
      var avc = false
      var hevc = false
      var vp9 = false
      var av1 = false

      for (info in codecs) {
        if (info.isEncoder) continue
        if (!isHardwareDecoder(info)) continue
        for (type in info.supportedTypes) {
          when {
            type.equals("video/avc", ignoreCase = true) -> avc = true
            type.equals("video/hevc", ignoreCase = true) -> hevc = true
            type.equals("video/x-vnd.on2.vp9", ignoreCase = true) -> vp9 = true
            type.equals("video/av01", ignoreCase = true) -> av1 = true
          }
        }
      }
      HardwareCodecSupport(avc = avc, hevc = hevc, vp9 = vp9, av1 = av1)
    } catch (_: Throwable) {
      HardwareCodecSupport(avc = true, hevc = true, vp9 = true, av1 = false)
    }
  }

  internal fun isHardwareDecoder(info: MediaCodecInfo): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      return info.isHardwareAccelerated && !info.isSoftwareOnly
    }
    val name = info.name.lowercase()
    return !name.startsWith("omx.google.") &&
      !name.startsWith("c2.android.") &&
      !name.contains(".sw.")
  }
}
