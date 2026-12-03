package com.opentube.app.data.network

import com.opentube.app.core.DeviceProfile
import com.opentube.app.data.local.SettingsStore
import com.opentube.app.data.model.AudioOption
import com.opentube.app.data.model.ChannelDetails
import com.opentube.app.data.model.CommentItem
import com.opentube.app.data.model.SearchResultItem
import com.opentube.app.data.model.StreamOption
import com.opentube.app.data.model.SubtitleOption
import com.opentube.app.data.model.VideoChapter
import com.opentube.app.data.model.VideoDetails
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.ui.components.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream

data class SearchPageResult(
  val items: List<SearchResultItem>,
  val nextPage: Page?,
  val queryUsed: String,
)

enum class SearchFilter(val label: String, val filterValue: String?) {
  ALL("All", null),
  VIDEOS("Videos", "videos"),
  CHANNELS("Channels", "channels"),
  PLAYLISTS("Playlists", "playlists"),
}

interface YouTubeRepository {
  suspend fun getTrending(regionCode: String): Result<List<VideoSummary>>
  suspend fun search(query: String, filter: SearchFilter, page: Page? = null): Result<SearchPageResult>
  suspend fun getSuggestions(query: String): List<String>
  suspend fun getVideoDetails(videoUrlOrId: String): Result<VideoDetails>
  suspend fun getChannelDetails(channelUrl: String): Result<ChannelDetails>
  suspend fun getPlaylistVideos(playlistUrl: String): Result<Pair<String, List<VideoSummary>>>
  suspend fun getComments(videoUrl: String): Result<List<CommentItem>>
}

