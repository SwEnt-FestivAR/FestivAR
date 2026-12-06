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

  private val loading = EventMapUIState(isLoading = true)
  private val loaded = EventMapUIState(isLoading = false, location = EPFL_LOCATION)
  private val nothingToShow = EventMapUIState(isLoading = false, location = null)

  private var backCalls = 0
  private var retryCalls = 0

  private fun show(state: EventMapUIState) {
    composeTestRule.setContent {
      AppTheme { EventMapContent(state, onBack = { backCalls++ }, onRetry = { retryCalls++ }) }
    }
  }

  private fun assertNotOnScreen(vararg tags: String) = tags.forEach {
    composeTestRule.onNodeWithTag(it).assertDoesNotExist()
  }

  /** Breaks if the map or its back button is not on screen for an event with a location. */
  @Test
  fun withALocation_showsTheMapAndTheBackButton() {
    show(loaded)

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertIsDisplayed()
    assertNotOnScreen(EventMapTestTags.LOADING, EventMapTestTags.ERROR)
  }

  /** Breaks if the back button of the event map does not call the back callback, once. */
  @Test
  fun withALocation_backButtonCallsOnBackOnce() {
    show(loaded)

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /** Breaks if the user faces a blank screen, or a map of nowhere, while the event loads. */
  @Test
  fun whileLoading_showsTheSpinnerAndTheBackButtonOnly() {
    show(loading)

    composeTestRule.onNodeWithTag(EventMapTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventMapTestTags.BACK_BUTTON).assertIsDisplayed()
    assertNotOnScreen(FestivarMapTestTags.MAP, EventMapTestTags.ERROR)
  }

  /** Breaks if the back button of the loading screen does not call the back callback, once. */
  @Test
  fun whileLoading_backButtonCallsOnBackOnce() {
    show(loading)

    composeTestRule.onNodeWithTag(EventMapTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /** Breaks if an event with nothing to show leaves the user without an explanation. */
  @Test
  fun withNothingToShow_explainsAndOffersToRetry() {
    show(nothingToShow)

    composeTestRule.onNodeWithTag(EventMapTestTags.ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventMapTestTags.RETRY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventMapTestTags.BACK_BUTTON).assertIsDisplayed()
    assertNotOnScreen(FestivarMapTestTags.MAP, EventMapTestTags.LOADING)
  }

  /** Breaks if the retry button of the error does not call the retry callback, once. */
  @Test
  fun retryButton_callsOnRetryOnce() {
    show(nothingToShow)

    composeTestRule.onNodeWithTag(EventMapTestTags.RETRY).performClick()

    assertEquals(1, retryCalls)
    assertEquals(0, backCalls)
  }

  /** Breaks if the back button of the error does not call the back callback, once. */
  @Test
  fun withNothingToShow_backButtonCallsOnBackOnce() {
    show(nothingToShow)

    composeTestRule.onNodeWithTag(EventMapTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
    assertEquals(0, retryCalls)
  }
}
