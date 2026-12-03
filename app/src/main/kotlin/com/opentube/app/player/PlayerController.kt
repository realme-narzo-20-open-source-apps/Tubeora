package com.opentube.app.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.opentube.app.core.DeviceProfile
import com.opentube.app.data.local.DownloadDao
import com.opentube.app.data.local.HistoryDao
import com.opentube.app.data.local.SettingsStore
import com.opentube.app.data.local.WatchHistoryEntity
import com.opentube.app.data.model.SponsorSegment
import com.opentube.app.data.model.SubtitleOption
import com.opentube.app.data.model.VideoDetails
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.data.network.DownloaderImpl
import com.opentube.app.data.network.StreamSelector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class PlayerUiState(
  val currentVideo: VideoSummary? = null,
  val isOfflinePlayback: Boolean = false,
  val offlineQualityLabel: String? = null,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val positionMs: Long = 0L,
  val bufferedMs: Long = 0L,
  val durationMs: Long = 0L,
  val playbackSpeed: Float = 1.0f,
  val selectedMaxHeight: Int = 720,
  val availableHeights: List<Int> = emptyList(),
  val selectedSubtitle: SubtitleOption? = null,
  val availableSubtitles: List<SubtitleOption> = emptyList(),
  val sponsorSegments: List<SponsorSegment> = emptyList(),
  val lastSkippedMessage: String? = null,
  val errorMessage: String? = null,
  val showMiniPlayer: Boolean = false,
)

