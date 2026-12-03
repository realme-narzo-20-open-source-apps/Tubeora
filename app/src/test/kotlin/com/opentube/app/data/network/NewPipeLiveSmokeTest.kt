package com.opentube.app.data.network

import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.TimeUnit

/**
 * Live smoke test verifying NewPipeExtractor v0.27.1 against live YouTube endpoints.
 * Gated behind OPENTUBE_LIVE_TEST=1 so deterministic offline unit tests stay fast and reliable.
 */
class NewPipeLiveSmokeTest {

  @Test
  fun liveYouTubeExtraction_fetchesTrendingSearchAndPlayableStreams() {
    assumeTrue(System.getenv("OPENTUBE_LIVE_TEST") == "1")

    val client = OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()
    NewPipe.init(DownloaderImpl(client), Localization("en", "IN"), ContentCountry("IN"))

    val yt = ServiceList.YouTube
    val kioskId = yt.kioskList.defaultKioskId
    println("Available kiosks: ${yt.kioskList.availableKiosks}, default=$kioskId")
    val kioskUrl = yt.kioskList.getListLinkHandlerFactoryByType(kioskId).fromId(kioskId).url
    val trending = KioskInfo.getInfo(yt, kioskUrl)
    println("Trending count: ${trending.relatedItems.size}")

    val searchHandler = yt.searchQHFactory.fromQuery("Big Buck Bunny 60fps Blender", listOf("videos"), "")
    val searchInfo = SearchInfo.getInfo(yt, searchHandler)
    val items = searchInfo.relatedItems.filterIsInstance<StreamInfoItem>()
    assertFalse("Expected search results", items.isEmpty())
    val first = items.first()
    println("First search hit: ${first.name} -> ${first.url}")

    val streamInfo = StreamInfo.getInfo(yt, first.url)
    println(
      "Streams: videoOnly=${streamInfo.videoOnlyStreams.size}, " +
        "muxed=${streamInfo.videoStreams.size}, audio=${streamInfo.audioStreams.size}",
    )
    streamInfo.videoOnlyStreams.forEach {
      println("  V: ${it.height}p${it.fps} mime=${it.format?.mimeType} codec=${it.codec} len=${it.itagItem?.contentLength}")
    }
    streamInfo.audioStreams.forEach {
      println("  A: ${it.averageBitrate}kbps mime=${it.format?.mimeType} codec=${it.codec} len=${it.itagItem?.contentLength}")
    }
    assertTrue(
      "Expected playable video streams",
      streamInfo.videoOnlyStreams.isNotEmpty() || streamInfo.videoStreams.isNotEmpty(),
    )
    assertTrue("Expected playable audio streams", streamInfo.audioStreams.isNotEmpty())

    // Verify YouTube CDN URL responds with HTTP 200/206 on Range byte check
    val testStreamUrl = (streamInfo.videoStreams.firstOrNull() ?: streamInfo.videoOnlyStreams.first()).content
    val rangeReq = Request.Builder()
      .url(testStreamUrl)
      .header("User-Agent", DownloaderImpl.DEFAULT_USER_AGENT)
      .header("Range", "bytes=0-1023")
      .build()
    client.newCall(rangeReq).execute().use { resp ->
      println("CDN range probe status: ${resp.code}, bytes=${resp.body?.bytes()?.size}")
      assertTrue("Expected HTTP 200 or 206 from CDN, got ${resp.code}", resp.code in listOf(200, 206))
    }
  }
}
