// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.components.map.FestivarMapTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Renders the event map previews, so that a preview that stops rendering fails a test. */
@RunWith(AndroidJUnit4::class)
class EventMapPreviewsTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Breaks if the loading preview stops showing the spinner. */
  @Test
  fun loadingPreview_showsTheSpinner() {
    composeTestRule.setContent { EventMapLoadingPreview() }

    composeTestRule.onNodeWithTag(EventMapTestTags.LOADING).assertIsDisplayed()
  }

  /** Breaks if the map preview stops showing the map. */
  @Test
  fun mapPreview_showsTheMap() {
    composeTestRule.setContent { EventMapPreview() }

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertIsDisplayed()
  }

  /** Breaks if the error preview stops showing the error and its retry button. */
  @Test
  fun errorPreview_showsTheErrorAndRetry() {
    composeTestRule.setContent { EventMapErrorPreview() }

    composeTestRule.onNodeWithTag(EventMapTestTags.ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventMapTestTags.RETRY).assertIsDisplayed()
  }
}