class NewPipeYouTubeService(
  private val deviceProfile: DeviceProfile,
  private val settingsStore: SettingsStore,
) : YouTubeRepository {

  private fun applyRegion() {
    val region = settingsStore.settings.value.regionCode
    NewPipe.setupLocalization(Localization("en", region), ContentCountry(region))
  }

  override suspend fun getTrending(regionCode: String): Result<List<VideoSummary>> = withContext(Dispatchers.IO) {
    runCatching {
      NewPipe.setupLocalization(Localization("en", regionCode), ContentCountry(regionCode))
      val yt = ServiceList.YouTube
      val kioskList = yt.kioskList
      val available = kioskList.availableKiosks
      val candidates = listOf("Trending", "trending_music", "trending_gaming", kioskList.defaultKioskId)
        .distinct()
        .filter { available.contains(it) }

      var items: List<VideoSummary> = emptyList()
      for (kioskId in candidates) {
        val attempt = runCatching {
          val factory = kioskList.getListLinkHandlerFactoryByType(kioskId)
          val handler = factory.fromId(kioskId)
          val info = KioskInfo.getInfo(yt, handler.url)
          info.relatedItems.mapNotNull { mapStreamInfoItem(it) }
        }.getOrDefault(emptyList())
        if (attempt.isNotEmpty()) {
          items = attempt
          break
        }
      }

      if (items.isNotEmpty()) {
        items
      } else {
        // Fallback query if all trending kiosks return empty for a region
        val fallbackHandler = yt.searchQHFactory.fromQuery("trending music technology", listOf("videos"), "")
        SearchInfo.getInfo(yt, fallbackHandler).relatedItems
          .filterIsInstance<StreamInfoItem>()
          .mapNotNull(::mapStreamInfoItem)
      }
    }
  }

  override suspend fun search(
    query: String,
    filter: SearchFilter,
    page: Page?,
  ): Result<SearchPageResult> = withContext(Dispatchers.IO) {
    runCatching {
      applyRegion()
      val yt = ServiceList.YouTube
      val contentFilters = filter.filterValue?.let { listOf(it) } ?: emptyList()
      val handler = yt.searchQHFactory.fromQuery(query, contentFilters, "")
      if (page == null) {
        val searchInfo = SearchInfo.getInfo(yt, handler)
        SearchPageResult(
          items = searchInfo.relatedItems.mapNotNull(::mapSearchItem),
          nextPage = searchInfo.nextPage,
          queryUsed = query,
        )
      } else {
        val more = SearchInfo.getMoreItems(yt, handler, page)
        SearchPageResult(
          items = more.items.mapNotNull(::mapSearchItem),
          nextPage = more.nextPage,
          queryUsed = query,
        )
      }
    }
  }

  override suspend fun getSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext emptyList()
    runCatching {
      applyRegion()
      ServiceList.YouTube.suggestionExtractor.suggestionList(query).take(8)
    }.getOrDefault(emptyList())
  }

  override suspend fun getVideoDetails(videoUrlOrId: String): Result<VideoDetails> = withContext(Dispatchers.IO) {
    runCatching {
      applyRegion()
      val normalizedUrl = if (videoUrlOrId.startsWith("http")) {
        videoUrlOrId
      } else {
        "https://www.youtube.com/watch?v=$videoUrlOrId"
      }
      val info = StreamInfo.getInfo(ServiceList.YouTube, normalizedUrl)
      val videoId = FormatUtils.extractYouTubeVideoId(info.url.ifBlank { normalizedUrl })

      val summary = VideoSummary(
        id = videoId,
        url = info.url.ifBlank { normalizedUrl },
        title = info.name.orEmpty(),
        channelName = info.uploaderName.orEmpty(),
        channelUrl = info.uploaderUrl.orEmpty(),
        channelAvatarUrl = pickBestImageUrl(info.uploaderAvatars, preferredMaxWidth = 240),
        thumbnailUrl = pickBestImageUrl(info.thumbnails, preferredMaxWidth = 720),
        durationSeconds = info.duration.coerceAtLeast(0L),
        viewCount = info.viewCount,
        uploadDateText = info.textualUploadDate.orEmpty(),
        isLive = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM,
        isShort = info.isShortFormContent,
      )

      val videoOnly = info.videoOnlyStreams.mapNotNull { mapVideoStream(it, isVideoOnly = true) }
      val muxed = info.videoStreams.mapNotNull { mapVideoStream(it, isVideoOnly = false) }
      val audios = info.audioStreams.mapNotNull { audio ->
        val contentUrl = audio.content
        if (contentUrl.isNullOrBlank() || !audio.isUrl) return@mapNotNull null
        val mime = audio.format?.mimeType ?: "audio/mp4"
        val bitrateKbps = when {
          audio.averageBitrate > 0 -> audio.averageBitrate
          audio.bitrate > 0 -> audio.bitrate / 1000
          else -> 128
        }
        AudioOption(
          url = contentUrl,
          bitrate = bitrateKbps,
          mimeType = mime,
          codec = audio.codec.orEmpty(),
          contentLengthBytes = audio.itagItem?.contentLength ?: -1L,
        )
      }

      val subtitles = info.subtitles.mapNotNull { sub ->
        val subUrl = sub.content
        if (subUrl.isNullOrBlank()) return@mapNotNull null
        SubtitleOption(
          url = subUrl,
          languageTag = sub.languageTag.orEmpty().ifBlank { "en" },
          displayName = sub.displayLanguageName.orEmpty().ifBlank { sub.languageTag.orEmpty() },
          mimeType = sub.format?.mimeType ?: "text/vtt",
        )
      }.distinctBy { it.languageTag }

      val chapters = info.streamSegments.map { seg ->
        VideoChapter(
          title = seg.title.orEmpty(),
          startSeconds = seg.startTimeSeconds.toLong(),
        )
      }

      val related = info.relatedItems
        .filterIsInstance<StreamInfoItem>()
        .mapNotNull(::mapStreamInfoItem)

      VideoDetails(
        summary = summary,
        description = info.description.toHtml(),
        subscriberCount = info.uploaderSubscriberCount,
        likeCount = info.likeCount,
        videoStreams = videoOnly,
        audioStreams = audios,
        muxedStreams = muxed,
        subtitles = subtitles,
        chapters = chapters,
        relatedVideos = related,
        isLive = summary.isLive,
      )
    }
  }

  override suspend fun getChannelDetails(channelUrl: String): Result<ChannelDetails> = withContext(Dispatchers.IO) {
    runCatching {
      applyRegion()
      val yt = ServiceList.YouTube
      val channelInfo = ChannelInfo.getInfo(yt, channelUrl)
      val videosTab = channelInfo.tabs.firstOrNull { tab ->
        tab.contentFilters.any { it.equals("videos", ignoreCase = true) } ||
          tab.url.contains("/videos", ignoreCase = true)
      } ?: channelInfo.tabs.firstOrNull()

      val videos = if (videosTab != null) {
        val tabInfo = ChannelTabInfo.getInfo(yt, videosTab)
        tabInfo.relatedItems.filterIsInstance<StreamInfoItem>().mapNotNull(::mapStreamInfoItem)
      } else {
        emptyList()
      }

      ChannelDetails(
        url = channelInfo.url.ifBlank { channelUrl },
        name = channelInfo.name.orEmpty(),
        avatarUrl = pickBestImageUrl(channelInfo.avatars, preferredMaxWidth = 240),
        bannerUrl = pickBestImageUrl(channelInfo.banners, preferredMaxWidth = 1080),
        subscriberCount = channelInfo.subscriberCount,
        description = channelInfo.description.orEmpty(),
        videos = videos,
      )
    }
  }

  override suspend fun getPlaylistVideos(playlistUrl: String): Result<Pair<String, List<VideoSummary>>> =
    withContext(Dispatchers.IO) {
      runCatching {
        applyRegion()
        val info = PlaylistInfo.getInfo(ServiceList.YouTube, playlistUrl)
        val videos = info.relatedItems.mapNotNull(::mapStreamInfoItem)
        info.name.orEmpty() to videos
      }
    }

  override suspend fun getComments(videoUrl: String): Result<List<CommentItem>> = withContext(Dispatchers.IO) {
    runCatching {
      applyRegion()
      val info = CommentsInfo.getInfo(ServiceList.YouTube, videoUrl)
      if (info.isCommentsDisabled) return@runCatching emptyList()
      info.relatedItems.map { item ->
        CommentItem(
          id = item.commentId.orEmpty().ifBlank { "${item.uploaderName}_${item.commentText?.content?.hashCode()}" },
          author = item.uploaderName.orEmpty(),
          authorAvatarUrl = pickBestImageUrl(item.uploaderAvatars, preferredMaxWidth = 120),
          text = item.commentText.toHtml(),
          likeCount = item.likeCount.toLong(),
          timeText = item.textualUploadDate.orEmpty(),
          replyCount = item.replyCount.coerceAtLeast(0),
        )
      }
    }
  }

  private fun mapVideoStream(stream: VideoStream, isVideoOnly: Boolean): StreamOption? {
    val contentUrl = stream.content
    if (contentUrl.isNullOrBlank() || !stream.isUrl) return null
    val mime = stream.format?.mimeType ?: "video/mp4"
    val codec = stream.codec.orEmpty()
    val height = stream.height.takeIf { it > 0 } ?: parseHeightFromResolution(stream.resolution)
    val isAv1 = StreamSelector.isAv1Codec(codec, mime)
    val isHardware = when {
      isAv1 -> deviceProfile.codecSupport.av1
      StreamSelector.isVp9Codec(codec, mime) -> deviceProfile.codecSupport.vp9
      else -> deviceProfile.codecSupport.avc
    }
    return StreamOption(
      url = contentUrl,
      resolutionLabel = stream.resolution.orEmpty().ifBlank { "${height}p" },
      height = height,
      fps = stream.fps.takeIf { it > 0 } ?: 30,
      mimeType = mime,
      codec = codec,
      bitrate = stream.bitrate.takeIf { it > 0 } ?: 0,
      contentLengthBytes = stream.itagItem?.contentLength ?: -1L,
      isVideoOnly = isVideoOnly,
      isHardwareAccelerated = isHardware,
    )
  }

  private fun mapStreamInfoItem(item: StreamInfoItem): VideoSummary? {
    val url = item.url ?: return null
    val id = FormatUtils.extractYouTubeVideoId(url)
    return VideoSummary(
      id = id,
      url = url,
      title = item.name.orEmpty(),
      channelName = item.uploaderName.orEmpty(),
      channelUrl = item.uploaderUrl.orEmpty(),
      channelAvatarUrl = pickBestImageUrl(item.uploaderAvatars, preferredMaxWidth = 160),
      thumbnailUrl = pickBestImageUrl(item.thumbnails, preferredMaxWidth = 720),
      durationSeconds = item.duration.coerceAtLeast(0L),
      viewCount = item.viewCount,
      uploadDateText = item.textualUploadDate.orEmpty(),
      isLive = item.streamType == StreamType.LIVE_STREAM || item.streamType == StreamType.AUDIO_LIVE_STREAM,
      isShort = item.isShortFormContent,
    )
  }

  private fun mapSearchItem(item: org.schabi.newpipe.extractor.InfoItem): SearchResultItem? {
    return when (item) {
      is StreamInfoItem -> mapStreamInfoItem(item)?.let { SearchResultItem.Video(it) }
      is ChannelInfoItem -> SearchResultItem.Channel(
        name = item.name.orEmpty(),
        url = item.url.orEmpty(),
        avatarUrl = pickBestImageUrl(item.thumbnails, preferredMaxWidth = 200),
        subscriberCount = item.subscriberCount,
        description = item.description.orEmpty(),
      )
      is PlaylistInfoItem -> SearchResultItem.Playlist(
        name = item.name.orEmpty(),
        url = item.url.orEmpty(),
        uploaderName = item.uploaderName.orEmpty(),
        thumbnailUrl = pickBestImageUrl(item.thumbnails, preferredMaxWidth = 720),
        streamCount = item.streamCount,
      )
      else -> null
    }
  }

  /**
   * YouTube descriptions and comments usually arrive as HTML, but can fall back to plain text.
   * Normalize everything to HTML so the UI renders line breaks and links the same way.
   */
  private fun Description?.toHtml(): String {
    val raw = this?.content.orEmpty()
    if (raw.isBlank()) return ""
    return when (this?.type) {
      Description.Type.HTML -> raw
      else -> raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\n", "<br>")
    }
  }

  private fun pickBestImageUrl(images: List<Image>?, preferredMaxWidth: Int): String? {
    if (images.isNullOrEmpty()) return null
    val sized = images.filter { it.width > 0 }
    val matching = sized.filter { it.width <= preferredMaxWidth }.maxByOrNull { it.width }
    return (matching ?: sized.minByOrNull { it.width } ?: images.lastOrNull())?.url
  }

  private fun parseHeightFromResolution(resolution: String?): Int {
    if (resolution.isNullOrBlank()) return 0
    val digits = Regex("(\\d+)").find(resolution)?.groupValues?.get(1)?.toIntOrNull()
    return digits ?: 0
  }
}
