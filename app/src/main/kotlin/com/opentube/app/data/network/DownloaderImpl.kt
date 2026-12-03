package com.opentube.app.data.network

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException

class DownloaderImpl(
  private val client: OkHttpClient,
) : Downloader() {

  @Throws(IOException::class, ReCaptchaException::class)
  override fun execute(request: Request): Response {
    val method = request.httpMethod()
    val url = request.url()
    val headers = request.headers()
    val dataToSend = request.dataToSend()

    val contentType = headers["Content-Type"]?.firstOrNull()?.toMediaTypeOrNull()
    val requestBody = when {
      dataToSend != null -> dataToSend.toRequestBody(contentType)
      method.equals("POST", ignoreCase = true) || method.equals("PUT", ignoreCase = true) ->
        ByteArray(0).toRequestBody(contentType)
      else -> null
    }

    val okRequestBuilder = okhttp3.Request.Builder()
      .url(url)
      .method(method, requestBody)

    var hasUserAgent = false
    for ((key, values) in headers) {
      if (key.equals("User-Agent", ignoreCase = true)) {
        hasUserAgent = true
      }
      for (value in values) {
        okRequestBuilder.addHeader(key, value)
      }
    }
    if (!hasUserAgent) {
      okRequestBuilder.header("User-Agent", DEFAULT_USER_AGENT)
    }

    client.newCall(okRequestBuilder.build()).execute().use { okResponse ->
      if (okResponse.code == 429) {
        throw ReCaptchaException("reCaptcha Challenge requested", url)
      }
      val bodyString = okResponse.body?.string().orEmpty()
      val finalUrl = okResponse.request.url.toString()
      return Response(
        okResponse.code,
        okResponse.message,
        okResponse.headers.toMultimap(),
        bodyString,
        finalUrl,
      )
    }
  }

  companion object {
    const val DEFAULT_USER_AGENT =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
  }
}
