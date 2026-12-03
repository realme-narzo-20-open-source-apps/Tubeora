package com.opentube.app.data.local

import android.content.Context
import android.content.SharedPreferences
import com.opentube.app.data.model.QualityPreset
import com.opentube.app.data.model.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AppSettings(
  val qualityPreset: QualityPreset = QualityPreset.AUTO,
  val regionCode: String = "IN",
  val sponsorBlockEnabled: Boolean = true,
  val backgroundPlaybackEnabled: Boolean = true,
  val wifiOnlyDownloads: Boolean = false,
  val themePreference: ThemePreference = ThemePreference.DARK,
  val pauseWatchHistory: Boolean = false,
)

class SettingsStore(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences("opentube_settings", Context.MODE_PRIVATE)

  private val _settings = MutableStateFlow(load())
  val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  private fun load(): AppSettings {
    val qualityName = prefs.getString(KEY_QUALITY, QualityPreset.AUTO.name) ?: QualityPreset.AUTO.name
    val quality = runCatching { QualityPreset.valueOf(qualityName) }.getOrDefault(QualityPreset.AUTO)
    val themeName = prefs.getString(KEY_THEME, ThemePreference.DARK.name) ?: ThemePreference.DARK.name
    val theme = runCatching { ThemePreference.valueOf(themeName) }.getOrDefault(ThemePreference.DARK)
    return AppSettings(
      qualityPreset = quality,
      regionCode = prefs.getString(KEY_REGION, "IN") ?: "IN",
      sponsorBlockEnabled = prefs.getBoolean(KEY_SPONSOR_BLOCK, true),
      backgroundPlaybackEnabled = prefs.getBoolean(KEY_BACKGROUND_PLAY, true),
      wifiOnlyDownloads = prefs.getBoolean(KEY_WIFI_ONLY, false),
      themePreference = theme,
      pauseWatchHistory = prefs.getBoolean(KEY_PAUSE_HISTORY, false),
    )
  }

  fun setQualityPreset(preset: QualityPreset) {
    prefs.edit().putString(KEY_QUALITY, preset.name).apply()
    _settings.update { it.copy(qualityPreset = preset) }
  }

  fun setRegionCode(regionCode: String) {
    val normalized = regionCode.trim().uppercase().ifBlank { "IN" }
    prefs.edit().putString(KEY_REGION, normalized).apply()
    _settings.update { it.copy(regionCode = normalized) }
  }

  fun setSponsorBlockEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_SPONSOR_BLOCK, enabled).apply()
    _settings.update { it.copy(sponsorBlockEnabled = enabled) }
  }

  fun setBackgroundPlaybackEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_BACKGROUND_PLAY, enabled).apply()
    _settings.update { it.copy(backgroundPlaybackEnabled = enabled) }
  }

  fun setWifiOnlyDownloads(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
    _settings.update { it.copy(wifiOnlyDownloads = enabled) }
  }

  fun setThemePreference(preference: ThemePreference) {
    prefs.edit().putString(KEY_THEME, preference.name).apply()
    _settings.update { it.copy(themePreference = preference) }
  }

  fun setPauseWatchHistory(paused: Boolean) {
    prefs.edit().putBoolean(KEY_PAUSE_HISTORY, paused).apply()
    _settings.update { it.copy(pauseWatchHistory = paused) }
  }

  companion object {
    private const val KEY_QUALITY = "quality_preset"
    private const val KEY_REGION = "region_code"
    private const val KEY_SPONSOR_BLOCK = "sponsor_block"
    private const val KEY_BACKGROUND_PLAY = "background_play"
    private const val KEY_WIFI_ONLY = "wifi_only_downloads"
    private const val KEY_THEME = "theme_preference"
    private const val KEY_PAUSE_HISTORY = "pause_watch_history"
  }
}
