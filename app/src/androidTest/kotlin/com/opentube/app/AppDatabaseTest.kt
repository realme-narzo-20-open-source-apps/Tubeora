package com.opentube.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opentube.app.data.local.AppDatabase
import com.opentube.app.data.local.DownloadedVideoEntity
import com.opentube.app.data.local.SearchHistoryEntity
import com.opentube.app.data.local.SubscriptionEntity
import com.opentube.app.data.local.WatchHistoryEntity
import com.opentube.app.data.model.DownloadMediaType
import com.opentube.app.data.model.DownloadStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {

  private lateinit var db: AppDatabase

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  @After
  fun teardown() {
    db.close()
  }

  @Test
  fun downloadLifecycle_persistsProgressCompletionAndResumePosition() = runTest {
    val dao = db.downloadDao()
    dao.upsert(
      DownloadedVideoEntity(
        videoId = "abc123",
        videoUrl = "https://www.youtube.com/watch?v=abc123",
        title = "Narzo 20 Demo",
        channelName = "OpenTube",
        channelUrl = "https://youtube.com/@opentube",
        durationSeconds = 120L,
        qualityLabel = "720p MP4",
        targetHeight = 720,
        mediaType = DownloadMediaType.VIDEO_MP4.name,
        filePath = "",
        thumbnailPath = "",
        status = DownloadStatus.QUEUED.name,
        progressPercent = 0,
        downloadedBytes = 0L,
        totalBytes = 10_000L,
        fileSizeBytes = 0L,
      ),
    )

    dao.updateProgress("abc123", DownloadStatus.DOWNLOADING.name, 50, 5_000L, 10_000L, null)
    val mid = dao.getById("abc123")
    assertNotNull(mid)
    assertEquals(DownloadStatus.DOWNLOADING, mid!!.statusEnum())
    assertEquals(50, mid.progressPercent)

    dao.markCompleted("abc123", "/data/offline/abc123.mp4", 9_800L, "720p MP4")
    dao.updateLastPlayedPosition("abc123", 45_000L)

    val completed = dao.observeCompleted().first()
    assertEquals(1, completed.size)
    assertEquals(45_000L, completed.first().lastPlayedPositionMs)
    assertEquals("/data/offline/abc123.mp4", completed.first().filePath)
  }

  @Test
  fun subscriptionsAndHistory_insertAndDeleteCleanly() = runTest {
    val subDao = db.subscriptionDao()
    subDao.upsert(SubscriptionEntity("https://youtube.com/@c1", "Creator One", null, 50_000L))
    assertTrue(subDao.isSubscribed("https://youtube.com/@c1"))
    subDao.deleteByUrl("https://youtube.com/@c1")
    assertFalse(subDao.isSubscribed("https://youtube.com/@c1"))

    val histDao = db.historyDao()
    histDao.upsert(
      WatchHistoryEntity(
        videoId = "v1",
        videoUrl = "https://youtube.com/watch?v=v1",
        title = "History Video",
        channelName = "C1",
        channelUrl = "https://youtube.com/@c1",
        thumbnailUrl = null,
        durationSeconds = 300L,
        positionMs = 15_000L,
      ),
    )
    assertEquals(1, histDao.observeRecent().first().size)
    histDao.clearAll()
    assertEquals(0, histDao.observeRecent().first().size)

    val searchDao = db.searchHistoryDao()
    searchDao.upsert(SearchHistoryEntity("android kotlin"))
    assertEquals("android kotlin", searchDao.observeRecent().first().first().query)
  }
}
