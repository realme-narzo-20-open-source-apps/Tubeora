package com.opentube.app.ui.downloads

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opentube.app.data.local.DownloadedVideoEntity
import com.opentube.app.data.model.DownloadStatus
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.ui.components.CompactVideoRow
import com.opentube.app.ui.components.FormatUtils
import com.opentube.app.ui.theme.AmberAccent
import com.opentube.app.ui.theme.CrimsonRed
import com.opentube.app.ui.theme.EmeraldAccent
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
  viewModel: DownloadsViewModel,
  onPlayOffline: (VideoSummary) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(uiState.snackbarMessage) {
    val msg = uiState.snackbarMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearMessage()
    }
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
        title = {
          Column {
            Text(
              text = "Downloads",
              modifier = Modifier.testTag("downloads_title"),
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = "${uiState.totalCompletedCount} saved · ${FormatUtils.formatBytes(uiState.totalStorageUsedBytes)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
    ) {
      OutlinedTextField(
        value = uiState.searchQuery,
        onValueChange = viewModel::setSearchQuery,
        placeholder = { Text("Filter downloads…") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
          if (uiState.searchQuery.isNotEmpty()) {
            IconButton(onClick = { viewModel.setSearchQuery("") }) {
              Icon(Icons.Rounded.Clear, contentDescription = "Clear")
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 4.dp),
      )

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 4.dp),
      ) {
        OfflineFilter.entries.forEach { f ->
          FilterChip(
            selected = uiState.filter == f,
            onClick = { viewModel.setFilter(f) },
            label = { Text(f.label) },
          )
        }
      }

      val libraryEmpty = uiState.activeDownloads.isEmpty() && uiState.totalCompletedCount == 0
      val noMatches = !libraryEmpty && uiState.activeDownloads.isEmpty() && uiState.completedDownloads.isEmpty()
      if (noMatches) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "No matching downloads",
              style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Try another filter or clear the search.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        }
      } else if (libraryEmpty) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .testTag("downloads_empty_state"),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Rounded.DownloadForOffline,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(56.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "No downloads yet",
              style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Tap Download on any video to save it as MP4 or M4A.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .testTag("downloads_list"),
          contentPadding = PaddingValues(bottom = 16.dp),
        ) {
          if (uiState.activeDownloads.isNotEmpty()) {
            item {
              Text(
                text = "Active & Queued",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              )
            }
            items(
              items = uiState.activeDownloads,
              key = { "active_${it.videoId}" },
            ) { item ->
              ActiveDownloadRow(
                item = item,
                onPause = { viewModel.pause(item.videoId) },
                onResume = { viewModel.resume(item.videoId) },
                onDelete = { viewModel.delete(item.videoId) },
              )
            }
          }

          if (uiState.completedDownloads.isNotEmpty()) {
            item {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.OfflinePin,
                  contentDescription = null,
                  tint = EmeraldAccent,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Downloaded",
                  style = MaterialTheme.typography.titleSmall,
                )
              }
            }
            items(
              items = uiState.completedDownloads,
              key = { "done_${it.videoId}" },
            ) { item ->
              CompletedDownloadRow(
                item = item,
                onPlay = {
                  onPlayOffline(
                    VideoSummary(
                      id = item.videoId,
                      url = item.videoUrl,
                      title = item.title,
                      channelName = item.channelName,
                      channelUrl = item.channelUrl,
                      thumbnailUrl = item.thumbnailPath.takeIf { it.isNotBlank() },
                      durationSeconds = item.durationSeconds,
                    ),
                  )
                },
                onExport = { viewModel.exportToShared(item.videoId) },
                onDelete = { viewModel.delete(item.videoId) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ActiveDownloadRow(
  item: DownloadedVideoEntity,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onDelete: () -> Unit,
) {
  val status = item.statusEnum()
  val statusColor = when (status) {
    DownloadStatus.FAILED -> CrimsonRed
    DownloadStatus.PAUSED -> AmberAccent
    DownloadStatus.MUXING -> EmeraldAccent
    else -> MaterialTheme.colorScheme.primary
  }
  val statusText = when (status) {
    DownloadStatus.QUEUED -> "Queued"
    DownloadStatus.DOWNLOADING -> "Downloading ${item.progressPercent}%"
    DownloadStatus.MUXING -> "Merging MP4…"
    DownloadStatus.PAUSED -> "Paused · ${item.progressPercent}%"
    DownloadStatus.FAILED -> item.errorMessage ?: "Failed"
    DownloadStatus.COMPLETED -> "Completed"
  }

  Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(12.dp),
    tonalElevation = 2.dp,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 5.dp),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(2.dp))
          val bytesText = if (item.totalBytes > 0L) {
            " · ${FormatUtils.formatBytes(item.downloadedBytes)} / ${FormatUtils.formatBytes(item.totalBytes)}"
          } else {
            ""
          }
          Text(
            text = "${item.qualityLabel} · $statusText$bytesText",
            style = MaterialTheme.typography.bodySmall,
            color = statusColor,
            maxLines = 2,
          )
        }

        if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED) {
          IconButton(onClick = onPause) {
            Icon(Icons.Rounded.Pause, contentDescription = "Pause download")
          }
        } else if (status == DownloadStatus.PAUSED || status == DownloadStatus.FAILED) {
          IconButton(onClick = onResume) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume download")
          }
        }
        IconButton(onClick = onDelete) {
          Icon(Icons.Rounded.DeleteOutline, contentDescription = "Cancel download")
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      LinearProgressIndicator(
        progress = { (item.progressPercent / 100f).coerceIn(0f, 1f) },
        color = statusColor,
        modifier = Modifier
          .fillMaxWidth()
          .height(5.dp),
      )
    }
  }
}

