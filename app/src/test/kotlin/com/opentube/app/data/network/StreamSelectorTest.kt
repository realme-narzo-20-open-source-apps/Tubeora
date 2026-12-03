package com.opentube.app.data.network

import com.opentube.app.core.DeviceOptimizer
import com.opentube.app.core.HardwareCodecSupport
import com.opentube.app.data.model.AudioOption
import com.opentube.app.data.model.StreamOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamSelectorTest {

  private val narzoProfile = DeviceOptimizer.buildDeviceProfile(
    model = "RMX2193",
    hardware = "mt6768",
    totalRamMb = 3776L,
    screenWidthPx = 720,
    screenHeightPx = 1600,
    codecSupport = HardwareCodecSupport(avc = true, hevc = true, vp9 = true, av1 = false),
  )

  private val sampleAudio = listOf(
    AudioOption("https://example.com/opus160", 160, "audio/webm", "opus", 4_000_000L),
    AudioOption("https://example.com/m4a128", 128, "audio/mp4", "mp4a.40.2", 3_200_000L),
  )

  private val sampleVideos = listOf(
    StreamOption("https://example.com/1080avc", "1080p", 1080, 30, "video/mp4", "avc1.640028", 2_500_000, 40_000_000L, true, true),
    StreamOption("https://example.com/720av1", "720p", 720, 60, "video/mp4", "av01.0.05M.08", 900_000, 14_000_000L, true, false),
    StreamOption("https://example.com/720vp9", "720p", 720, 30, "video/webm", "vp9", 1_100_000, 18_000_000L, true, true),
    StreamOption("https://example.com/720avc", "720p", 720, 30, "video/mp4", "avc1.4d401f", 1_300_000, 22_000_000L, true, true),
    StreamOption("https://example.com/480avc", "480p", 480, 30, "video/mp4", "avc1.4d401e", 700_000, 12_000_000L, true, true),
  )

  private val sampleMuxed = listOf(
    StreamOption("https://example.com/360muxed", "360p", 360, 30, "video/mp4", "avc1.42001E", 450_000, 9_000_000L, false, true),
  )

  @Test
  fun playbackSelection_filtersOutAv1AndPrefersHardwareAvcOnNarzo20() {
    val selected = StreamSelector.selectPlaybackStreams(
      videoStreams = sampleVideos,
      muxedStreams = sampleMuxed,
      audioStreams = sampleAudio,
      targetMaxHeight = 720,
      profile = narzoProfile,
    )

    assertFalse(selected.isProgressiveMuxed)
    assertEquals("https://example.com/720avc", selected.videoStream?.url)
    assertEquals("https://example.com/m4a128", selected.audioStream?.url)
  }

  @Test
  fun playbackSelection_audioOnlyReturnsAudioWithoutVideo() {
    val selected = StreamSelector.selectPlaybackStreams(
      videoStreams = sampleVideos,
      muxedStreams = sampleMuxed,
      audioStreams = sampleAudio,
      targetMaxHeight = 0,
      profile = narzoProfile,
    )

    assertNull(selected.videoStream)
    assertEquals("https://example.com/m4a128", selected.audioStream?.url)
  }

  @Test
  fun downloadPlan_selectsMp4AvcAndM4aAudioForLosslessMuxing() {
    val plan = StreamSelector.selectDownloadPlan(
      videoStreams = sampleVideos,
      muxedStreams = sampleMuxed,
      audioStreams = sampleAudio,
      targetHeight = 720,
      audioOnly = false,
      profile = narzoProfile,
    )

    assertNotNull(plan)
    assertEquals("mp4", plan!!.outputExtension)
    assertEquals("720p MP4", plan.qualityLabel)
    assertFalse(plan.isProgressiveMuxed)
    assertEquals("https://example.com/720avc", plan.videoStream?.url)
    assertEquals("https://example.com/m4a128", plan.audioStream?.url)
    assertEquals(25_200_000L, plan.estimatedBytes)
  }

  @Test
  fun downloadPlan_audioOnlySelectsM4a() {
    val plan = StreamSelector.selectDownloadPlan(
      videoStreams = sampleVideos,
      muxedStreams = sampleMuxed,
      audioStreams = sampleAudio,
      targetHeight = 720,
      audioOnly = true,
      profile = narzoProfile,
    )

    assertNotNull(plan)
    assertEquals("m4a", plan!!.outputExtension)
    assertTrue(plan.qualityLabel.startsWith("Audio"))
    assertNull(plan.videoStream)
    assertEquals("https://example.com/m4a128", plan.audioStream?.url)
  }
}
