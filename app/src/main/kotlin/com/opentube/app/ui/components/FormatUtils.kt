package com.opentube.app.ui.components

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object FormatUtils {

  fun formatDuration(seconds: Long): String {
    if (seconds <= 0L) return "0:00"
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hrs > 0) {
      String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
      String.format(Locale.US, "%d:%02d", mins, secs)
    }
  }

  fun formatMillis(millis: Long): String {
    if (millis <= 0L) return "0:00"
    return formatDuration(millis / 1000L)
  }

  /** For live streams NewPipe reports concurrent viewers, so label them "watching". */
  fun formatViewCount(views: Long, isLive: Boolean = false): String {
    if (views < 0L) return ""
    val suffix = if (isLive) "watching" else "views"
    return when {
      views >= 1_000_000_000L -> "${compact(views / 1_000_000_000.0, 1)}B $suffix"
      views >= 1_000_000L -> "${compact(views / 1_000_000.0, 1)}M $suffix"
      views >= 1_000L -> "${compact(views / 1_000.0, 1)}K $suffix"
      else -> "$views $suffix"
    }
  }

  /** YouTube-style 3 significant digits: "2.22M", "54.1M", "138M". */
  fun formatSubscriberCount(count: Long): String {
    if (count < 0L) return ""
    return when {
      count >= 1_000_000L -> "${compactSignificant(count / 1_000_000.0)}M subscribers"
      count >= 1_000L -> "${compactSignificant(count / 1_000.0)}K subscribers"
      else -> "$count subscribers"
    }
  }

  private fun compactSignificant(value: Double): String {
    val decimals = when {
      value >= 100.0 -> 0
      value >= 10.0 -> 1
      else -> 2
    }
    return compact(value, decimals)
  }

  /** Formats with up to [decimals] places and drops trailing zeros ("5.0" → "5", "54.10" → "54.1"). */
  private fun compact(value: Double, decimals: Int): String {
    val formatted = String.format(Locale.US, "%.${decimals}f", value)
    return if (formatted.contains('.')) formatted.trimEnd('0').trimEnd('.') else formatted
  }

  fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    return when {
      bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
      bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
      bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
      else -> "$bytes B"
    }
  }

  fun formatUploadDate(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""
    return runCatching {
      val parsed = OffsetDateTime.parse(trimmed)
      parsed.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
    }.getOrDefault(trimmed)
  }

  fun extractYouTubeVideoId(urlOrId: String): String {
    val trimmed = urlOrId.trim()
    if (!trimmed.contains("/") && !trimmed.contains("?")) return trimmed
    val patterns = listOf(
      Regex("[?&]v=([a-zA-Z0-9_-]{11})"),
      Regex("youtu\\.be/([a-zA-Z0-9_-]{11})"),
      Regex("youtube\\.com/shorts/([a-zA-Z0-9_-]{11})"),
      Regex("youtube\\.com/embed/([a-zA-Z0-9_-]{11})"),
    )
    for (p in patterns) {
      val match = p.find(trimmed)
      if (match != null) return match.groupValues[1]
    }
    return trimmed
  }
}
