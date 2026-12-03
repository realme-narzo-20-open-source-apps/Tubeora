package com.opentube.app.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import android.view.LayoutInflater
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.opentube.app.R
import com.opentube.app.data.model.DownloadStatus
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.ui.components.CompactVideoRow
import com.opentube.app.ui.components.DownloadQualitySheet
import com.opentube.app.ui.components.FormatUtils
import com.opentube.app.ui.components.rememberHtmlText
import com.opentube.app.ui.theme.CrimsonRed
import com.opentube.app.ui.theme.EmeraldAccent
import kotlinx.coroutines.delay

private enum class PlayerBelowTab(val label: String) {
  UP_NEXT("Up Next"),
  COMMENTS("Comments"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
  video: VideoSummary,
  preferOffline: Boolean,
  viewModel: PlayerViewModel,
  onMinimize: () -> Unit,
  onVideoClick: (VideoSummary) -> Unit,
  onChannelClick: (channelUrl: String, channelName: String) -> Unit,
  openDownloadOptions: Boolean = false,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val playerState by viewModel.playerController.state.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val view = LocalView.current
  val activity = context as? Activity
  val snackbarHostState = remember { SnackbarHostState() }

  var isFullscreen by remember { mutableStateOf(false) }
  // A landscape window (device rotated with auto-rotate on, or the PiP window) always gets the
  // fullscreen layout: the portrait layout's 16:9 box is taller than a landscape screen.
  val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
  val fullscreenActive = isFullscreen || isLandscape
  val isInPipMode = rememberIsInPipMode()
  var showControls by remember { mutableStateOf(true) }
  var seekFeedbackText by remember { mutableStateOf<String?>(null) }
  var isScrubbing by remember { mutableStateOf(false) }
  var scrubFraction by remember { mutableFloatStateOf(0f) }

  var showQualitySheet by remember { mutableStateOf(false) }
  var showSpeedSheet by remember { mutableStateOf(false) }
  var showSubtitlesSheet by remember { mutableStateOf(false) }
  var showDownloadSheet by remember { mutableStateOf(false) }
  var descriptionExpanded by remember { mutableStateOf(false) }
  var belowTab by remember { mutableStateOf(PlayerBelowTab.UP_NEXT) }
  var pendingDownloadOptions by rememberSaveable(video.id) { mutableStateOf(openDownloadOptions) }

  LaunchedEffect(video.id, video.url) {
    viewModel.loadVideo(video, preferOfflineIfAvailable = preferOffline)
  }

  // Opened via a feed card's download button: show the quality picker once details are ready.
  val loadedDetails = uiState.details
  LaunchedEffect(pendingDownloadOptions, loadedDetails?.summary?.id, uiState.downloadState) {
    if (pendingDownloadOptions && loadedDetails != null && loadedDetails.summary.id == video.id) {
      pendingDownloadOptions = false
      val alreadySavedOrRunning = uiState.downloadState?.statusEnum() in setOf(
        DownloadStatus.COMPLETED,
        DownloadStatus.DOWNLOADING,
        DownloadStatus.QUEUED,
        DownloadStatus.MUXING,
      )
      if (!loadedDetails.isLive && !alreadySavedOrRunning) {
        showDownloadSheet = true
      }
    }
  }

  LaunchedEffect(uiState.snackbarMessage) {
    val msg = uiState.snackbarMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearMessage()
    }
  }

  LaunchedEffect(playerState.lastSkippedMessage) {
    if (playerState.lastSkippedMessage != null) {
      delay(2500L)
      viewModel.playerController.clearSponsorMessage()
    }
  }

  LaunchedEffect(seekFeedbackText) {
    if (seekFeedbackText != null) {
      delay(700L)
      seekFeedbackText = null
    }
  }

  LaunchedEffect(showControls, playerState.isPlaying) {
    if (showControls && playerState.isPlaying && !isScrubbing) {
      delay(3500L)
      showControls = false
    }
  }

  fun setFullscreen(enabled: Boolean) {
    isFullscreen = enabled
    // Exit with an explicit PORTRAIT request: UNSPECIFIED leaves rotation-locked phones stuck in
    // landscape, because the forced landscape becomes the locked rotation.
    activity?.requestedOrientation = if (enabled) {
      ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    } else {
      ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
  }

  // Hand orientation control back to the system once the player screen is closed.
  DisposableEffect(activity) {
    onDispose {
      if (activity != null && activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      }
    }
  }

  // Immersive system bars while the fullscreen layout is shown.
  DisposableEffect(fullscreenActive) {
    val window = activity?.window
    val controller = window?.let { WindowCompat.getInsetsController(it, view) }
    if (controller != null) {
      if (fullscreenActive) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
      } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
    }
    onDispose {
      if (fullscreenActive) controller?.show(WindowInsetsCompat.Type.systemBars())
    }
  }

