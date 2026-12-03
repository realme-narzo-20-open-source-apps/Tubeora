package com.opentube.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.ui.components.VideoCard
import com.opentube.app.ui.theme.CrimsonRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  viewModel: HomeViewModel,
  onVideoClick: (VideoSummary) -> Unit,
  onChannelClick: (channelUrl: String, channelName: String) -> Unit,
  onOpenSearch: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenDownloads: () -> Unit,
  onDownloadClick: (VideoSummary) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    TopAppBar(
      colors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.background,
      ),
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(30.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(CrimsonRed),
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(20.dp),
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Tubeora",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          )
        }
      },
      actions = {
        IconButton(
          onClick = { viewModel.refresh() },
          modifier = Modifier.testTag("home_refresh_btn"),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = "Refresh feed")
        }
        IconButton(
          onClick = onOpenSearch,
          modifier = Modifier.testTag("home_search_btn"),
        ) {
          Icon(Icons.Rounded.Search, contentDescription = "Search")
        }
        IconButton(
          onClick = onOpenSettings,
          modifier = Modifier.testTag("home_settings_btn"),
        ) {
          Icon(Icons.Rounded.Settings, contentDescription = "Settings")
        }
      },
    )

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
      HomeFeedTab.entries.forEach { tab ->
        val label = if (tab == HomeFeedTab.TRENDING) {
          "${tab.label} · ${uiState.regionCode}"
        } else {
          tab.label
        }
        FilterChip(
          selected = uiState.activeTab == tab,
          onClick = { viewModel.selectTab(tab) },
          label = { Text(label) },
        )
      }
    }

    PullToRefreshBox(
      isRefreshing = uiState.isRefreshing,
      onRefresh = { viewModel.refresh() },
      modifier = Modifier.weight(1f),
    ) {
      when {
        uiState.isLoading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              CircularProgressIndicator(color = CrimsonRed)
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                text = "Loading feed…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        uiState.errorMessage != null && uiState.videos.isEmpty() -> {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(
                imageVector = Icons.Rounded.WifiOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp),
              )
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                text = uiState.errorMessage.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(16.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { viewModel.refresh() }) {
                  Text("Retry")
                }
                Button(onClick = onOpenDownloads) {
                  Icon(
                    imageVector = Icons.Rounded.DownloadForOffline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Open Downloads")
                }
              }
            }
          }
        }

        uiState.activeTab == HomeFeedTab.SUBSCRIPTIONS && uiState.videos.isEmpty() -> {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(
                imageVector = Icons.Rounded.Subscriptions,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp),
              )
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                text = "No channel subscriptions yet.\nSubscribe to any creator locally without signing in.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(16.dp))
              Button(onClick = onOpenSearch) {
                Text("Find Creators")
              }
            }
          }
        }

        else -> {
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .testTag("home_video_list"),
            contentPadding = PaddingValues(bottom = 16.dp),
          ) {
            items(
              items = uiState.videos,
              key = { it.id + "_" + it.url },
              contentType = { "video_card" },
            ) { video ->
              val isDownloaded = uiState.downloadedIds.contains(video.id)
              VideoCard(
                video = video,
                isDownloaded = isDownloaded,
                onClick = { onVideoClick(video) },
                onChannelClick = if (video.channelUrl.isNotBlank()) {
                  { onChannelClick(video.channelUrl, video.channelName) }
                } else {
                  null
                },
                // Already saved: open it (plays offline). Otherwise go straight to quality options.
                onDownloadClick = {
                  if (isDownloaded) onVideoClick(video) else onDownloadClick(video)
                },
              )
            }
          }
        }
      }
    }
  }
}
