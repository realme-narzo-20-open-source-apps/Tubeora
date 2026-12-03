package com.opentube.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.ui.components.CompactVideoRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
  viewModel: LibraryViewModel,
  onVideoClick: (VideoSummary) -> Unit,
  onChannelClick: (channelUrl: String, channelName: String) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var showClearHistoryDialog by remember { mutableStateOf(false) }

  if (showClearHistoryDialog) {
    AlertDialog(
      onDismissRequest = { showClearHistoryDialog = false },
      title = { Text("Clear watch history?") },
      text = { Text("This removes every video from your local watch history and resume positions. It can't be undone.") },
      confirmButton = {
        TextButton(
          onClick = {
            showClearHistoryDialog = false
            viewModel.clearHistory()
          },
        ) { Text("Clear") }
      },
      dismissButton = {
        TextButton(onClick = { showClearHistoryDialog = false }) { Text("Cancel") }
      },
    )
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
      title = {
        Text(
          text = "Library",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
      },
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 16.dp),
    ) {
      item {
        Text(
          text = "Subscriptions (${uiState.subscriptions.size})",
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
      }

      if (uiState.subscriptions.isEmpty()) {
        item {
          Text(
            text = "No subscriptions saved yet. Subscribe to channels locally on any video.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
          )
        }
      } else {
        item {
          LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            items(uiState.subscriptions, key = { it.channelUrl }) { sub ->
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                  .width(76.dp)
                  .clickable { onChannelClick(sub.channelUrl, sub.channelName) }
                  .padding(vertical = 4.dp),
              ) {
                if (!sub.avatarUrl.isNullOrBlank()) {
                  AsyncImage(
                    model = sub.avatarUrl,
                    contentDescription = sub.channelName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                      .size(54.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.surfaceVariant),
                  )
                } else {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(54.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.primaryContainer),
                  ) {
                    Text(
                      text = sub.channelName.firstOrNull()?.uppercase() ?: "C",
                      style = MaterialTheme.typography.titleMedium,
                    )
                  }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = sub.channelName,
                  style = MaterialTheme.typography.labelSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      item {
        Spacer(modifier = Modifier.height(12.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.History,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Watch History",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
          )
          if (uiState.history.isNotEmpty()) {
            TextButton(onClick = { showClearHistoryDialog = true }) {
              Text("Clear all")
            }
          }
        }
      }

      if (uiState.history.isEmpty()) {
        item {
          Text(
            text = "Videos you watch are saved locally on your device for easy resume.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          )
        }
      } else {
        items(uiState.history, key = { "hist_${it.videoId}" }) { h ->
          val progressFrac = if (h.durationSeconds > 0L && h.positionMs > 0L) {
            (h.positionMs.toFloat() / (h.durationSeconds * 1000f)).coerceIn(0f, 1f)
          } else {
            null
          }
          val summary = VideoSummary(
            id = h.videoId,
            url = h.videoUrl,
            title = h.title,
            channelName = h.channelName,
            channelUrl = h.channelUrl,
            thumbnailUrl = h.thumbnailUrl,
            durationSeconds = h.durationSeconds,
          )
          CompactVideoRow(
            video = summary,
            progressFraction = progressFrac,
            onClick = { onVideoClick(summary) },
            onActionClick = { viewModel.removeHistoryItem(h.videoId) },
            actionIcon = {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remove from history",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            },
          )
        }
      }
    }
  }
}
