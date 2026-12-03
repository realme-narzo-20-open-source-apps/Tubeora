package com.opentube.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.ui.theme.CrimsonRed
import com.opentube.app.ui.theme.EmeraldAccent

@Composable
fun VideoCard(
  video: VideoSummary,
  isDownloaded: Boolean,
  onClick: () -> Unit,
  onChannelClick: (() -> Unit)? = null,
  onDownloadClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f)
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
      AsyncImage(
        model = video.thumbnailUrl,
        contentDescription = video.title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
      )

      if (isDownloaded) {
        Surface(
          color = EmeraldAccent.copy(alpha = 0.92f),
          shape = RoundedCornerShape(6.dp),
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.DownloadDone,
              contentDescription = null,
              tint = Color(0xFF002112),
              modifier = Modifier.size(13.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = "Downloaded",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF002112),
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }

      val durationText = when {
        video.isLive -> "LIVE"
        video.durationSeconds > 0L -> FormatUtils.formatDuration(video.durationSeconds)
        else -> null
      }
      if (durationText != null) {
        Surface(
          color = if (video.isLive) CrimsonRed else Color.Black.copy(alpha = 0.78f),
          shape = RoundedCornerShape(6.dp),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(8.dp),
        ) {
          Text(
            text = durationText,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.Top,
    ) {
      if (!video.channelAvatarUrl.isNullOrBlank()) {
        AsyncImage(
          model = video.channelAvatarUrl,
          contentDescription = video.channelName,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .let { mod ->
              if (onChannelClick != null && video.channelUrl.isNotBlank()) {
                mod.clickable(onClick = onChannelClick)
              } else {
                mod
              }
            },
        )
        Spacer(modifier = Modifier.width(10.dp))
      } else {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .let { mod ->
              if (onChannelClick != null && video.channelUrl.isNotBlank()) {
                mod.clickable(onClick = onChannelClick)
              } else {
                mod
              }
            },
        ) {
          Text(
            text = video.channelName.firstOrNull()?.uppercase() ?: "O",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = video.title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        val metaParts = buildList {
          if (video.channelName.isNotBlank()) add(video.channelName)
          val views = FormatUtils.formatViewCount(video.viewCount, isLive = video.isLive)
          if (views.isNotBlank()) add(views)
          val dateText = FormatUtils.formatUploadDate(video.uploadDateText)
          if (dateText.isNotBlank()) add(dateText)
        }
        Text(
          text = metaParts.joinToString(" · "),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (onDownloadClick != null) {
        IconButton(
          onClick = onDownloadClick,
          modifier = Modifier.size(36.dp),
        ) {
          Icon(
            imageVector = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
            contentDescription = if (isDownloaded) "Play download" else "Download video",
            tint = if (isDownloaded) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
fun CompactVideoRow(
  video: VideoSummary,
  thumbnailModel: Any? = video.thumbnailUrl,
  subtitleExtra: String? = null,
  progressFraction: Float? = null,
  isDownloaded: Boolean = false,
  onClick: () -> Unit,
  onActionClick: (() -> Unit)? = null,
  actionIcon: @Composable (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .width(148.dp)
        .aspectRatio(16f / 9f)
        .clip(RoundedCornerShape(8.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
      AsyncImage(
        model = thumbnailModel,
        contentDescription = video.title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
      )

      val durationText = when {
        video.isLive -> "LIVE"
        video.durationSeconds > 0L -> FormatUtils.formatDuration(video.durationSeconds)
        else -> null
      }
      if (durationText != null) {
        Surface(
          color = if (video.isLive) CrimsonRed else Color.Black.copy(alpha = 0.78f),
          shape = RoundedCornerShape(4.dp),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(5.dp),
        ) {
          Text(
            text = durationText,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
          )
        }
      }

      if (progressFraction != null && progressFraction > 0.01f) {
        LinearProgressIndicator(
          progress = { progressFraction.coerceIn(0f, 1f) },
          color = CrimsonRed,
          trackColor = Color.Black.copy(alpha = 0.4f),
          modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .align(Alignment.BottomCenter),
        )
      }
    }

    Spacer(modifier = Modifier.width(10.dp))

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.Center,
    ) {
      Text(
        text = video.title,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(3.dp))
      val line = buildList {
        if (video.channelName.isNotBlank()) add(video.channelName)
        if (!subtitleExtra.isNullOrBlank()) add(subtitleExtra)
        else {
          val v = FormatUtils.formatViewCount(video.viewCount, isLive = video.isLive)
          if (v.isNotBlank()) add(v)
        }
      }.joinToString(" · ")
      Text(
        text = line,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (isDownloaded) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "Downloaded",
          style = MaterialTheme.typography.labelSmall,
          color = EmeraldAccent,
        )
      }
    }

    if (onActionClick != null) {
      IconButton(onClick = onActionClick) {
        if (actionIcon != null) {
          actionIcon()
        } else {
          Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = "Options",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
