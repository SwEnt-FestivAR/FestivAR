// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.offline

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflinePreviewTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Breaks if the preview stops showing the offline banner and the greyed out actions. */
  @Test
  fun offlinePreview_showsTheBannerAndTheGreyedOutActions() {
    composeTestRule.setContent { OfflinePreview() }

    composeTestRule.onNodeWithTag(OfflineTestTags.BANNER).assertIsDisplayed()
    composeTestRule.onNodeWithText("Sign in").assertIsNotEnabled()
    composeTestRule
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.NEEDS_SERVER))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("Join").assertIsNotEnabled()
  }
}
