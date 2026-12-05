// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.components.map.FestivarMapTestTags
import com.android.festivar.ui.components.map.FullScreenMapTestTags
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A pin is drawn by Google Maps, so no UI test sees it: the pin has its own tests. */
@RunWith(AndroidJUnit4::class)
class EventMapContentTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Breaks if the map or its back button is not on screen for an event with a location. */
  @Test
  fun content_showsTheMapAndTheBackButton() {
    composeTestRule.setContent { AppTheme { EventMapContent(EPFL_LOCATION, onBack = {}) } }

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertIsDisplayed()
  }

  /** Breaks if the back button of the event map does not call the back callback, once. */
  @Test
  fun backButton_callsOnBackOnce() {
    var backCalls = 0
    composeTestRule.setContent {
      AppTheme { EventMapContent(EPFL_LOCATION, onBack = { backCalls++ }) }
    }

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }
}
