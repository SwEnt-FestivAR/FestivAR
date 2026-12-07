// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.components.map.FestivarMapTestTags
import com.android.festivar.ui.components.map.FullScreenMapTestTags
import com.android.festivar.ui.components.map.MapStateScreenTestTags
import com.android.festivar.ui.components.states.EmptyStateTestTags
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A pin is drawn by Google Maps, so no UI test sees it: the pin has its own tests. */
@RunWith(AndroidJUnit4::class)
class EventMapContentTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val loading = EventMapUIState(isLoading = true)
  private val loaded = EventMapUIState(isLoading = false, location = EPFL_LOCATION)
  private val nothingToShow = EventMapUIState(isLoading = false, location = null)

  private var backCalls = 0

  private fun show(state: EventMapUIState) {
    composeTestRule.setContent {
      AppTheme { EventMapContent(state, onBack = { backCalls++ }, onRetry = {}) }
    }
  }

  private fun assertNotOnScreen(vararg tags: String) = tags.forEach {
    composeTestRule.onNodeWithTag(it).assertDoesNotExist()
  }

  private fun string(id: Int): String =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

  /** Breaks if the map or its back button is not on screen for an event with a location. */
  @Test
  fun withALocation_showsTheMapAndTheBackButton() {
    show(loaded)

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertIsDisplayed()
    assertNotOnScreen(MapStateScreenTestTags.LOADING, MapStateScreenTestTags.ERROR)
  }

  /** Breaks if the back button of the event map does not call the back callback, once. */
  @Test
  fun withALocation_backButtonCallsOnBackOnce() {
    show(loaded)

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /**
   * Breaks if the user faces a blank screen, a map of nowhere, or another title than the one of the
   * event map, while the event loads.
   */
  @Test
  fun whileLoading_showsTheSpinnerAndTheBackButtonOnly() {
    show(loading)

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.event_map_title)).assertIsDisplayed()
    assertNotOnScreen(FestivarMapTestTags.MAP, MapStateScreenTestTags.ERROR)
  }

  /** Breaks if the back button of the loading screen does not call the back callback, once. */
  @Test
  fun whileLoading_backButtonCallsOnBackOnce() {
    show(loading)

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /**
   * Breaks if an event with nothing to show leaves the user without an explanation, or with another
   * title, message or hint than those of the event map, in that role.
   */
  @Test
  fun withNothingToShow_explainsAndOffersToRetry() {
    show(nothingToShow)

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.RETRY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.event_map_title)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EmptyStateTestTags.TITLE)
        .assertTextEquals(string(R.string.map_error))
    composeTestRule.onNodeWithText(string(R.string.map_error_hint)).assertIsDisplayed()
    assertNotOnScreen(FestivarMapTestTags.MAP, MapStateScreenTestTags.LOADING)
  }
}
