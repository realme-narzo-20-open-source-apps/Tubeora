package com.opentube.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.opentube.app.player.PlayerUiState
import com.opentube.app.ui.theme.CrimsonRed
import com.opentube.app.ui.theme.EmeraldAccent

@Composable
fun MiniPlayerBar(
  state: PlayerUiState,
  onExpandClick: () -> Unit,
  onPlayPauseClick: () -> Unit,
  onCloseClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val video = state.currentVideo ?: return
  val progress = if (state.durationMs > 0L) {
    (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant,
    tonalElevation = 4.dp,
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onExpandClick),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      LinearProgressIndicator(
        progress = { progress },
        color = CrimsonRed,
        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
        modifier = Modifier
          .fillMaxWidth()
          .height(2.dp),
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        Box(
          modifier = Modifier
            .width(68.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surface),
        ) {
          AsyncImage(
            model = video.thumbnailUrl,
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
          )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = video.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.isOfflinePlayback) {
              Icon(
                imageVector = Icons.Rounded.OfflinePin,
                contentDescription = "Downloaded",
                tint = EmeraldAccent,
                modifier = Modifier.size(13.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
              text = video.channelName,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        IconButton(onClick = onPlayPauseClick) {
          Icon(
            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (state.isPlaying) "Pause" else "Play",
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }

        IconButton(onClick = onCloseClick) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Close player",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
