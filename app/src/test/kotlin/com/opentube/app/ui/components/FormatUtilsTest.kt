package com.opentube.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatUtilsTest {
  @Test
  fun formatDuration_formatsMinutesAndHours() {
    assertEquals("0:00", FormatUtils.formatDuration(0L))
    assertEquals("1:05", FormatUtils.formatDuration(65L))
    assertEquals("1:02:03", FormatUtils.formatDuration(3723L))
  }

  @Test
  fun formatViewCount_formatsCompactCounts() {
    assertEquals("540 views", FormatUtils.formatViewCount(540L))
    assertEquals("12.5K views", FormatUtils.formatViewCount(12_500L))
    assertEquals("3.4M views", FormatUtils.formatViewCount(3_400_000L))
    assertEquals("5M views", FormatUtils.formatViewCount(5_000_000L))
    assertEquals("18.8K watching", FormatUtils.formatViewCount(18_800L, isLive = true))
  }

  @Test
  fun formatSubscriberCount_usesThreeSignificantDigitsWithoutTrailingZeros() {
    assertEquals("2.22M subscribers", FormatUtils.formatSubscriberCount(2_220_000L))
    assertEquals("54.1M subscribers", FormatUtils.formatSubscriberCount(54_100_000L))
    assertEquals("15.8M subscribers", FormatUtils.formatSubscriberCount(15_800_000L))
    assertEquals("138M subscribers", FormatUtils.formatSubscriberCount(138_400_000L))
    assertEquals("125K subscribers", FormatUtils.formatSubscriberCount(125_000L))
    assertEquals("57.7K subscribers", FormatUtils.formatSubscriberCount(57_700L))
    assertEquals("999 subscribers", FormatUtils.formatSubscriberCount(999L))
  }

  @Test
  fun formatUploadDate_formatsIsoDateOrKeepsRelativeText() {
    assertEquals("Apr 23, 2005", FormatUtils.formatUploadDate("2005-04-23T20:31:52-07:00"))
    assertEquals("2 days ago", FormatUtils.formatUploadDate("2 days ago"))
  }

  @Test
  fun extractYouTubeVideoId_handlesWatchShortAndDirectIds() {
    assertEquals("dQw4w9WgXcQ", FormatUtils.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=12s"))
    assertEquals("dQw4w9WgXcQ", FormatUtils.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", FormatUtils.extractYouTubeVideoId("https://youtube.com/shorts/dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", FormatUtils.extractYouTubeVideoId("dQw4w9WgXcQ"))
  }
}
