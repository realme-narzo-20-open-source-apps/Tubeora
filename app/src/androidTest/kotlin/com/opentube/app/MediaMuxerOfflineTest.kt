package com.opentube.app

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.opentube.app.download.MediaMuxerHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class MediaMuxerOfflineTest {

  @Test
  fun muxVideoAndAudio_createsPlayableOfflineMp4OnDevice() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val workDir = File(context.cacheDir, "mux_test").apply {
      deleteRecursively()
      mkdirs()
    }
    val videoOnly = File(workDir, "video.mp4")
    val audioOnly = File(workDir, "audio.m4a")
    val muxedOut = File(workDir, "final.mp4")

    encodeSilentAvcMp4(videoOnly)
    encodeSilentAacM4a(audioOnly)

    MediaMuxerHelper.mux(videoOnly, audioOnly, muxedOut)
    assertTrue("Muxed output should exist and be non-empty", muxedOut.exists() && muxedOut.length() > 0L)

    // Verify both tracks exist in output
    val extractor = MediaExtractor()
    var hasVideo = false
    var hasAudio = false
    try {
      extractor.setDataSource(muxedOut.absolutePath)
      for (i in 0 until extractor.trackCount) {
        val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
        if (mime.startsWith("video/")) hasVideo = true
        if (mime.startsWith("audio/")) hasAudio = true
      }
    } finally {
      extractor.release()
    }
    assertTrue("Muxed MP4 must contain video track", hasVideo)
    assertTrue("Muxed MP4 must contain audio track", hasAudio)

    // Verify ExoPlayer can prepare and reach STATE_READY completely offline
    val readyLatch = CountDownLatch(1)
    var playerError: Throwable? = null
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val player = ExoPlayer.Builder(context).build()
      player.addListener(
        object : Player.Listener {
          override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
              readyLatch.countDown()
            }
          }

          override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            playerError = error
            readyLatch.countDown()
          }
        },
      )
      player.setMediaItem(MediaItem.fromUri(Uri.fromFile(muxedOut)))
      player.prepare()
    }
    assertTrue("ExoPlayer did not reach READY in time", readyLatch.await(10, TimeUnit.SECONDS))
    assertEquals(null, playerError)
    workDir.deleteRecursively()
  }

  private fun encodeSilentAvcMp4(outFile: File) {
    val width = 160
    val height = 120
    val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
      setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
      setInteger(MediaFormat.KEY_BIT_RATE, 250_000)
      setInteger(MediaFormat.KEY_FRAME_RATE, 15)
      setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }
    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var trackIndex = -1
    var muxerStarted = false

    try {
      codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
      codec.start()
      val info = MediaCodec.BufferInfo()
      val yuvSize = width * height * 3 / 2
      val yuvData = ByteArray(yuvSize) { 0x40 }

      var inputDone = false
      var framesFed = 0
      var outputDone = false
      while (!outputDone) {
        if (!inputDone) {
          val inIdx = codec.dequeueInputBuffer(10_000)
          if (inIdx >= 0) {
            val inBuf = codec.getInputBuffer(inIdx)!!
            inBuf.clear()
            if (framesFed < 10) {
              inBuf.put(yuvData, 0, minOf(yuvData.size, inBuf.capacity()))
              val pts = framesFed * (1_000_000L / 15L)
              codec.queueInputBuffer(inIdx, 0, yuvSize, pts, 0)
              framesFed++
            } else {
              codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
              inputDone = true
            }
          }
        }
        val outIdx = codec.dequeueOutputBuffer(info, 10_000)
        when {
          outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            trackIndex = muxer.addTrack(codec.outputFormat)
            muxer.start()
            muxerStarted = true
          }
          outIdx >= 0 -> {
            val outBuf = codec.getOutputBuffer(outIdx)!!
            if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted) {
              outBuf.position(info.offset)
              outBuf.limit(info.offset + info.size)
              muxer.writeSampleData(trackIndex, outBuf, info)
            }
            codec.releaseOutputBuffer(outIdx, false)
            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              outputDone = true
            }
          }
        }
      }
    } finally {
      runCatching { codec.stop() }
      runCatching { codec.release() }
      if (muxerStarted) runCatching { muxer.stop() }
      runCatching { muxer.release() }
    }
  }

  private fun encodeSilentAacM4a(outFile: File) {
    val sampleRate = 44100
    val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
      setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
      setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
      setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 8192)
    }
    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var trackIndex = -1
    var muxerStarted = false

    try {
      codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
      codec.start()
      val info = MediaCodec.BufferInfo()
      val pcmFrameBytes = 2048
      val silentPcm = ByteArray(pcmFrameBytes)

      var inputDone = false
      var framesFed = 0
      var outputDone = false
      while (!outputDone) {
        if (!inputDone) {
          val inIdx = codec.dequeueInputBuffer(10_000)
          if (inIdx >= 0) {
            val inBuf = codec.getInputBuffer(inIdx)!!
            inBuf.clear()
            if (framesFed < 15) {
              inBuf.put(silentPcm)
              val pts = framesFed * 1024L * 1_000_000L / sampleRate
              codec.queueInputBuffer(inIdx, 0, pcmFrameBytes, pts, 0)
              framesFed++
            } else {
              codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
              inputDone = true
            }
          }
        }
        val outIdx = codec.dequeueOutputBuffer(info, 10_000)
        when {
          outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            trackIndex = muxer.addTrack(codec.outputFormat)
            muxer.start()
            muxerStarted = true
          }
          outIdx >= 0 -> {
            val outBuf: ByteBuffer = codec.getOutputBuffer(outIdx)!!
            if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted) {
              outBuf.position(info.offset)
              outBuf.limit(info.offset + info.size)
              muxer.writeSampleData(trackIndex, outBuf, info)
            }
            codec.releaseOutputBuffer(outIdx, false)
            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              outputDone = true
            }
          }
        }
      }
    } finally {
      runCatching { codec.stop() }
      runCatching { codec.release() }
      if (muxerStarted) runCatching { muxer.stop() }
      runCatching { muxer.release() }
    }
  }
}