  BackHandler(enabled = fullscreenActive) {
    setFullscreen(false)
  }

  val activeVideo = uiState.details?.summary ?: playerState.currentVideo ?: video

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .let { if (fullscreenActive) it else it.padding(bottom = innerPadding.calculateBottomPadding()) },
    ) {
      // Video Surface Box
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .let {
            if (fullscreenActive) {
              it.fillMaxSize()
            } else {
              it
                .background(Color.Black)
                .statusBarsPadding()
                .aspectRatio(16f / 9f)
            }
          }
          .background(Color.Black)
          .pointerInput(Unit) {
            detectTapGestures(
              onTap = { showControls = !showControls },
              onDoubleTap = { offset ->
                if (offset.x < size.width / 2f) {
                  viewModel.playerController.seekBy(-10_000L)
                  seekFeedbackText = "-10s"
                } else {
                  viewModel.playerController.seekBy(10_000L)
                  seekFeedbackText = "+10s"
                }
              },
            )
          },
      ) {
        AndroidView(
          factory = { ctx ->
            val inflated = LayoutInflater.from(ctx).inflate(R.layout.exo_player_surface, null, false)
            (inflated as PlayerView).apply {
              player = viewModel.playerController.exoPlayer
              keepScreenOn = true
            }
          },
          update = { playerView ->
            if (playerView.player !== viewModel.playerController.exoPlayer) {
              playerView.player = viewModel.playerController.exoPlayer
            }
            playerView.keepScreenOn = playerState.isPlaying
          },
          onRelease = { playerView ->
            playerView.player = null
          },
          modifier = Modifier.fillMaxSize(),
        )

        if (playerState.isBuffering && !showControls) {
          CircularProgressIndicator(
            color = CrimsonRed,
            modifier = Modifier.align(Alignment.Center),
          )
        }

        if (seekFeedbackText != null) {
          Surface(
            color = Color.Black.copy(alpha = 0.7f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.align(Alignment.Center),
          ) {
            Text(
              text = seekFeedbackText.orEmpty(),
              color = Color.White,
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
          }
        }

        val sponsorNotice = playerState.lastSkippedMessage
        if (sponsorNotice != null) {
          Surface(
            color = EmeraldAccent.copy(alpha = 0.92f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .align(Alignment.TopCenter)
              .padding(top = 12.dp),
          ) {
            Text(
              text = sponsorNotice,
              color = Color(0xFF002112),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }

        androidx.compose.animation.AnimatedVisibility(
          // The PiP window is too small for the overlay; the system draws its own PiP controls.
          visible = showControls && !isInPipMode,
          enter = fadeIn(),
          exit = fadeOut(),
          modifier = Modifier.fillMaxSize(),
        ) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Color.Black.copy(alpha = 0.45f)),
          ) {
            // Top bar controls
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
              IconButton(
                onClick = {
                  if (fullscreenActive) setFullscreen(false) else onMinimize()
                },
              ) {
                Icon(
                  imageVector = Icons.Rounded.KeyboardArrowDown,
                  contentDescription = "Minimize",
                  tint = Color.White,
                )
              }

              if (playerState.isOfflinePlayback) {
                Surface(
                  color = EmeraldAccent.copy(alpha = 0.9f),
                  shape = RoundedCornerShape(6.dp),
                ) {
                  Text(
                    text = listOfNotNull("DOWNLOADED", playerState.offlineQualityLabel).joinToString(" · "),
                    color = Color(0xFF002112),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                  )
                }
              }

              Spacer(modifier = Modifier.weight(1f))

              if (playerState.availableSubtitles.isNotEmpty()) {
                IconButton(onClick = { showSubtitlesSheet = true }) {
                  Icon(
                    imageVector = Icons.Rounded.ClosedCaption,
                    contentDescription = "Subtitles",
                    tint = if (playerState.selectedSubtitle != null) CrimsonRed else Color.White,
                  )
                }
              }

              IconButton(onClick = { showSpeedSheet = true }) {
                Icon(
                  imageVector = Icons.Rounded.Speed,
                  contentDescription = "Playback speed",
                  tint = Color.White,
                )
              }

              if (!playerState.isOfflinePlayback && playerState.availableHeights.isNotEmpty()) {
                IconButton(onClick = { showQualitySheet = true }) {
                  Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Video quality",
                    tint = Color.White,
                  )
                }
              }

              IconButton(
                onClick = {
                  val activity = context as? Activity
                  if (activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runCatching {
                      activity.enterPictureInPictureMode(
                        PictureInPictureParams.Builder()
                          .setAspectRatio(Rational(16, 9))
                          .build(),
                      )
                    }
                  }
                },
              ) {
                Icon(
                  imageVector = Icons.Rounded.PictureInPictureAlt,
                  contentDescription = "Picture in picture",
                  tint = Color.White,
                )
              }
            }

            // Center playback transport buttons
            Row(
              horizontalArrangement = Arrangement.spacedBy(26.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.align(Alignment.Center),
            ) {
              IconButton(
                onClick = { viewModel.playerController.seekBy(-10_000L) },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Replay10,
                  contentDescription = "Rewind 10s",
                  tint = Color.White,
                  modifier = Modifier.size(34.dp),
                )
              }

              if (playerState.isBuffering) {
                CircularProgressIndicator(
                  color = CrimsonRed,
                  modifier = Modifier.size(44.dp),
                )
              } else {
                IconButton(
                  onClick = { viewModel.playerController.togglePlayPause() },
                  modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .testTag("player_play_pause_btn"),
                ) {
                  Icon(
                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp),
                  )
                }
              }

              IconButton(
                onClick = { viewModel.playerController.seekBy(10_000L) },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Forward10,
                  contentDescription = "Forward 10s",
                  tint = Color.White,
                  modifier = Modifier.size(34.dp),
                )
              }
            }

            // Bottom scrub bar
            val durationMs = playerState.durationMs.coerceAtLeast(1L)
            val currentPosMs = if (isScrubbing) {
              (scrubFraction * durationMs).toLong()
            } else {
              playerState.positionMs
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text(
                text = "${FormatUtils.formatMillis(currentPosMs)} / ${FormatUtils.formatMillis(playerState.durationMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
              )

              Slider(
                value = if (isScrubbing) {
                  scrubFraction
                } else {
                  (playerState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                },
                onValueChange = { frac ->
                  isScrubbing = true
                  scrubFraction = frac
                },
                onValueChangeFinished = {
                  val targetMs = (scrubFraction * durationMs).toLong()
                  viewModel.playerController.seekTo(targetMs)
                  isScrubbing = false
                },
                colors = SliderDefaults.colors(
                  thumbColor = CrimsonRed,
                  activeTrackColor = CrimsonRed,
                  inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                ),
                modifier = Modifier
                  .weight(1f)
                  .padding(horizontal = 6.dp),
              )

              IconButton(onClick = { setFullscreen(!fullscreenActive) }) {
                Icon(
                  imageVector = if (fullscreenActive) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                  contentDescription = if (fullscreenActive) "Exit fullscreen" else "Fullscreen",
                  tint = Color.White,
                )
              }
            }
          }
        }
      }

      if (!fullscreenActive) {
        val playerErr = playerState.errorMessage ?: uiState.errorMessage
        if (playerErr != null) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
              Text(
                text = playerErr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
              )
              OutlinedButton(
                onClick = { viewModel.loadVideo(activeVideo, preferOffline, forceReload = true) },
              ) {
                Text("Retry")
              }
            }
          }
        }

        LazyColumn(
          modifier = Modifier.weight(1f),
          contentPadding = PaddingValues(bottom = 24.dp),
        ) {
          // Video Title & Meta
          item {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
              Text(
                text = activeVideo.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              )
              Spacer(modifier = Modifier.height(6.dp))
              val meta = buildList {
                val views = FormatUtils.formatViewCount(activeVideo.viewCount, isLive = activeVideo.isLive)
                if (views.isNotBlank()) add(views)
                val dateText = FormatUtils.formatUploadDate(activeVideo.uploadDateText)
                if (dateText.isNotBlank()) add(dateText)
                if (playerState.isOfflinePlayback) {
                  add(playerState.offlineQualityLabel?.let { "Playing download ($it)" } ?: "Playing download")
                } else if (playerState.selectedMaxHeight > 0) {
                  add("${playerState.selectedMaxHeight}p")
                }
              }.joinToString(" · ")
              Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )

              Spacer(modifier = Modifier.height(12.dp))

              // Channel Row + Subscribe
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable(enabled = activeVideo.channelUrl.isNotBlank()) {
                    onChannelClick(activeVideo.channelUrl, activeVideo.channelName)
                  },
              ) {
                if (!activeVideo.channelAvatarUrl.isNullOrBlank()) {
                  AsyncImage(
                    model = activeVideo.channelAvatarUrl,
                    contentDescription = activeVideo.channelName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                      .size(38.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.surfaceVariant),
                  )
                } else {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(38.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.primaryContainer),
                  ) {
                    Text(
                      text = activeVideo.channelName.firstOrNull()?.uppercase() ?: "C",
                      style = MaterialTheme.typography.titleSmall,
                    )
                  }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = activeVideo.channelName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val subs = uiState.details?.subscriberCount?.let(FormatUtils::formatSubscriberCount).orEmpty()
                  if (subs.isNotBlank()) {
                    Text(
                      text = subs,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                if (!preferOffline && activeVideo.channelUrl.isNotBlank()) {
                  if (uiState.isSubscribed) {
                    OutlinedButton(onClick = viewModel::toggleSubscribe) {
                      Text("Subscribed")
                    }
                  } else {
                    Button(
                      onClick = viewModel::toggleSubscribe,
                      colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                    ) {
                      Text("Subscribe")
                    }
                  }
                }
              }

              Spacer(modifier = Modifier.height(12.dp))

              // Action chips row: Download / Offline status, Share
              Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                val dl = uiState.downloadState
                val dlStatus = dl?.statusEnum()
                when (dlStatus) {
                  DownloadStatus.COMPLETED -> {
                    OutlinedButton(
                      onClick = {},
                      modifier = Modifier.weight(1f),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = null,
                        tint = EmeraldAccent,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Downloaded (${dl.qualityLabel})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }
                  DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.MUXING -> {
                    OutlinedButton(
                      onClick = {},
                      modifier = Modifier.weight(1f),
                    ) {
                      CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                      Spacer(modifier = Modifier.width(8.dp))
                      val label = if (dlStatus == DownloadStatus.MUXING) "Merging MP4…" else "Downloading ${dl.progressPercent}%"
                      Text(label, maxLines = 1)
                    }
                  }
                  else -> {
                    Button(
                      onClick = { showDownloadSheet = true },
                      enabled = uiState.details != null && !activeVideo.isLive,
                      modifier = Modifier
                        .weight(1f)
                        .testTag("player_download_btn"),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.DownloadForOffline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(if (activeVideo.isLive) "Live Stream" else "Download")
                    }
                  }
                }

                OutlinedButton(
                  onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                      type = "text/plain"
                      putExtra(Intent.EXTRA_SUBJECT, activeVideo.title)
                      putExtra(Intent.EXTRA_TEXT, "https://youtu.be/${activeVideo.id}")
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share video"))
                  },
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Share",
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Share")
                }
              }
            }
          }

          // Description & Chapters card
          val details = uiState.details
          if (details != null && (details.description.isNotBlank() || details.chapters.isNotEmpty())) {
            item {
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 4.dp)
                  .clickable { descriptionExpanded = !descriptionExpanded },
              ) {
                Column(modifier = Modifier.padding(12.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = "Description & Chapters",
                      style = MaterialTheme.typography.titleSmall,
                      modifier = Modifier.weight(1f),
                    )
                    Icon(
                      imageVector = if (descriptionExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                      contentDescription = null,
                    )
                  }
                  if (descriptionExpanded) {
                    if (details.chapters.isNotEmpty()) {
                      Spacer(modifier = Modifier.height(8.dp))
                      details.chapters.forEach { chapter ->
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                              viewModel.playerController.seekTo(chapter.startSeconds * 1000L)
                            }
                            .padding(vertical = 4.dp),
                        ) {
                          Text(
                            text = FormatUtils.formatDuration(chapter.startSeconds),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                          )
                          Spacer(modifier = Modifier.width(10.dp))
                          Text(
                            text = chapter.title,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                      }
                      HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    }
                    if (details.description.isNotBlank()) {
                      Spacer(modifier = Modifier.height(4.dp))
                      Text(
                        text = rememberHtmlText(details.description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }
          }

          if (uiState.isLoadingDetails && details == null) {
            item {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(24.dp),
              ) {
                CircularProgressIndicator(color = CrimsonRed)
              }
            }
          }

          if (details != null) {
            item {
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 8.dp),
              ) {
                PlayerBelowTab.entries.forEach { tab ->
                  val label = if (tab == PlayerBelowTab.COMMENTS && uiState.comments.isNotEmpty()) {
                    "Comments (${uiState.comments.size})"
                  } else {
                    tab.label
                  }
                  FilterChip(
                    selected = belowTab == tab,
                    onClick = { belowTab = tab },
                    label = { Text(label) },
                  )
                }
              }
            }

            if (belowTab == PlayerBelowTab.UP_NEXT) {
              items(details.relatedVideos, key = { "rel_${it.id}_${it.url}" }) { related ->
                CompactVideoRow(
                  video = related,
                  onClick = { onVideoClick(related) },
                )
              }
            } else {
              if (uiState.commentsLoading) {
                item {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(24.dp),
                  ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), color = CrimsonRed)
                  }
                }
              } else if (uiState.comments.isEmpty()) {
                item {
                  Text(
                    text = "No comments available.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                  )
                }
              } else {
                items(uiState.comments, key = { it.id }) { comment ->
                  Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 14.dp, vertical = 10.dp),
                  ) {
                    AsyncImage(
                      model = comment.authorAvatarUrl,
                      contentDescription = comment.author,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "${comment.author} · ${comment.timeText}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(
                        text = rememberHtmlText(comment.text),
                        style = MaterialTheme.typography.bodyMedium,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showQualitySheet) {
    ModalBottomSheet(onDismissRequest = { showQualitySheet = false }) {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Text(
          text = "Playback Quality",
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
        playerState.availableHeights.forEach { height ->
          val selected = playerState.selectedMaxHeight == height
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                viewModel.playerController.switchQuality(height)
                showQualitySheet = false
              }
              .padding(horizontal = 20.dp, vertical = 14.dp),
          ) {
            Text(
              text = "${height}p",
              style = MaterialTheme.typography.bodyLarge,
              modifier = Modifier.weight(1f),
            )
            if (selected) {
              Icon(Icons.Rounded.Check, contentDescription = null, tint = CrimsonRed)
            }
          }
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              viewModel.playerController.switchQuality(0)
              showQualitySheet = false
            }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
          Text(
            text = "Audio Only",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
          )
          if (playerState.selectedMaxHeight == 0) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = CrimsonRed)
          }
        }
      }
    }
  }

  if (showSpeedSheet) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }) {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Text(
          text = "Playback Speed",
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
        speeds.forEach { speed ->
          val selected = kotlin.math.abs(playerState.playbackSpeed - speed) < 0.01f
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                viewModel.playerController.setPlaybackSpeed(speed)
                showSpeedSheet = false
              }
              .padding(horizontal = 20.dp, vertical = 14.dp),
          ) {
            Text(
              text = "${speed}x",
              style = MaterialTheme.typography.bodyLarge,
              modifier = Modifier.weight(1f),
            )
            if (selected) {
              Icon(Icons.Rounded.Check, contentDescription = null, tint = CrimsonRed)
            }
          }
        }
      }
    }
  }

  if (showSubtitlesSheet) {
    ModalBottomSheet(onDismissRequest = { showSubtitlesSheet = false }) {
      // Videos can carry dozens of caption tracks; without scrolling most would be unreachable.
      Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Text(
          text = "Captions / Subtitles",
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              viewModel.playerController.selectSubtitle(null)
              showSubtitlesSheet = false
            }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
          Text(
            text = "Off",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
          )
          if (playerState.selectedSubtitle == null) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = CrimsonRed)
          }
        }
        playerState.availableSubtitles.forEach { sub ->
          val selected = playerState.selectedSubtitle?.languageTag == sub.languageTag
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                viewModel.playerController.selectSubtitle(sub)
                showSubtitlesSheet = false
              }
              .padding(horizontal = 20.dp, vertical = 14.dp),
          ) {
            Text(
              text = sub.displayName,
              style = MaterialTheme.typography.bodyLarge,
              modifier = Modifier.weight(1f),
            )
            if (selected) {
              Icon(Icons.Rounded.Check, contentDescription = null, tint = CrimsonRed)
            }
          }
        }
      }
    }
  }

  if (showDownloadSheet && uiState.details != null) {
    DownloadQualitySheet(
      details = uiState.details!!,
      deviceProfile = viewModel.deviceProfile,
      onSelectChoice = { choice ->
        showDownloadSheet = false
        viewModel.startDownload(choice)
      },
      onDismiss = { showDownloadSheet = false },
    )
  }
}

@Composable
private fun rememberIsInPipMode(): Boolean {
  val activity = LocalContext.current as? ComponentActivity ?: return false
  var inPip by remember(activity) { mutableStateOf(activity.isInPictureInPictureMode) }
  DisposableEffect(activity) {
    val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
      inPip = info.isInPictureInPictureMode
    }
    activity.addOnPictureInPictureModeChangedListener(listener)
    onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
  }
  return inPip
}
