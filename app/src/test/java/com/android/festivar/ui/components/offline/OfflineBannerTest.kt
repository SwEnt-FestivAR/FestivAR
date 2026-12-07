// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.offline

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineBannerTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val online = mutableStateOf(true)

  private fun setBanner() {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) { OfflineBanner() }
    }
  }

  /** Breaks if the offline indicator is not shown while the app is offline. */
  @Test
  fun offlineTheBannerIsShown() {
    online.value = false
    setBanner()

    composeTestRule.onNodeWithTag(OfflineTestTags.BANNER).assertIsDisplayed()
  }

  /** Breaks if the offline indicator is shown while the app is online. */
  @Test
  fun onlineTheBannerIsHidden() {
    setBanner()

    composeTestRule.onNodeWithTag(OfflineTestTags.BANNER).assertDoesNotExist()
  }

  /** Breaks if the indicator does not follow the connection when it is lost and comes back. */
  @Test
  fun theBannerFollowsTheConnection() {
    setBanner()

    online.value = false
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(OfflineTestTags.BANNER).assertIsDisplayed()

    online.value = true
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(OfflineTestTags.BANNER).assertDoesNotExist()
  }
}
