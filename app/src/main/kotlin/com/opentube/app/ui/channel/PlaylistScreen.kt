package com.opentube.app.ui.channel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opentube.app.data.local.DownloadDao
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.data.network.YouTubeRepository
import com.opentube.app.ui.components.CompactVideoRow
import com.opentube.app.ui.theme.CrimsonRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistScreen(
  playlistUrl: String,
  initialName: String,
  youTubeRepository: YouTubeRepository,
  downloadDao: DownloadDao,
  onBack: () -> Unit,
  onVideoClick: (VideoSummary) -> Unit,
) {
  var isLoading by remember { mutableStateOf(true) }
  var title by remember { mutableStateOf(initialName.ifBlank { "Playlist" }) }
  var videos by remember { mutableStateOf<List<VideoSummary>>(emptyList()) }
  var error by remember { mutableStateOf<String?>(null) }
  var reloadTrigger by remember { mutableStateOf(0) }

  val completedDownloads by downloadDao.observeCompleted().collectAsStateWithLifecycle(initialValue = emptyList())
  val downloadedIds = remember(completedDownloads) { completedDownloads.map { it.videoId }.toSet() }

  LaunchedEffect(playlistUrl, reloadTrigger) {
    isLoading = true
    error = null
    youTubeRepository.getPlaylistVideos(playlistUrl)
      .onSuccess { (name, items) ->
        if (name.isNotBlank()) title = name
        videos = items
        isLoading = false
      }
      .onFailure { err ->
        error = err.message ?: "Failed to load playlist"
        isLoading = false
      }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    TopAppBar(
      colors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.background,
      ),
      navigationIcon = {
        IconButton(onClick = onBack) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }
      },
      title = {
        Text(
          text = title,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
    )

    when {
      isLoading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = CrimsonRed)
        }
      }
      error != null -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = error.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = { reloadTrigger++ }) {
              Text("Retry")
            }
          }
        }
      }
      else -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = 16.dp),
        ) {
          items(videos, key = { it.id + "_" + it.url }) { video ->
            CompactVideoRow(
              video = video,
              isDownloaded = downloadedIds.contains(video.id),
              onClick = { onVideoClick(video) },
            )
          }
        }
      }
    }
  }
}
