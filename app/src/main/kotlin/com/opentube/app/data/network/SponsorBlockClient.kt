package com.opentube.app.data.network

import com.opentube.app.data.model.SponsorSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class SponsorBlockClient(
  baseClient: OkHttpClient,
  private val baseUrl: String = "https://sponsor.ajay.app",
) {
  private val client = baseClient.newBuilder()
    .callTimeout(3500, TimeUnit.MILLISECONDS)
    .connectTimeout(2500, TimeUnit.MILLISECONDS)
    .readTimeout(2500, TimeUnit.MILLISECONDS)
    .build()

  private val json = Json { ignoreUnknownKeys = true }

  @Serializable
  private data class RawSegment(
    val segment: List<Double> = emptyList(),
    val category: String = "",
    val UUID: String = "",
  )

  suspend fun fetchSkipSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
    if (videoId.isBlank()) return@withContext emptyList()
    val categories = "[\"sponsor\",\"selfpromo\",\"interaction\",\"intro\",\"outro\"]"
    val url = "$baseUrl/api/skipSegments?videoID=$videoId&categories=$categories"
    val request = Request.Builder()
      .url(url)
      .header("Accept", "application/json")
      .build()

    try {
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) return@withContext emptyList()
        val body = response.body?.string().orEmpty()
        if (body.isBlank()) return@withContext emptyList()
        parseSegments(body)
      }
    } catch (_: Throwable) {
      emptyList()
    }
  }

  internal fun parseSegments(rawJson: String): List<SponsorSegment> {
    return try {
      json.decodeFromString<List<RawSegment>>(rawJson)
        .mapNotNull { item ->
          if (item.segment.size >= 2 && item.segment[1] > item.segment[0]) {
            SponsorSegment(
              uuid = item.UUID,
              category = item.category,
              startSeconds = item.segment[0],
              endSeconds = item.segment[1],
            )
          } else {
            null
          }
        }
        .sortedBy { it.startSeconds }
    } catch (_: Throwable) {
      emptyList()
    }
  }
}
