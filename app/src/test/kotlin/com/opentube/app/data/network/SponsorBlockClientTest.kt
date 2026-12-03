package com.opentube.app.data.network

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SponsorBlockClientTest {

  private lateinit var server: MockWebServer
  private lateinit var client: SponsorBlockClient

  @Before
  fun setUp() {
    server = MockWebServer()
    server.start()
    client = SponsorBlockClient(OkHttpClient(), server.url("/").toString().trimEnd('/'))
  }

  @After
  fun tearDown() {
    server.shutdown()
  }

  @Test
  fun fetchSkipSegments_parsesValidSortedSegments() = runTest {
    server.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setBody(
          """
          [
            {"segment":[120.5, 145.0], "category":"sponsor", "UUID":"u2"},
            {"segment":[10.0, 22.0], "category":"intro", "UUID":"u1"},
            {"segment":[50.0, 50.0], "category":"sponsor", "UUID":"invalid_zero_len"}
          ]
          """.trimIndent(),
        ),
    )

    val segments = client.fetchSkipSegments("dQw4w9WgXcQ")
    assertEquals(2, segments.size)
    assertEquals("u1", segments[0].uuid)
    assertEquals("intro", segments[0].category)
    assertEquals(10.0, segments[0].startSeconds, 0.01)
    assertEquals("u2", segments[1].uuid)
  }

  @Test
  fun fetchSkipSegments_returnsEmptyOn404OrError() = runTest {
    server.enqueue(MockResponse().setResponseCode(404))
    val segments = client.fetchSkipSegments("noSegmentsVideo")
    assertTrue(segments.isEmpty())
  }
}
