package com.opentube.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Sd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.opentube.app.core.DeviceProfile
import com.opentube.app.data.model.VideoDetails
import com.opentube.app.data.network.StreamSelector
import com.opentube.app.ui.theme.EmeraldAccent

data class DownloadQualityChoice(
  val label: String,
  val subtitle: String,
  val targetHeight: Int,
  val audioOnly: Boolean,
  val estimatedBytes: Long,
  val isRecommended: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadQualitySheet(
  details: VideoDetails,
  deviceProfile: DeviceProfile,
  onSelectChoice: (DownloadQualityChoice) -> Unit,
  onDismiss: () -> Unit,
) {
  val choices = buildDownloadChoices(details, deviceProfile)

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(bottom = 24.dp),
    ) {
      Text(
        text = "Download",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
      )
      Text(
        text = details.summary.title,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        modifier = Modifier.padding(horizontal = 20.dp),
      )
      Spacer(modifier = Modifier.height(12.dp))
      HorizontalDivider()

      choices.forEach { choice ->
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelectChoice(choice) }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
          Icon(
            imageVector = when {
              choice.audioOnly -> Icons.Rounded.Audiotrack
              choice.targetHeight >= 720 -> Icons.Rounded.Hd
              else -> Icons.Rounded.Sd
            },
            contentDescription = null,
            tint = if (choice.isRecommended) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = choice.label,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
              )
              if (choice.isRecommended) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                  color = EmeraldAccent.copy(alpha = 0.18f),
                  shape = MaterialTheme.shapes.small,
                ) {
                  Text(
                    text = "Optimized",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldAccent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
              }
            }
            Text(
              text = choice.subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (choice.estimatedBytes > 0L) {
            Text(
              text = FormatUtils.formatBytes(choice.estimatedBytes),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

fun buildDownloadChoices(
  details: VideoDetails,
  profile: DeviceProfile,
): List<DownloadQualityChoice> {
  val heights = StreamSelector.availableVideoHeights(
    details.videoStreams,
    details.muxedStreams,
    profile,
  ).filter { it in listOf(1080, 720, 480, 360, 240) }
    .ifEmpty {
      StreamSelector.availableVideoHeights(details.videoStreams, details.muxedStreams, profile).take(4)
    }

  val list = mutableListOf<DownloadQualityChoice>()
  for (h in heights) {
    val plan = StreamSelector.selectDownloadPlan(
      videoStreams = details.videoStreams,
      muxedStreams = details.muxedStreams,
      audioStreams = details.audioStreams,
      targetHeight = h,
      audioOnly = false,
      profile = profile,
    ) ?: continue
    val isRec = h == profile.recommendedMaxHeight
    list.add(
      DownloadQualityChoice(
        label = plan.qualityLabel,
        subtitle = if (isRec) "Best fit for ${profile.displayLabel.substringBefore(" (")}" else "Standard video",
        targetHeight = h,
        audioOnly = false,
        estimatedBytes = plan.estimatedBytes,
        isRecommended = isRec,
      ),
    )
  }

  val audioPlan = StreamSelector.selectDownloadPlan(
    videoStreams = details.videoStreams,
    muxedStreams = details.muxedStreams,
    audioStreams = details.audioStreams,
    targetHeight = 0,
    audioOnly = true,
    profile = profile,
  )
  if (audioPlan != null) {
    list.add(
      DownloadQualityChoice(
        label = audioPlan.qualityLabel,
        subtitle = "Audio-only M4A for background listening",
        targetHeight = 0,
        audioOnly = true,
        estimatedBytes = audioPlan.estimatedBytes,
        isRecommended = false,
      ),
    )
  }
  return list
}
