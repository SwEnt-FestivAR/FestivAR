// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapStateScreensTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var backCalls = 0
  private var retryCalls = 0

  private fun showLoading() {
    composeTestRule.setContent {
      AppTheme { MapLoadingScreen(title = TITLE, onBack = { backCalls++ }) }
    }
  }

  private fun showError() {
    composeTestRule.setContent {
      AppTheme {
        MapErrorScreen(
            title = TITLE,
            message = MESSAGE,
            hint = HINT,
            onBack = { backCalls++ },
            onRetry = { retryCalls++ },
        )
      }
    }
  }

  /** Breaks if the loading screen loses its spinner, its title or its back button. */
  @Test
  fun loadingScreen_showsTheSpinnerTheTitleAndTheBackButton() {
    showLoading()

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithText(TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.ERROR).assertDoesNotExist()
  }

  /** Breaks if the back button of the loading screen does not call the back callback, once. */
  @Test
  fun loadingScreen_backButtonCallsOnBackOnce() {
    showLoading()

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /** Breaks if the error screen shows other texts than the title, message and hint it is given. */
  @Test
  fun errorScreen_showsTheTitleTheMessageAndTheHintItIsGiven() {
    showError()

    composeTestRule.onNodeWithText(TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithText(MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithText(HINT).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.LOADING).assertDoesNotExist()
  }

  /** Breaks if the retry button of the error screen does not call the retry callback, once. */
  @Test
  fun errorScreen_retryButtonCallsOnRetryOnce() {
    showError()

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.RETRY).performClick()

    assertEquals(1, retryCalls)
    assertEquals(0, backCalls)
  }

  /** Breaks if the back button of the error screen does not call the back callback, once. */
  @Test
  fun errorScreen_backButtonCallsOnBackOnce() {
    showError()

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
    assertEquals(0, retryCalls)
  }

  private companion object {
    const val TITLE = "Sample map"
    const val MESSAGE = "Nothing to show."
    const val HINT = "Try again later."
  }
}
