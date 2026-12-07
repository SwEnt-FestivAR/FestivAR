// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocationSuggestionsTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val place = Location("Parc de Vidy, Lausanne", GeoPosition(46.51, 6.60))

  /** Breaks if a menu opens while nothing is typed. */
  @Test
  fun idle_hasNoSuggestions() {
    assertFalse(LocationSearchState.Idle.hasSuggestions())
  }

  /** Breaks if a menu opens while a search runs, a state Figma draws no frame for. */
  @Test
  fun searching_hasNoSuggestions() {
    assertFalse(LocationSearchState.Searching.hasSuggestions())
  }

  /** Breaks if the places found are not offered in the menu. */
  @Test
  fun results_hasSuggestions() {
    assertTrue(LocationSearchState.Results(listOf(place)).hasSuggestions())
  }

  /** Breaks if the "No place found" message is not offered in the menu. */
  @Test
  fun noResult_hasSuggestions() {
    assertTrue(LocationSearchState.NoResult.hasSuggestions())
  }

  /** Breaks if the "Search is not available" message is not offered in the menu. */
  @Test
  fun error_hasSuggestions() {
    assertTrue(LocationSearchState.Error.hasSuggestions())
  }

  private fun showPlaces(count: Int) {
    composeTestRule.setContent {
      Column {
        LocationSuggestions(
            LocationSearchState.Results(List(count) { place }),
            onSelect = {},
            tags = LocationSearchTags(),
        )
      }
    }
  }

  private fun dividers() = composeTestRule.onAllNodesWithTag(LocationSearchTags().divider)

  /** Breaks if two suggestions are not separated, or a line follows the last one. */
  @Test
  fun severalPlaces_areSeparatedFromEachOther() {
    showPlaces(3)

    dividers().assertCountEquals(2)
    val results = composeTestRule.onAllNodesWithTag(LocationSearchTags().result)
    // Each line sits between a result and the next one: none above the first or below the last.
    for (index in 0..1) {
      val divider = dividers()[index].getBoundsInRoot()
      assertEquals(results[index].getBoundsInRoot().bottom, divider.top)
      assertEquals(results[index + 1].getBoundsInRoot().top, divider.bottom)
    }
  }

  /** Breaks if a place found alone gets a line, with nothing to separate it from. */
  @Test
  fun onePlace_hasNoDivider() {
    showPlaces(1)

    dividers().assertCountEquals(0)
  }
}