@OptIn(UnstableApi::class)
class PlayerController(
  private val context: Context,
  private val deviceProfile: DeviceProfile,
  private val settingsStore: SettingsStore,
  private val historyDao: HistoryDao,
  private val downloadDao: DownloadDao,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var tickerJob: Job? = null
  private var mediaControllerStarted = false
  private var currentDetails: VideoDetails? = null
  private val skippedSegmentUuids = mutableSetOf<String>()

  private val _state = MutableStateFlow(
    PlayerUiState(selectedMaxHeight = deviceProfile.recommendedMaxHeight),
  )
  val state: StateFlow<PlayerUiState> = _state.asStateFlow()

  val exoPlayer: ExoPlayer by lazy {
    val loadControl = DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        deviceProfile.exoMinBufferMs,
        deviceProfile.exoMaxBufferMs,
        deviceProfile.exoBufferForPlaybackMs,
        deviceProfile.exoBufferForPlaybackAfterRebufferMs,
      )
      .setBackBuffer(deviceProfile.exoBackBufferMs, true)
      .setTargetBufferBytes(deviceProfile.exoTargetBufferBytes)
      .setPrioritizeTimeOverSizeThresholds(true)
      .build()

    val renderersFactory = DefaultRenderersFactory(context.applicationContext)
      .setEnableDecoderFallback(true)

    val audioAttributes = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
      .build()

    ExoPlayer.Builder(context.applicationContext, renderersFactory)
      .setLoadControl(loadControl)
      .setAudioAttributes(audioAttributes, true)
      .setHandleAudioBecomingNoisy(true)
      .setWakeMode(C.WAKE_MODE_NETWORK)
      .build()
      .apply {
        addListener(playerListener)
      }
  }

  private val httpDataSourceFactory by lazy {
    DefaultHttpDataSource.Factory()
      .setUserAgent(DownloaderImpl.DEFAULT_USER_AGENT)
      .setConnectTimeoutMs(10_000)
      .setReadTimeoutMs(15_000)
      .setAllowCrossProtocolRedirects(true)
  }

  private val playerListener = object : Player.Listener {
    override fun onIsPlayingChanged(isPlaying: Boolean) {
      _state.update { it.copy(isPlaying = isPlaying) }
      if (isPlaying) {
        startProgressTicker()
      } else {
        saveWatchPositionNow()
      }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
      val buffering = playbackState == Player.STATE_BUFFERING
      val duration = exoPlayer.duration.takeIf { it > 0L } ?: _state.value.durationMs
      _state.update { it.copy(isBuffering = buffering, durationMs = duration) }
      if (playbackState == Player.STATE_ENDED) {
        saveWatchPositionNow()
      }
    }

    override fun onPlayerError(error: PlaybackException) {
      _state.update {
        it.copy(
          isBuffering = false,
          isPlaying = false,
          errorMessage = error.localizedMessage ?: "Playback failed (${error.errorCodeName})",
        )
      }
    }
  }

  fun playOnline(
    details: VideoDetails,
    sponsorSegments: List<SponsorSegment>,
    preferredHeight: Int? = null,
    resumePositionMs: Long = 0L,
  ) {
    ensurePlaybackServiceBound()
    currentDetails = details
    skippedSegmentUuids.clear()

    val settingsHeight = settingsStore.settings.value.qualityPreset.maxHeight
    val targetHeight = preferredHeight ?: if (settingsHeight == 0) 0 else minOf(settingsHeight, deviceProfile.recommendedMaxHeight.coerceAtLeast(settingsHeight))
    val availableHeights = StreamSelector.availableVideoHeights(
      details.videoStreams,
      details.muxedStreams,
      deviceProfile,
    )

    val selected = StreamSelector.selectPlaybackStreams(
      videoStreams = details.videoStreams,
      muxedStreams = details.muxedStreams,
      audioStreams = details.audioStreams,
      targetMaxHeight = targetHeight,
      profile = deviceProfile,
    )

    val metadata = MediaMetadata.Builder()
      .setTitle(details.summary.title)
      .setArtist(details.summary.channelName)
      .build()

    val mediaSource = buildOnlineMediaSource(selected, _state.value.selectedSubtitle, metadata)
    if (mediaSource == null) {
      _state.update {
        it.copy(
          currentVideo = details.summary,
          isOfflinePlayback = false,
          errorMessage = "No compatible stream available for playback",
        )
      }
      return
    }

    val effectiveHeight = selected.videoStream?.height ?: targetHeight
    _state.update {
      it.copy(
        currentVideo = details.summary,
        isOfflinePlayback = false,
        offlineQualityLabel = null,
        isBuffering = true,
        errorMessage = null,
        selectedMaxHeight = effectiveHeight,
        availableHeights = availableHeights,
        availableSubtitles = details.subtitles,
        sponsorSegments = sponsorSegments,
        lastSkippedMessage = null,
        durationMs = details.summary.durationSeconds * 1000L,
        showMiniPlayer = true,
      )
    }

    exoPlayer.setMediaSource(mediaSource, resumePositionMs.coerceAtLeast(0L))
    exoPlayer.prepare()
    exoPlayer.playWhenReady = true
    recordHistoryStart(details.summary, resumePositionMs)
  }

  fun playOffline(
    video: VideoSummary,
    filePath: String,
    qualityLabel: String,
    resumePositionMs: Long = 0L,
  ) {
    ensurePlaybackServiceBound()
    currentDetails = null
    skippedSegmentUuids.clear()

    val file = File(filePath)
    if (!file.exists()) {
      _state.update {
        it.copy(
          currentVideo = video,
          isOfflinePlayback = true,
          errorMessage = "Downloaded file is missing on disk",
        )
      }
      return
    }

    val metadata = MediaMetadata.Builder()
      .setTitle(video.title)
      .setArtist(video.channelName)
      .build()

    val item = MediaItem.Builder()
      .setUri(Uri.fromFile(file))
      .setMediaMetadata(metadata)
      .build()

    val source = ProgressiveMediaSource.Factory(FileDataSource.Factory())
      .createMediaSource(item)

    _state.update {
      it.copy(
        currentVideo = video,
        isOfflinePlayback = true,
        offlineQualityLabel = qualityLabel,
        isBuffering = true,
        errorMessage = null,
        availableHeights = emptyList(),
        availableSubtitles = emptyList(),
        sponsorSegments = emptyList(),
        lastSkippedMessage = null,
        durationMs = video.durationSeconds * 1000L,
        showMiniPlayer = true,
      )
    }

    exoPlayer.setMediaSource(source, resumePositionMs.coerceAtLeast(0L))
    exoPlayer.prepare()
    exoPlayer.playWhenReady = true
  }

  fun switchQuality(height: Int) {
    val details = currentDetails ?: return
    val currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
    playOnline(
      details = details,
      sponsorSegments = _state.value.sponsorSegments,
      preferredHeight = height,
      resumePositionMs = currentPos,
    )
  }

  fun selectSubtitle(subtitle: SubtitleOption?) {
    _state.update { it.copy(selectedSubtitle = subtitle) }
    val details = currentDetails ?: return
    val currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
    playOnline(
      details = details,
      sponsorSegments = _state.value.sponsorSegments,
      preferredHeight = _state.value.selectedMaxHeight,
      resumePositionMs = currentPos,
    )
  }

  fun updateSponsorSegments(segments: List<SponsorSegment>) {
    _state.update { it.copy(sponsorSegments = segments) }
  }

  fun togglePlayPause() {
    if (exoPlayer.isPlaying) {
      exoPlayer.pause()
    } else {
      if (exoPlayer.playbackState == Player.STATE_ENDED) {
        exoPlayer.seekTo(0L)
      }
      exoPlayer.play()
    }
  }

  fun seekTo(positionMs: Long) {
    val duration = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
    val clamped = positionMs.coerceIn(0L, duration)
    exoPlayer.seekTo(clamped)
    _state.update { it.copy(positionMs = clamped) }
  }

  fun seekBy(deltaMs: Long) {
    seekTo(exoPlayer.currentPosition + deltaMs)
  }

  fun setPlaybackSpeed(speed: Float) {
    val clamped = speed.coerceIn(0.25f, 2.5f)
    exoPlayer.playbackParameters = PlaybackParameters(clamped)
    _state.update { it.copy(playbackSpeed = clamped) }
  }

  fun onAppBackgrounded() {
    saveWatchPositionNow()
    if (!settingsStore.settings.value.backgroundPlaybackEnabled && exoPlayer.isPlaying) {
      exoPlayer.pause()
    }
  }

  fun stopAndDismiss() {
    saveWatchPositionNow()
    exoPlayer.stop()
    exoPlayer.clearMediaItems()
    tickerJob?.cancel()
    currentDetails = null
    _state.update {
      PlayerUiState(selectedMaxHeight = deviceProfile.recommendedMaxHeight)
    }
  }

  fun clearSponsorMessage() {
    _state.update { it.copy(lastSkippedMessage = null) }
  }

  private fun buildOnlineMediaSource(
    selected: com.opentube.app.data.network.SelectedPlaybackPair,
    subtitle: SubtitleOption?,
    metadata: MediaMetadata,
  ): androidx.media3.exoplayer.source.MediaSource? {
    val factory = ProgressiveMediaSource.Factory(httpDataSourceFactory)
    val baseSource = when {
      selected.videoStream != null && selected.isProgressiveMuxed -> {
        val item = MediaItem.Builder().setUri(selected.videoStream.url).setMediaMetadata(metadata).build()
        factory.createMediaSource(item)
      }
      selected.videoStream != null && selected.audioStream != null -> {
        val vItem = MediaItem.Builder().setUri(selected.videoStream.url).setMediaMetadata(metadata).build()
        val aItem = MediaItem.Builder().setUri(selected.audioStream.url).build()
        MergingMediaSource(
          factory.createMediaSource(vItem),
          factory.createMediaSource(aItem),
        )
      }
      selected.audioStream != null -> {
        val aItem = MediaItem.Builder().setUri(selected.audioStream.url).setMediaMetadata(metadata).build()
        factory.createMediaSource(aItem)
      }
      else -> null
    } ?: return null

    if (subtitle == null) return baseSource

    val mime = when {
      subtitle.mimeType.contains("ttml", ignoreCase = true) -> MimeTypes.APPLICATION_TTML
      else -> MimeTypes.TEXT_VTT
    }
    val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
      .setMimeType(mime)
      .setLanguage(subtitle.languageTag)
      .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
      .build()
    val subSource = SingleSampleMediaSource.Factory(httpDataSourceFactory)
      .createMediaSource(subConfig, C.TIME_UNSET)
    return MergingMediaSource(baseSource, subSource)
  }

  private fun startProgressTicker() {
    tickerJob?.cancel()
    tickerJob = scope.launch {
      var tickCount = 0
      while (true) {
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val buf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration.takeIf { it > 0L } ?: _state.value.durationMs

        _state.update {
          it.copy(
            positionMs = pos,
            bufferedMs = buf,
            durationMs = dur,
          )
        }

        if (settingsStore.settings.value.sponsorBlockEnabled && !_state.value.isOfflinePlayback) {
          checkSponsorBlockSkip(pos)
        }

        tickCount++
        if (tickCount % 10 == 0) {
          saveWatchPositionNow()
        }
        delay(500L)
      }
    }
  }

  private fun checkSponsorBlockSkip(positionMs: Long) {
    val sec = positionMs / 1000.0
    val match = _state.value.sponsorSegments.firstOrNull { seg ->
      !skippedSegmentUuids.contains(seg.uuid) && sec >= seg.startSeconds && sec < seg.endSeconds - 0.5
    } ?: return

    skippedSegmentUuids.add(match.uuid)
    val targetMs = (match.endSeconds * 1000.0).toLong()
    exoPlayer.seekTo(targetMs)
    val label = match.category.replaceFirstChar { it.uppercase() }
    _state.update { it.copy(positionMs = targetMs, lastSkippedMessage = "Skipped $label segment") }
  }

  private fun recordHistoryStart(video: VideoSummary, positionMs: Long) {
    if (settingsStore.settings.value.pauseWatchHistory) return
    scope.launch(Dispatchers.IO) {
      historyDao.upsert(
        WatchHistoryEntity(
          videoId = video.id,
          videoUrl = video.url,
          title = video.title,
          channelName = video.channelName,
          channelUrl = video.channelUrl,
          thumbnailUrl = video.thumbnailUrl,
          durationSeconds = video.durationSeconds,
          positionMs = positionMs,
          watchedAtMs = System.currentTimeMillis(),
        ),
      )
    }
  }

  private fun saveWatchPositionNow() {
    val video = _state.value.currentVideo ?: return
    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
    scope.launch(Dispatchers.IO) {
      if (_state.value.isOfflinePlayback) {
        downloadDao.updateLastPlayedPosition(video.id, pos)
      }
      if (!settingsStore.settings.value.pauseWatchHistory) {
        historyDao.updatePosition(video.id, pos, System.currentTimeMillis())
      }
    }
  }

  private fun ensurePlaybackServiceBound() {
    if (mediaControllerStarted) return
    mediaControllerStarted = true
    runCatching {
      val token = SessionToken(
        context.applicationContext,
        ComponentName(context.applicationContext, PlaybackService::class.java),
      )
      val future = MediaController.Builder(context.applicationContext, token).buildAsync()
      future.addListener({}, ContextCompat.getMainExecutor(context.applicationContext))
    }
  }
}
