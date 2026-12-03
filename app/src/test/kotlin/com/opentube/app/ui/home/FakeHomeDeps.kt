package com.opentube.app.ui.home

import com.opentube.app.data.local.DownloadDao
import com.opentube.app.data.local.DownloadedVideoEntity
import com.opentube.app.data.local.SubscriptionDao
import com.opentube.app.data.local.SubscriptionEntity
import com.opentube.app.data.model.ChannelDetails
import com.opentube.app.data.model.CommentItem
import com.opentube.app.data.model.VideoDetails
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.data.network.SearchFilter
import com.opentube.app.data.network.SearchPageResult
import com.opentube.app.data.network.YouTubeRepository
import com.opentube.app.testutil.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.schabi.newpipe.extractor.Page

class FakeYouTubeRepository : YouTubeRepository {
  var trendingResult: Result<List<VideoSummary>> = Result.success(emptyList())
  var searchResult: Result<SearchPageResult> = Result.success(SearchPageResult(emptyList(), null, ""))
  var suggestions: List<String> = emptyList()
  var channelResult: Result<ChannelDetails> = Result.failure(IllegalStateException("unused"))
  var videoDetailsResult: Result<VideoDetails> = Result.failure(IllegalStateException("unused"))

  override suspend fun getTrending(regionCode: String) = trendingResult
  override suspend fun search(query: String, filter: SearchFilter, page: Page?) = searchResult
  override suspend fun getSuggestions(query: String) = suggestions
  override suspend fun getVideoDetails(videoUrlOrId: String) = videoDetailsResult
  override suspend fun getChannelDetails(channelUrl: String) = channelResult
  override suspend fun getPlaylistVideos(playlistUrl: String) = Result.success("" to emptyList<VideoSummary>())
  override suspend fun getComments(videoUrl: String) = Result.success(emptyList<CommentItem>())
}

class FakeDownloadDao : DownloadDao {
  val rows = MutableStateFlow<List<DownloadedVideoEntity>>(emptyList())
  override fun observeAll(): Flow<List<DownloadedVideoEntity>> = rows
  override fun observeCompleted(): Flow<List<DownloadedVideoEntity>> =
    rows.map { list -> list.filter { it.status == "COMPLETED" } }
  override fun observeById(videoId: String): Flow<DownloadedVideoEntity?> =
    rows.map { list -> list.firstOrNull { it.videoId == videoId } }
  override suspend fun getById(videoId: String) = rows.value.firstOrNull { it.videoId == videoId }
  override suspend fun getAllOnce() = rows.value
  override suspend fun upsert(entity: DownloadedVideoEntity) {
    rows.value = rows.value.filterNot { it.videoId == entity.videoId } + entity
  }
  override suspend fun updateProgress(videoId: String, status: String, progressPercent: Int, downloadedBytes: Long, totalBytes: Long, errorMessage: String?) {}
  override suspend fun markCompleted(videoId: String, filePath: String, fileSizeBytes: Long, qualityLabel: String) {}
  override suspend fun updateLastPlayedPosition(videoId: String, positionMs: Long) {}
  override suspend fun deleteById(videoId: String) {
    rows.value = rows.value.filterNot { it.videoId == videoId }
  }
}

class FakeSubscriptionDao : SubscriptionDao {
  val subs = MutableStateFlow<List<SubscriptionEntity>>(emptyList())
  override fun observeAll(): Flow<List<SubscriptionEntity>> = subs
  override suspend fun getAllOnce() = subs.value
  override fun observeIsSubscribed(channelUrl: String): Flow<Boolean> =
    MutableStateFlow(subs.value.any { it.channelUrl == channelUrl })
  override suspend fun isSubscribed(channelUrl: String) = subs.value.any { it.channelUrl == channelUrl }
  override suspend fun upsert(entity: SubscriptionEntity) {
    subs.value = subs.value.filterNot { it.channelUrl == entity.channelUrl } + entity
  }
  override suspend fun deleteByUrl(channelUrl: String) {
    subs.value = subs.value.filterNot { it.channelUrl == channelUrl }
  }
}
