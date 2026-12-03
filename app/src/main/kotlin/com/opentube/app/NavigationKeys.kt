package com.opentube.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object HomeKey : NavKey

@Serializable data object SearchKey : NavKey

@Serializable data object DownloadsKey : NavKey

@Serializable data object LibraryKey : NavKey

@Serializable data object SettingsKey : NavKey

@Serializable
data class PlayerKey(
  val videoId: String,
  val videoUrl: String,
  val title: String = "",
  val channelName: String = "",
  val thumbnailUrl: String? = null,
  val durationSeconds: Long = 0L,
  val startOffline: Boolean = false,
  val openDownloadOptions: Boolean = false,
) : NavKey

@Serializable
data class ChannelKey(
  val channelUrl: String,
  val channelName: String = "",
) : NavKey

@Serializable
data class PlaylistKey(
  val playlistUrl: String,
  val playlistName: String = "",
) : NavKey
