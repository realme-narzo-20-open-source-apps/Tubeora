package com.opentube.app.data.network

import com.opentube.app.core.DeviceProfile
import com.opentube.app.data.model.AudioOption
import com.opentube.app.data.model.StreamOption

data class SelectedPlaybackPair(
  val videoStream: StreamOption?,
  val audioStream: AudioOption?,
  val isProgressiveMuxed: Boolean,
)

data class SelectedDownloadPlan(
  val videoStream: StreamOption?,
  val audioStream: AudioOption?,
  val isProgressiveMuxed: Boolean,
  val outputExtension: String,
  val qualityLabel: String,
  val estimatedBytes: Long,
)

object StreamSelector {

  fun isAv1Codec(codec: String, mimeType: String): Boolean {
    val c = codec.lowercase()
    val m = mimeType.lowercase()
    return c.contains("av01") || c.contains("av1") || m.contains("av01") || m.contains("av1")
  }

  fun isAvcCodec(codec: String, mimeType: String): Boolean {
    val c = codec.lowercase()
    val m = mimeType.lowercase()
    return c.contains("avc") || c.contains("h264") || m.contains("mp4") && !isAv1Codec(codec, mimeType) && !c.contains("vp9") && !c.contains("hev") && !c.contains("hvc")
  }

  fun isVp9Codec(codec: String, mimeType: String): Boolean {
    val c = codec.lowercase()
    return c.contains("vp9") || c.contains("vp09") || mimeType.lowercase().contains("vp9")
  }

  fun isMp4ContainerVideo(stream: StreamOption): Boolean {
    return stream.mimeType.lowercase().contains("mp4") && !isAv1Codec(stream.codec, stream.mimeType)
  }

  fun isM4aAudio(audio: AudioOption): Boolean {
    val m = audio.mimeType.lowercase()
    val c = audio.codec.lowercase()
    return m.contains("mp4") || m.contains("m4a") || c.contains("mp4a") || c.contains("aac")
  }

  fun isWebmAudio(audio: AudioOption): Boolean {
    val m = audio.mimeType.lowercase()
    val c = audio.codec.lowercase()
    return m.contains("webm") || c.contains("opus") || c.contains("vorbis")
  }

  fun selectPlaybackStreams(
    videoStreams: List<StreamOption>,
    muxedStreams: List<StreamOption>,
    audioStreams: List<AudioOption>,
    targetMaxHeight: Int,
    profile: DeviceProfile,
  ): SelectedPlaybackPair {
    if (targetMaxHeight <= 0) {
      val bestAudio = selectBestAudio(audioStreams, preferM4a = true)
      return SelectedPlaybackPair(videoStream = null, audioStream = bestAudio, isProgressiveMuxed = false)
    }

    val bestAudio = selectBestAudio(audioStreams, preferM4a = true)

    // Filter adaptive video streams according to hardware codec profile
    val candidates = filterByHardwarePolicy(videoStreams, profile)
    if (candidates.isNotEmpty() && bestAudio != null) {
      val picked = pickClosestStream(candidates, targetMaxHeight, profile.preferHardwareAvc, profile.isLowOrMidRamProfile)
      // If a muxed stream has the exact same height and we only want <= 360p, muxed avoids dual HTTP connections
      val matchingMuxed = filterByHardwarePolicy(muxedStreams, profile)
        .firstOrNull { it.height == picked.height && picked.height <= 360 }
      if (matchingMuxed != null) {
        return SelectedPlaybackPair(matchingMuxed, null, isProgressiveMuxed = true)
      }
      return SelectedPlaybackPair(picked, bestAudio, isProgressiveMuxed = false)
    }

    val fallbackMuxed = filterByHardwarePolicy(muxedStreams, profile)
    if (fallbackMuxed.isNotEmpty()) {
      val pickedMuxed = pickClosestStream(fallbackMuxed, targetMaxHeight, profile.preferHardwareAvc, profile.isLowOrMidRamProfile)
      return SelectedPlaybackPair(pickedMuxed, null, isProgressiveMuxed = true)
    }

    return SelectedPlaybackPair(null, bestAudio, isProgressiveMuxed = false)
  }

