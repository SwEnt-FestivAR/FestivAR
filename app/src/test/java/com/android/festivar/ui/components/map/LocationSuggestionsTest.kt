// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationSuggestionsTest {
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
}
