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

  /** Breaks if the map preview stops showing the map. */
  @Test
  fun mapPreview_showsTheMap() {
    composeTestRule.setContent { EventMapPreview() }

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertIsDisplayed()
  }
}