  fun selectDownloadPlan(
    videoStreams: List<StreamOption>,
    muxedStreams: List<StreamOption>,
    audioStreams: List<AudioOption>,
    targetHeight: Int,
    audioOnly: Boolean,
    profile: DeviceProfile,
  ): SelectedDownloadPlan? {
    if (audioOnly || targetHeight <= 0) {
      val m4a = selectBestAudio(audioStreams, preferM4a = true) ?: return null
      val ext = if (isM4aAudio(m4a)) "m4a" else "webm"
      return SelectedDownloadPlan(
        videoStream = null,
        audioStream = m4a,
        isProgressiveMuxed = false,
        outputExtension = ext,
        qualityLabel = "Audio ${m4a.bitrate}kbps",
        estimatedBytes = m4a.contentLengthBytes.coerceAtLeast(0L),
      )
    }

    // Prefer MP4 (AVC/HEVC video + AAC m4a audio) for fast lossless Android MediaMuxer
    val mp4Videos = filterByHardwarePolicy(videoStreams, profile).filter { isMp4ContainerVideo(it) }
    val m4aAudio = audioStreams.filter { isM4aAudio(it) }.maxByOrNull { it.bitrate }

    if (mp4Videos.isNotEmpty() && m4aAudio != null) {
      val pickedVideo = pickClosestStream(mp4Videos, targetHeight, preferAvc = true)
      val exactMuxedMp4 = muxedStreams
        .filter { isMp4ContainerVideo(it) && it.height == pickedVideo.height }
        .maxByOrNull { it.bitrate }
      if (exactMuxedMp4 != null && targetHeight <= 360) {
        return SelectedDownloadPlan(
          videoStream = exactMuxedMp4,
          audioStream = null,
          isProgressiveMuxed = true,
          outputExtension = "mp4",
          qualityLabel = "${exactMuxedMp4.height}p MP4",
          estimatedBytes = exactMuxedMp4.contentLengthBytes.coerceAtLeast(0L),
        )
      }
      val totalEst = (pickedVideo.contentLengthBytes.coerceAtLeast(0L) +
        m4aAudio.contentLengthBytes.coerceAtLeast(0L))
      return SelectedDownloadPlan(
        videoStream = pickedVideo,
        audioStream = m4aAudio,
        isProgressiveMuxed = false,
        outputExtension = "mp4",
        qualityLabel = "${pickedVideo.height}p MP4",
        estimatedBytes = totalEst,
      )
    }

    // Fallback to progressive muxed stream
    val muxed = filterByHardwarePolicy(muxedStreams, profile)
    if (muxed.isNotEmpty()) {
      val pickedMuxed = pickClosestStream(muxed, targetHeight, preferAvc = true)
      return SelectedDownloadPlan(
        videoStream = pickedMuxed,
        audioStream = null,
        isProgressiveMuxed = true,
        outputExtension = "mp4",
        qualityLabel = "${pickedMuxed.height}p MP4",
        estimatedBytes = pickedMuxed.contentLengthBytes.coerceAtLeast(0L),
      )
    }

    // Fallback to WebM (VP9 + Opus/Vorbis) which Android MediaMuxer also supports on API 26+
    val webmVideos = filterByHardwarePolicy(videoStreams, profile).filter { isVp9Codec(it.codec, it.mimeType) }
    val webmAudio = audioStreams.filter { isWebmAudio(it) }.maxByOrNull { it.bitrate }
    if (webmVideos.isNotEmpty() && webmAudio != null) {
      val pickedVideo = pickClosestStream(webmVideos, targetHeight, preferAvc = false)
      val totalEst = (pickedVideo.contentLengthBytes.coerceAtLeast(0L) +
        webmAudio.contentLengthBytes.coerceAtLeast(0L))
      return SelectedDownloadPlan(
        videoStream = pickedVideo,
        audioStream = webmAudio,
        isProgressiveMuxed = false,
        outputExtension = "webm",
        qualityLabel = "${pickedVideo.height}p WebM",
        estimatedBytes = totalEst,
      )
    }

    return null
  }

  fun availableVideoHeights(
    videoStreams: List<StreamOption>,
    muxedStreams: List<StreamOption>,
    profile: DeviceProfile,
  ): List<Int> {
    return (filterByHardwarePolicy(videoStreams, profile) + filterByHardwarePolicy(muxedStreams, profile))
      .map { it.height }
      .filter { it > 0 }
      .distinct()
      .sortedDescending()
  }

  internal fun filterByHardwarePolicy(
    streams: List<StreamOption>,
    profile: DeviceProfile,
  ): List<StreamOption> {
    if (streams.isEmpty()) return emptyList()
    if (!profile.avoidSoftwareAv1) return streams
    val nonAv1 = streams.filterNot { isAv1Codec(it.codec, it.mimeType) }
    return nonAv1.ifEmpty { streams }
  }

  internal fun selectBestAudio(
    audioStreams: List<AudioOption>,
    preferM4a: Boolean,
  ): AudioOption? {
    if (audioStreams.isEmpty()) return null
    val comparator = compareBy<AudioOption>(
      { if (preferM4a && isM4aAudio(it)) 1 else 0 },
      { if (it.bitrate in 96..192) 1 else 0 },
      { it.bitrate },
    )
    return audioStreams.maxWithOrNull(comparator)
  }

  internal fun pickClosestStream(
    streams: List<StreamOption>,
    targetMaxHeight: Int,
    preferAvc: Boolean,
    capFpsAt1080p: Boolean = false,
  ): StreamOption {
    val underCap = streams.filter { it.height in 1..targetMaxHeight }
    val targetHeight = if (underCap.isNotEmpty()) {
      underCap.maxOf { it.height }
    } else {
      streams.minOf { it.height }
    }

    return streams
      .filter { it.height == targetHeight }
      .maxWithOrNull(
        compareBy<StreamOption>(
          { codecPriorityScore(it, preferAvc) },
          { if (capFpsAt1080p && targetHeight >= 1080) -it.fps else it.fps },
          { it.bitrate },
        ),
      ) ?: streams.first()
  }

  private fun codecPriorityScore(stream: StreamOption, preferAvc: Boolean): Int {
    return when {
      preferAvc && isAvcCodec(stream.codec, stream.mimeType) -> 4
      isVp9Codec(stream.codec, stream.mimeType) -> 3
      isAvcCodec(stream.codec, stream.mimeType) -> 2
      !isAv1Codec(stream.codec, stream.mimeType) -> 1
      else -> 0
    }
  }
}
