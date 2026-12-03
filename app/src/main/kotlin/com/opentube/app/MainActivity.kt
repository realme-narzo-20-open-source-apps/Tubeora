package com.opentube.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opentube.app.data.model.ThemePreference
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.download.VideoDownloadWorker
import com.opentube.app.ui.components.FormatUtils
import com.opentube.app.ui.theme.OpenTubeTheme

class MainActivity : ComponentActivity() {

  private var pendingDeepLinkVideo by mutableStateOf<VideoSummary?>(null)
  private var openDownloadsOnStart by mutableStateOf(false)

  private val requestNotificationPerm =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    requestPostNotificationsIfNeeded()
    handleIntent(intent)

    val app = application as OpenTubeApp

    setContent {
      val settings by app.container.settingsStore.settings.collectAsStateWithLifecycle()
      val isDark = when (settings.themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
      }
      OpenTubeTheme(darkTheme = isDark) {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          OpenTubeRoot(
            container = app.container,
            initialDeepLinkVideo = pendingDeepLinkVideo,
            openDownloadsOnStart = openDownloadsOnStart,
            onClearDeepLink = {
              pendingDeepLinkVideo = null
              openDownloadsOnStart = false
            },
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIntent(intent)
  }

  override fun onStop() {
    super.onStop()
    if (!isInPictureInPictureMode && !isChangingConfigurations) {
      (application as OpenTubeApp).container.playerController.onAppBackgrounded()
    }
  }

  private fun handleIntent(intent: Intent?) {
    if (intent == null) return
    if (intent.getBooleanExtra(VideoDownloadWorker.EXTRA_OPEN_DOWNLOADS, false)) {
      openDownloadsOnStart = true
      return
    }
    val dataUrl = intent.dataString
    if (!dataUrl.isNullOrBlank() && (dataUrl.contains("youtu.be") || dataUrl.contains("youtube.com"))) {
      val id = FormatUtils.extractYouTubeVideoId(dataUrl)
      // Hashtag, channel and other non-video youtube.com links (e.g. tapped in a description)
      // have no video id; opening the player for them would only show a load error.
      if (!VIDEO_ID_REGEX.matches(id)) return
      pendingDeepLinkVideo = VideoSummary(
        id = id,
        url = dataUrl,
        title = "Loading video…",
        channelName = "",
      )
    }
  }

  private companion object {
    val VIDEO_ID_REGEX = Regex("[A-Za-z0-9_-]{11}")
  }

  private fun requestPostNotificationsIfNeeded() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        requestNotificationPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }
}
