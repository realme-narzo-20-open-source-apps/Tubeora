package com.opentube.app.ui.channel

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.opentube.app.ui.components.FormatUtils
import com.opentube.app.ui.theme.CrimsonRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(
  channelUrl: String,
  initialName: String,
  viewModel: ChannelViewModel,
  onBack: () -> Unit,
  onVideoClick: (VideoSummary) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(channelUrl) {
    viewModel.load(channelUrl)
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
          text = uiState.channel?.name ?: initialName.ifBlank { "Channel" },
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
    )

    when {
      uiState.isLoading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = CrimsonRed)
        }
      }

      uiState.errorMessage != null -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = uiState.errorMessage.orEmpty(),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = { viewModel.load(channelUrl) }) {
              Text("Retry")
            }
          }
        }
      }

      uiState.channel != null -> {
        val ch = uiState.channel!!
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = 20.dp),
        ) {
          if (!ch.bannerUrl.isNullOrBlank()) {
            item {
              AsyncImage(
                model = ch.bannerUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(110.dp)
                  .background(MaterialTheme.colorScheme.surfaceVariant),
              )
            }
          }

          item {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            ) {
              AsyncImage(
                model = ch.avatarUrl,
                contentDescription = ch.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .size(64.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.surfaceVariant),
              )
              Spacer(modifier = Modifier.width(14.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = ch.name,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                val subs = FormatUtils.formatSubscriberCount(ch.subscriberCount)
                if (subs.isNotBlank()) {
                  Text(
                    text = subs,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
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

            if (ch.description.isNotBlank()) {
              Text(
                text = ch.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
              )
            }

            Text(
              text = "Uploads",
              style = MaterialTheme.typography.titleSmall,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
          }

          items(ch.videos, key = { it.id + "_" + it.url }) { video ->
            CompactVideoRow(
              video = video,
              isDownloaded = uiState.downloadedIds.contains(video.id),
              onClick = { onVideoClick(video) },
            )
          }
        }
      }
    }
  }
}
