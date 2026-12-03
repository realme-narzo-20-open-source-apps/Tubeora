package com.opentube.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.opentube.app.BuildConfig
import com.opentube.app.core.DeviceProfile
import com.opentube.app.data.local.SettingsStore
import com.opentube.app.data.model.QualityPreset
import com.opentube.app.data.model.ThemePreference
import com.opentube.app.ui.theme.EmeraldAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoilApi::class)
@Composable
fun SettingsScreen(
  settingsStore: SettingsStore,
  deviceProfile: DeviceProfile,
  onClearHistory: () -> Unit,
  onBack: () -> Unit,
) {
  val settings by settingsStore.settings.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var showQualityDialog by remember { mutableStateOf(false) }
  var showRegionDialog by remember { mutableStateOf(false) }
  var showClearHistoryDialog by remember { mutableStateOf(false) }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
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
            text = "Settings",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          )
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .background(MaterialTheme.colorScheme.background)
        .padding(bottom = 24.dp),
    ) {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp),
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Memory,
              contentDescription = null,
              tint = EmeraldAccent,
            )
            Spacer(modifier = Modifier.padding(4.dp))
            Text(
              text = "Device Hardware Optimization",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = deviceProfile.displayLabel,
            style = MaterialTheme.typography.bodyMedium,
          )
          val codecs = buildList {
            if (deviceProfile.codecSupport.avc) add("H.264/AVC")
            if (deviceProfile.codecSupport.vp9) add("VP9")
            if (deviceProfile.codecSupport.hevc) add("HEVC")
            if (deviceProfile.codecSupport.av1) add("AV1")
          }.joinToString(", ")
          Text(
            text = "RAM: ${deviceProfile.totalRamMb} MB · Display: ${deviceProfile.screenWidthPx}×${deviceProfile.screenHeightPx}\n" +
              "HW Decoders: $codecs\n" +
              "AV1 software fallback skipped: ${deviceProfile.avoidSoftwareAv1} · ExoBuffer cap: ${deviceProfile.exoTargetBufferBytes / (1024 * 1024)} MB",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      SectionTitle("Playback & Quality")

      SettingRow(
        title = "Default Video Quality",
        subtitle = settings.qualityPreset.label,
        onClick = { showQualityDialog = true },
      )

      SettingRow(
        title = "Trending & Content Region",
        subtitle = settings.regionCode,
        onClick = { showRegionDialog = true },
      )

      SwitchSettingRow(
        title = "SponsorBlock Auto-Skip",
        subtitle = "Skip embedded sponsor reads, intros & self-promos",
        checked = settings.sponsorBlockEnabled,
        onCheckedChange = settingsStore::setSponsorBlockEnabled,
      )

      SwitchSettingRow(
        title = "Background Playback",
        subtitle = "Keep audio playing with lockscreen media controls",
        checked = settings.backgroundPlaybackEnabled,
        onCheckedChange = settingsStore::setBackgroundPlaybackEnabled,
      )

      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
      SectionTitle("Downloads & Privacy")

      SwitchSettingRow(
        title = "Download Over Wi-Fi Only",
        subtitle = "Pause cellular downloads automatically",
        checked = settings.wifiOnlyDownloads,
        onCheckedChange = settingsStore::setWifiOnlyDownloads,
      )

      SwitchSettingRow(
        title = "Pause Local Watch History",
        subtitle = "History is always stored only on this device",
        checked = settings.pauseWatchHistory,
        onCheckedChange = settingsStore::setPauseWatchHistory,
      )

      SettingRow(
        title = "Clear Watch History",
        subtitle = "Remove locally recorded watch history",
        onClick = { showClearHistoryDialog = true },
      )

      SettingRow(
        title = "Clear Thumbnail Cache",
        subtitle = "Free cached thumbnail storage",
        onClick = {
          scope.launch(Dispatchers.IO) {
            context.imageLoader.diskCache?.clear()
          }
          context.imageLoader.memoryCache?.clear()
          scope.launch { snackbarHostState.showSnackbar("Image cache cleared") }
        },
      )

      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
      SectionTitle("Appearance")

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
      ) {
        ThemePreference.entries.forEach { pref ->
          FilterChip(
            selected = settings.themePreference == pref,
            onClick = { settingsStore.setThemePreference(pref) },
            label = { Text(pref.name.lowercase().replaceFirstChar { it.uppercase() }) },
          )
        }
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
      SectionTitle("About")
      SettingRow(
        title = "Tubeora v${BuildConfig.VERSION_NAME}",
        subtitle = "Powered by NewPipeExtractor & AndroidX Media3",
        onClick = null,
      )
    }
  }

  if (showQualityDialog) {
    AlertDialog(
      onDismissRequest = { showQualityDialog = false },
      title = { Text("Default Quality") },
      text = {
        Column {
          QualityPreset.entries.forEach { preset ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  settingsStore.setQualityPreset(preset)
                  showQualityDialog = false
                }
                .padding(vertical = 6.dp),
            ) {
              RadioButton(
                selected = settings.qualityPreset == preset,
                onClick = {
                  settingsStore.setQualityPreset(preset)
                  showQualityDialog = false
                },
              )
              Text(text = preset.label, style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showQualityDialog = false }) { Text("Close") }
      },
    )
  }

  if (showClearHistoryDialog) {
    AlertDialog(
      onDismissRequest = { showClearHistoryDialog = false },
      title = { Text("Clear watch history?") },
      text = { Text("This removes every video from your local watch history and resume positions. It can't be undone.") },
      confirmButton = {
        TextButton(
          onClick = {
            showClearHistoryDialog = false
            onClearHistory()
            scope.launch { snackbarHostState.showSnackbar("Watch history cleared") }
          },
        ) { Text("Clear") }
      },
      dismissButton = {
        TextButton(onClick = { showClearHistoryDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showRegionDialog) {
    val regions = listOf(
      "IN" to "India (IN)",
      "US" to "United States (US)",
      "GB" to "United Kingdom (GB)",
      "CA" to "Canada (CA)",
      "AU" to "Australia (AU)",
      "JP" to "Japan (JP)",
      "DE" to "Germany (DE)",
    )
    AlertDialog(
      onDismissRequest = { showRegionDialog = false },
      title = { Text("Content Region") },
      text = {
        Column {
          regions.forEach { (code, name) ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  settingsStore.setRegionCode(code)
                  showRegionDialog = false
                }
                .padding(vertical = 6.dp),
            ) {
              RadioButton(
                selected = settings.regionCode == code,
                onClick = {
                  settingsStore.setRegionCode(code)
                  showRegionDialog = false
                },
              )
              Text(text = name, style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showRegionDialog = false }) { Text("Close") }
      },
    )
  }
}

@Composable
private fun SectionTitle(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
  )
}

@Composable
private fun SettingRow(
  title: String,
  subtitle: String,
  onClick: (() -> Unit)?,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .let { if (onClick != null) it.clickable(onClick = onClick) else it }
      .padding(horizontal = 16.dp, vertical = 12.dp),
  ) {
    Text(text = title, style = MaterialTheme.typography.bodyLarge)
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun SwitchSettingRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onCheckedChange(!checked) }
      .padding(horizontal = 16.dp, vertical = 10.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, style = MaterialTheme.typography.bodyLarge)
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
