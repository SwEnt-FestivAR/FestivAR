// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * There is no API key in instrumented tests: the map shows no tiles, and no test looks at them.
 *
 * A marker is drawn by Google Maps, not by Compose, so a UI test cannot see a pin on the map. The
 * tests of the map with a pin therefore assert the map and the back button, and the pin is tested
 * on its own, as a [MapPinImage], in `MapPinTest`.
 */
@RunWith(AndroidJUnit4::class)
class FullScreenMapTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if the map is not on screen when it is given one location and a pin, which only checks
   * that the pin does not break the map since no test can see it.
   */
  @Test
  fun map_withOneLocation_isDisplayed() {
    composeTestRule.setContent {
      AppTheme {
        FullScreenMap(listOf(EPFL_LOCATION), onBack = {}, Modifier.fillMaxSize()) {
          MapPin(EPFL_LOCATION, MapPinKind.EVENT)
        }
      }
    }

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertIsDisplayed()
  }

  /** Breaks if the back button is not on screen over the map. */
  @Test
  fun backButton_isDisplayed() {
    composeTestRule.setContent {
      AppTheme { FullScreenMap(listOf(EPFL_LOCATION), onBack = {}, Modifier.fillMaxSize()) }
    }

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertIsDisplayed()
  }

  /** Breaks if tapping the back button does not call the back callback, once. */
  @Test
  fun backButton_whenTapped_callsOnBackOnce() {
    var backCalls = 0
    composeTestRule.setContent {
      AppTheme {
        FullScreenMap(listOf(EPFL_LOCATION), onBack = { backCalls++ }, Modifier.fillMaxSize())
      }
    }

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /** Breaks if an empty list of locations crashes the screen or hides the map or the button. */
  @Test
  fun withoutLocation_mapAndBackButtonAreDisplayed() {
    composeTestRule.setContent {
      AppTheme { FullScreenMap(emptyList(), onBack = {}, Modifier.fillMaxSize()) }
    }

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertIsDisplayed()
  }

  /** Breaks if the dark theme hides the map or the back button. */
  @Test
  fun inDarkTheme_mapAndBackButtonAreDisplayed() {
    composeTestRule.setContent {
      AppTheme(darkTheme = true) {
        FullScreenMap(listOf(EPFL_LOCATION), onBack = {}, Modifier.fillMaxSize())
      }
    }

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertIsDisplayed()
  }

  /** Breaks if the preview of the full-screen map fails to compose or to display. */
  @Test
  fun preview_isDisplayed() {
    composeTestRule.setContent { FullScreenMapPreview() }

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertIsDisplayed()
  }
}
