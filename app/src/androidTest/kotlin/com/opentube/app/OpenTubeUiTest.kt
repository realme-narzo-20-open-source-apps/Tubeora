package com.opentube.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OpenTubeUiTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun navigationTabsAndSettings_renderWithoutErrors() {
    composeRule.onNodeWithText("Tubeora").assertIsDisplayed()

    // Navigate to Downloads tab
    composeRule.onNodeWithTag("tab_downloads").performClick()
    composeRule.onNodeWithTag("downloads_title").assertIsDisplayed()

    // Navigate to Library tab
    composeRule.onNodeWithTag("tab_library").performClick()
    composeRule.onNodeWithText("Watch History").assertIsDisplayed()

    // Navigate to Search tab and enter query
    composeRule.onNodeWithTag("tab_search").performClick()
    composeRule.onNodeWithTag("search_input").assertIsDisplayed()
    composeRule.onNodeWithTag("search_input").performTextInput("kotlin")

    // Return Home and open Settings to verify hardware profile card
    composeRule.onNodeWithTag("tab_home").performClick()
    composeRule.onNodeWithTag("home_settings_btn").performClick()
    composeRule.onNodeWithText("Device Hardware Optimization").assertIsDisplayed()
    composeRule.onNodeWithText("SponsorBlock Auto-Skip").assertIsDisplayed()
  }
}
