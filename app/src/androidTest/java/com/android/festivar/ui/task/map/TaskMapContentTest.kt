// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.map

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.components.map.FestivarMapTestTags
import com.android.festivar.ui.components.map.FullScreenMapTestTags
import com.android.festivar.ui.components.map.MapStateScreenTestTags
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A pin is drawn by Google Maps, so no UI test sees it: the pin has its own tests. */
@RunWith(AndroidJUnit4::class)
class TaskMapContentTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val loading = TaskMapUIState(isLoading = true)
  private val loaded = TaskMapUIState(isLoading = false, location = EPFL_LOCATION)
  private val nothingToShow = TaskMapUIState(isLoading = false, location = null)

  private var backCalls = 0

  private fun show(state: TaskMapUIState) {
    composeTestRule.setContent {
      AppTheme { TaskMapContent(state, onBack = { backCalls++ }, onRetry = {}) }
    }
  }

  private fun assertNotOnScreen(vararg tags: String) = tags.forEach {
    composeTestRule.onNodeWithTag(it).assertDoesNotExist()
  }

  /** Breaks if the map or its back button is not on screen for a task with a location. */
  @Test
  fun withALocation_showsTheMapAndTheBackButton() {
    show(loaded)

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertIsDisplayed()
    assertNotOnScreen(MapStateScreenTestTags.LOADING, MapStateScreenTestTags.ERROR)
  }

  /** Breaks if the back button of the task map does not call the back callback, once. */
  @Test
  fun withALocation_backButtonCallsOnBackOnce() {
    show(loaded)

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /** Breaks if the user faces a blank screen, or a map of nowhere, while the task loads. */
  @Test
  fun whileLoading_showsTheSpinnerAndTheBackButtonOnly() {
    show(loading)

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).assertIsDisplayed()
    assertNotOnScreen(FestivarMapTestTags.MAP, MapStateScreenTestTags.ERROR)
  }

  /** Breaks if the back button of the loading screen does not call the back callback, once. */
  @Test
  fun whileLoading_backButtonCallsOnBackOnce() {
    show(loading)

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /** Breaks if a task with nothing to show leaves the user without an explanation. */
  @Test
  fun withNothingToShow_explainsAndOffersToRetry() {
    show(nothingToShow)

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.RETRY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).assertIsDisplayed()
    assertNotOnScreen(FestivarMapTestTags.MAP, MapStateScreenTestTags.LOADING)
  }
}
