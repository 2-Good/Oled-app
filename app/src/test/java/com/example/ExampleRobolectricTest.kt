package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `read app name from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("OLED Music Bridge", appName)
  }

  @Test
  fun `navigate tabs and toggle test mode presets`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("now_playing_card").assertIsDisplayed()

    // Scroll to and enable Test Mode on Dashboard
    composeTestRule.onNodeWithTag("test_mode_switch").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("now_playing_card").performScrollTo()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Midnight City").assertIsDisplayed()

    // Switch to Special Chars preset
    composeTestRule.onNodeWithText("Special Chars").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("send_test_packet_button").performScrollTo().assertIsDisplayed()

    // Navigate to Hardware tab
    composeTestRule.onNodeWithTag("nav_hardware").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("hardware_scan_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("last_transmitted_message").performScrollTo().assertIsDisplayed()

    // Navigate to Settings tab and verify OLED preview
    composeTestRule.onNodeWithTag("nav_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("OLED DISPLAY PREVIEW").assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_arduino_sketch_button").performScrollTo().assertIsDisplayed()
  }
}
