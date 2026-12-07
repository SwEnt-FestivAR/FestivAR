// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Renders the previews of the map state screens, so that one that stops rendering fails a test. */
@RunWith(AndroidJUnit4::class)
class MapStateScreensPreviewsTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Breaks if the loading preview stops showing the spinner. */
  @Test
  fun loadingPreview_showsTheSpinner() {
    composeTestRule.setContent { MapLoadingScreenPreview() }

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.LOADING).assertIsDisplayed()
  }

  /** Breaks if the error preview stops showing the error and its retry button. */
  @Test
  fun errorPreview_showsTheErrorAndRetry() {
    composeTestRule.setContent { MapErrorScreenPreview() }

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.RETRY).assertIsDisplayed()
  }
}