@Composable
private fun CompletedDownloadRow(
  item: DownloadedVideoEntity,
  onPlay: () -> Unit,
  onExport: () -> Unit,
  onDelete: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val thumbModel: Any? = item.thumbnailPath
    .takeIf { it.isNotBlank() }
    ?.let { File(it).takeIf(File::exists) }
  val progressFrac = if (item.durationSeconds > 0L && item.lastPlayedPositionMs > 0L) {
    (item.lastPlayedPositionMs.toFloat() / (item.durationSeconds * 1000f)).coerceIn(0f, 1f)
  } else {
    null
  }
  val summary = VideoSummary(
    id = item.videoId,
    url = item.videoUrl,
    title = item.title,
    channelName = item.channelName,
    channelUrl = item.channelUrl,
    durationSeconds = item.durationSeconds,
  )

  Box {
    CompactVideoRow(
      video = summary,
      thumbnailModel = thumbModel,
      subtitleExtra = "${item.qualityLabel} · ${FormatUtils.formatBytes(item.fileSizeBytes)}",
      progressFraction = progressFrac,
      isDownloaded = true,
      onClick = onPlay,
      onActionClick = { menuExpanded = true },
      actionIcon = {
        Icon(
          imageVector = Icons.Rounded.MoreVert,
          contentDescription = "Download options",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      },
    )

    Box(modifier = Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 36.dp)) {
      DropdownMenu(
        expanded = menuExpanded,
        onDismissRequest = { menuExpanded = false },
      ) {
        DropdownMenuItem(
          text = { Text("Play") },
          leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
          onClick = {
            menuExpanded = false
            onPlay()
          },
        )
        DropdownMenuItem(
          text = { Text("Save to Movies / Music") },
          leadingIcon = { Icon(Icons.Rounded.SaveAlt, contentDescription = null) },
          onClick = {
            menuExpanded = false
            onExport()
          },
        )
        DropdownMenuItem(
          text = { Text("Delete download") },
          leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
          onClick = {
            menuExpanded = false
            onDelete()
          },
        )
      }
    }
  }
}
