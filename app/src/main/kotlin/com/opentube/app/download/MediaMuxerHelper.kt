package com.opentube.app.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

object MediaMuxerHelper {

  fun mux(
    videoFile: File,
    audioFile: File,
    outputFile: File,
    onProgress: (Float) -> Unit = {},
    isCancelled: () -> Boolean = { false },
  ) {
    val videoExtractor = MediaExtractor()
    val audioExtractor = MediaExtractor()
    var muxer: MediaMuxer? = null
    var muxerStarted = false

    try {
      videoExtractor.setDataSource(videoFile.absolutePath)
      audioExtractor.setDataSource(audioFile.absolutePath)

      val (videoSourceTrack, videoFormat) = selectTrack(videoExtractor, "video/")
        ?: throw IOException("No video track found in ${videoFile.name}")
      val (audioSourceTrack, audioFormat) = selectTrack(audioExtractor, "audio/")
        ?: throw IOException("No audio track found in ${audioFile.name}")

      videoExtractor.selectTrack(videoSourceTrack)
      audioExtractor.selectTrack(audioSourceTrack)

      val outputFormat = if (outputFile.extension.equals("webm", ignoreCase = true)) {
        MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
      } else {
        MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
      }

      outputFile.parentFile?.mkdirs()
      muxer = MediaMuxer(outputFile.absolutePath, outputFormat)
      val outVideoTrack = muxer.addTrack(videoFormat)
      val outAudioTrack = muxer.addTrack(audioFormat)
      muxer.start()
      muxerStarted = true

      val videoMax = readIntOrDefault(videoFormat, MediaFormat.KEY_MAX_INPUT_SIZE, 1024 * 1024)
      val audioMax = readIntOrDefault(audioFormat, MediaFormat.KEY_MAX_INPUT_SIZE, 256 * 1024)
      val bufferSize = maxOf(videoMax, audioMax, 2 * 1024 * 1024)
      val buffer = ByteBuffer.allocateDirect(bufferSize)
      val bufferInfo = MediaCodec.BufferInfo()

      val totalDurationUs = maxOf(
        readLongOrDefault(videoFormat, MediaFormat.KEY_DURATION, 0L),
        readLongOrDefault(audioFormat, MediaFormat.KEY_DURATION, 0L),
      )

      var videoDone = false
      var audioDone = false
      var samplesWritten = 0
      var lastReportedPercent = -1

      while (!videoDone || !audioDone) {
        if (isCancelled()) {
          throw InterruptedException("Muxing cancelled")
        }

        val videoTime = if (!videoDone) videoExtractor.sampleTime else Long.MAX_VALUE
        val audioTime = if (!audioDone) audioExtractor.sampleTime else Long.MAX_VALUE

        if (videoTime < 0L) videoDone = true
        if (audioTime < 0L) audioDone = true
        if (videoDone && audioDone) break

        val writeVideo = !videoDone && (audioDone || videoTime <= audioTime)
        val extractor = if (writeVideo) videoExtractor else audioExtractor
        val targetTrack = if (writeVideo) outVideoTrack else outAudioTrack

        buffer.clear()
        val sampleSize = extractor.readSampleData(buffer, 0)
        if (sampleSize < 0) {
          if (writeVideo) videoDone = true else audioDone = true
          continue
        }

        val sampleTimeUs = extractor.sampleTime.coerceAtLeast(0L)
        val extractorFlags = extractor.sampleFlags
        var codecFlags = 0
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
          codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }

        bufferInfo.offset = 0
        bufferInfo.size = sampleSize
        bufferInfo.presentationTimeUs = sampleTimeUs
        bufferInfo.flags = codecFlags

        muxer.writeSampleData(targetTrack, buffer, bufferInfo)
        extractor.advance()
        samplesWritten++

        if (totalDurationUs > 0L && samplesWritten % 120 == 0) {
          val pct = ((sampleTimeUs * 100L) / totalDurationUs).toInt().coerceIn(0, 100)
          if (pct != lastReportedPercent) {
            lastReportedPercent = pct
            onProgress(pct / 100f)
          }
        }
      }

      if (samplesWritten == 0) {
        throw IOException("Zero media samples written during muxing")
      }
      onProgress(1f)
    } finally {
      runCatching { videoExtractor.release() }
      runCatching { audioExtractor.release() }
      if (muxer != null) {
        if (muxerStarted) {
          runCatching { muxer.stop() }
        }
        runCatching { muxer.release() }
      }
    }
  }

  private fun selectTrack(extractor: MediaExtractor, mimePrefix: String): Pair<Int, MediaFormat>? {
    for (i in 0 until extractor.trackCount) {
      val format = extractor.getTrackFormat(i)
      val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
      if (mime.startsWith(mimePrefix)) {
        return i to format
      }
    }
    return null
  }

  private fun readIntOrDefault(format: MediaFormat, key: String, default: Int): Int {
    return if (format.containsKey(key)) format.getInteger(key) else default
  }

  private fun readLongOrDefault(format: MediaFormat, key: String, default: Long): Long {
    return if (format.containsKey(key)) format.getLong(key) else default
  }
}
