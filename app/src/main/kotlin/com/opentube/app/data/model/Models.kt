package com.opentube.app.data.model

import kotlinx.serialization.Serializable

@Serializable
data class VideoSummary(
  val id: String,
  val url: String,
  val title: String,
  val channelName: String,
  val channelUrl: String = "",
  val channelAvatarUrl: String? = null,
  val thumbnailUrl: String? = null,
  val durationSeconds: Long = 0L,
  val viewCount: Long = -1L,
  val uploadDateText: String = "",
  val isLive: Boolean = false,
  val isShort: Boolean = false,
)

data class StreamOption(
  val url: String,
  val resolutionLabel: String,
  val height: Int,
  val fps: Int,
  val mimeType: String,
  val codec: String,
  val bitrate: Int,
  val contentLengthBytes: Long,
  val isVideoOnly: Boolean,
  val isHardwareAccelerated: Boolean,
)

data class AudioOption(
  val url: String,
  val bitrate: Int,
  val mimeType: String,
  val codec: String,
  val contentLengthBytes: Long,
)

data class SubtitleOption(
  val url: String,
  val languageTag: String,
  val displayName: String,
  val mimeType: String,
)

data class VideoChapter(
  val title: String,
  val startSeconds: Long,
)

data class SponsorSegment(
  val uuid: String,
  val category: String,
  val startSeconds: Double,
  val endSeconds: Double,
)

data class VideoDetails(
  val summary: VideoSummary,
  /** HTML; render with [com.opentube.app.ui.components.rememberHtmlText]. */
  val description: String,
  val subscriberCount: Long,
  val likeCount: Long,
  val videoStreams: List<StreamOption>,
  val audioStreams: List<AudioOption>,
  val muxedStreams: List<StreamOption>,
  val subtitles: List<SubtitleOption>,
  val chapters: List<VideoChapter>,
  val relatedVideos: List<VideoSummary>,
  val isLive: Boolean,
)

data class ChannelDetails(
  val url: String,
  val name: String,
  val avatarUrl: String?,
  val bannerUrl: String?,
  val subscriberCount: Long,
  val description: String,
  val videos: List<VideoSummary>,
)

data class CommentItem(
  val id: String,
  val author: String,
  val authorAvatarUrl: String?,
  /** HTML; render with [com.opentube.app.ui.components.rememberHtmlText]. */
  val text: String,
  val likeCount: Long,
  val timeText: String,
  val replyCount: Int,
)

sealed interface SearchResultItem {
  val key: String

  data class Video(val video: VideoSummary) : SearchResultItem {
    override val key: String = "v_${video.id}_${video.url}"
  }

  data class Channel(
    val name: String,
    val url: String,
    val avatarUrl: String?,
    val subscriberCount: Long,
    val description: String,
  ) : SearchResultItem {
    override val key: String = "c_$url"
  }

  data class Playlist(
    val name: String,
    val url: String,
    val uploaderName: String,
    val thumbnailUrl: String?,
    val streamCount: Long,
  ) : SearchResultItem {
    override val key: String = "p_$url"
  }
}

enum class DownloadStatus {
  QUEUED,
  DOWNLOADING,
  MUXING,
  COMPLETED,
  PAUSED,
  FAILED,
}

enum class DownloadMediaType {
  VIDEO_MP4,
  AUDIO_M4A,
}

enum class QualityPreset(val label: String, val maxHeight: Int) {
  AUTO("Auto (Optimized)", 720),
  HD_1080("1080p Full HD", 1080),
  HD_720("720p HD", 720),
  SD_480("480p SD", 480),
  SD_360("360p Data Saver", 360),
  AUDIO_ONLY("Audio Only", 0),
}

enum class ThemePreference {
  SYSTEM,
  DARK,
  LIGHT,
}
