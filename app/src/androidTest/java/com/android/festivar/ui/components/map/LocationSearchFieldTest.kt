// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.forms.FestivarTextField
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocationSearchFieldTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val tags = LocationSearchTags()
  private val here = GeoPosition(0.0, 0.0)
  private val parc = Location("Parc de Vidy, Lausanne, Vaud", here)
  private val screenTags = LocationSearchTags("list", "result", "attribution", "noResult", "error")
  private val plage = Location("Plage de Vidy, Lausanne", here)

  private fun string(id: Int): String =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

  /**
   * Shows the field with the state that [state] returns when it changes, like a form does with the
   * state of its `LocationSearch`.
   *
   * @param onQueryChange Called when the user types.
   * @param onSelect Called when the user taps a place.
   * @param tags The test tags the field is given.
   */
  private fun setField(
      state: () -> LocationSearchState,
      query: String = QUERY,
      enabled: Boolean = true,
      onQueryChange: (String) -> Unit = {},
      onSelect: (Location) -> Unit = {},
      tags: LocationSearchTags = LocationSearchTags(),
  ) {
    composeTestRule.setContent {
      AppTheme {
        LocationSearchField(
            query = query,
            state = state(),
            onQueryChange = onQueryChange,
            onSelect = onSelect,
            label = LABEL,
            modifier = Modifier.testTag(FIELD_TAG),
            enabled = enabled,
            tags = tags,
        )
      }
    }
  }

  /** Shows the field with [initialState] and gives it the focus: the list shows only then. */
  private fun showField(
      initialState: LocationSearchState,
      query: String = QUERY,
      onQueryChange: (String) -> Unit = {},
      onSelect: (Location) -> Unit = {},
      tags: LocationSearchTags = LocationSearchTags(),
  ) {
    setField(
        { initialState },
        query,
        onQueryChange = onQueryChange,
        onSelect = onSelect,
        tags = tags,
    )
    composeTestRule.onNodeWithTag(FIELD_TAG).performClick()
  }

  /** Breaks if the places found are not listed one per line under the field. */
  @Test
  fun results_showOneLinePerPlace() {
    showField(LocationSearchState.Results(listOf(parc, plage)))

    composeTestRule.onAllNodesWithTag(tags.result).assertCountEquals(2)
    composeTestRule.onNodeWithText(parc.name).assertIsDisplayed()
    composeTestRule.onNodeWithText(plage.name).assertIsDisplayed()
  }

  /** Breaks if the OpenStreetMap credit, required by the Nominatim usage policy, is not shown. */
  @Test
  fun results_showTheOpenStreetMapCredit() {
    showField(LocationSearchState.Results(listOf(parc)))

    composeTestRule
        .onNodeWithTag(tags.attribution)
        .assertIsDisplayed()
        .assertTextContains(string(R.string.location_search_attribution))
  }

  /** Breaks if the "No place found" message is not shown when the search found nothing. */
  @Test
  fun noResult_showsTheMessage() {
    showField(LocationSearchState.NoResult)

    composeTestRule.onNodeWithTag(tags.noResult).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.location_search_no_result_title))
        .assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(tags.result).assertCountEquals(0)
  }

  /** Breaks if the "Search is not available" message is not shown when the search failed. */
  @Test
  fun error_showsTheMessage() {
    showField(LocationSearchState.Error)

    composeTestRule.onNodeWithTag(tags.error).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.location_search_error_title)).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(tags.result).assertCountEquals(0)
  }

  /** Breaks if a list is drawn when nothing is typed. */
  @Test
  fun idle_showsNoList() {
    showField(LocationSearchState.Idle, query = "")

    composeTestRule.onAllNodesWithTag(tags.list).assertCountEquals(0)
  }

  /** Shows [shown], then a running search, and checks that no menu is left on the screen. */
  private fun assertClosedWhileSearching(shown: LocationSearchState, shownTag: String) {
    var state: LocationSearchState by mutableStateOf(shown)
    setField({ state })
    composeTestRule.onNodeWithTag(FIELD_TAG).performClick()
    composeTestRule.onNodeWithTag(shownTag).assertIsDisplayed()

    composeTestRule.runOnIdle { state = LocationSearchState.Searching }

    composeTestRule.onAllNodesWithTag(tags.list).assertCountEquals(0)
  }

  /** Breaks if the places of the last query stay on the screen while a new search runs. */
  @Test
  fun searching_afterResults_closesTheMenu() =
      assertClosedWhileSearching(LocationSearchState.Results(listOf(parc)), tags.result)

  /** Breaks if the "No place found" message stays on the screen while a new search runs. */
  @Test
  fun searching_afterNoResult_closesTheMenu() =
      assertClosedWhileSearching(LocationSearchState.NoResult, tags.noResult)

  /**
   * Breaks if the "Search is not available" message stays on the screen while a new search runs.
   */
  @Test
  fun searching_afterError_closesTheMenu() =
      assertClosedWhileSearching(LocationSearchState.Error, tags.error)

  /** Breaks if a list or a message is drawn while a search is running. */
  @Test
  fun searching_showsNoList() {
    showField(LocationSearchState.Searching)

    composeTestRule.onAllNodesWithTag(tags.list).assertCountEquals(0)
  }

  /** Breaks if the list stays on the screen while the field does not have the focus. */
  @Test
  fun results_fieldWithoutFocus_showNoList() {
    setField({ LocationSearchState.Results(listOf(parc)) })

    composeTestRule.onAllNodesWithTag(tags.list).assertCountEquals(0)
  }

  /** Breaks if tapping a suggestion does not report that very place. */
  @Test
  fun tapOnSuggestion_reportsThePlace() {
    val chosen = mutableListOf<Location>()
    showField(LocationSearchState.Results(listOf(parc, plage)), onSelect = { chosen += it })

    composeTestRule.onNodeWithText(plage.name).performClick()

    assertEquals(listOf(plage), chosen)
  }

  /**
   * Breaks if choosing a suggestion does not fill the field with the place and close the list, or
   * if the tap blanks the field before the place is chosen: it runs the field with the real
   * [LocationSearch], focus loss included, from typing to the tap.
   */
  @Test
  fun typingThenTappingASuggestion_fillsTheFieldAndClosesTheList() {
    composeTestRule.setContent {
      AppTheme {
        val scope = rememberCoroutineScope()
        val search = remember { LocationSearch(scope, { listOf(parc, plage) }, debounceMillis = 0) }
        val query by search.query.collectAsState()
        val state by search.state.collectAsState()
        LocationSearchField(
            query = query,
            state = state,
            onQueryChange = search::onQueryChange,
            onSelect = search::select,
            label = LABEL,
            modifier = Modifier.testTag(FIELD_TAG),
            onFocusLost = search::onFocusLost,
        )
      }
    }
    composeTestRule.onNodeWithTag(FIELD_TAG).performClick().performTextInput(QUERY)
    composeTestRule.waitUntil(timeoutMillis = ANSWER_TIMEOUT_MILLIS) {
      composeTestRule.onAllNodesWithTag(tags.result).fetchSemanticsNodes().size == 2
    }

    composeTestRule.onNodeWithText(plage.name).performClick()

    composeTestRule.onNodeWithTag(FIELD_TAG).assertTextContains(plage.name)
    composeTestRule.onAllNodesWithTag(tags.list).assertCountEquals(0)
  }

  /** Breaks if what the user types is not reported to the form. */
  @Test
  fun typing_reportsTheNewText() {
    var typed = ""
    showField(LocationSearchState.Idle, query = "", onQueryChange = { typed = it })

    composeTestRule.onNodeWithTag(FIELD_TAG).performTextInput("Vidy")

    assertEquals("Vidy", typed)
  }

  /** Breaks if a field that is disabled, for instance while its form is saving, can be edited. */
  @Test
  fun disabled_fieldCannotBeEdited() {
    setField({ LocationSearchState.Idle }, enabled = false)

    composeTestRule.onNodeWithTag(FIELD_TAG).assertIsNotEnabled()
  }

  /**
   * Breaks if the menu stays open over a field that is disabled while it has the focus. The field
   * loses the focus then, which is what closes the menu.
   */
  @Test
  fun results_fieldDisabledWhileFocused_showNoList() {
    var enabled by mutableStateOf(true)
    composeTestRule.setContent {
      AppTheme {
        LocationSearchField(
            query = QUERY,
            state = LocationSearchState.Results(listOf(parc)),
            onQueryChange = {},
            onSelect = {},
            label = LABEL,
            modifier = Modifier.testTag(FIELD_TAG),
            enabled = enabled,
        )
      }
    }
    composeTestRule.onNodeWithTag(FIELD_TAG).performClick()
    composeTestRule.onNodeWithTag(tags.list).assertIsDisplayed()

    composeTestRule.runOnIdle { enabled = false }

    composeTestRule.onAllNodesWithTag(tags.list).assertCountEquals(0)
  }

  /**
   * Breaks if a focused field that gets disabled keeps the focus: closing the menu of such a field
   * relies on this loss.
   */
  @Test
  fun disablingAFocusedField_losesTheFocus() {
    var enabled by mutableStateOf(true)
    var lost = 0
    composeTestRule.setContent {
      AppTheme {
        LocationSearchField(
            query = QUERY,
            state = LocationSearchState.Idle,
            onQueryChange = {},
            onSelect = {},
            label = LABEL,
            modifier = Modifier.testTag(FIELD_TAG),
            enabled = enabled,
            onFocusLost = { lost++ },
        )
      }
    }
    composeTestRule.onNodeWithTag(FIELD_TAG).performClick()
    assertEquals(0, lost)

    composeTestRule.runOnIdle { enabled = false }

    composeTestRule.waitForIdle()
    assertEquals(1, lost)
  }

  /** Breaks if the list of places is not given the tags the screen passes. */
  @Test
  fun results_withTagsOfTheScreen_areFoundByThem() {
    showField(LocationSearchState.Results(listOf(parc, plage)), tags = screenTags)

    composeTestRule.onNodeWithTag("list").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag("result").assertCountEquals(2)
    composeTestRule.onNodeWithTag("attribution").assertIsDisplayed()
  }

  /** Breaks if the no-result message is not given the tag the screen passes. */
  @Test
  fun noResult_withTagsOfTheScreen_isFoundByThem() {
    showField(LocationSearchState.NoResult, tags = screenTags)
    composeTestRule.onNodeWithTag("noResult").assertIsDisplayed()
  }

  /** Breaks if the error message is not given the tag the screen passes. */
  @Test
  fun error_withTagsOfTheScreen_isFoundByThem() {
    showField(LocationSearchState.Error, tags = screenTags)
    composeTestRule.onNodeWithTag("error").assertIsDisplayed()
  }

  /** Breaks if the credit cannot be reached when many long places fill the menu. */
  @Test
  fun results_manyLongPlaces_creditCanBeReached() {
    val longName = "a very long street name ".repeat(LONG_NAME_REPEATS)
    val many = List(MANY_PLACES) { Location("Place $it, $longName", parc.position) }
    showField(LocationSearchState.Results(many))

    composeTestRule.onNodeWithTag(tags.attribution).performScrollTo().assertIsDisplayed()
  }

  /**
   * Breaks if a text that names no chosen place stays in the field when the focus moves to another
   * field: it runs the field with the real [LocationSearch], from typing to leaving the field.
   */
  @Test
  fun typingThenLeavingTheField_blanksTheFieldAndClosesTheList() {
    composeTestRule.setContent {
      AppTheme {
        val scope = rememberCoroutineScope()
        val search = remember { LocationSearch(scope, { listOf(parc, plage) }, debounceMillis = 0) }
        val query by search.query.collectAsState()
        val state by search.state.collectAsState()
        Column {
          LocationSearchField(
              query = query,
              state = state,
              onQueryChange = search::onQueryChange,
              onSelect = search::select,
              label = LABEL,
              modifier = Modifier.testTag(FIELD_TAG),
              onFocusLost = search::onFocusLost,
          )
          FestivarTextField(
              value = "",
              onValueChange = {},
              label = OTHER_LABEL,
              modifier = Modifier.testTag(OTHER_FIELD_TAG),
          )
        }
      }
    }
    composeTestRule.onNodeWithTag(FIELD_TAG).performClick().performTextInput(QUERY)
    composeTestRule.waitUntil(timeoutMillis = ANSWER_TIMEOUT_MILLIS) {
      composeTestRule.onAllNodesWithTag(tags.result).fetchSemanticsNodes().size == 2
    }

    composeTestRule.onNodeWithTag(OTHER_FIELD_TAG).performClick()

    composeTestRule.onAllNodesWithText(QUERY).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(tags.list).assertCountEquals(0)
  }

  /** Breaks if the form is not told when the field loses the focus, or is told too early. */
  @Test
  fun losingTheFocus_isReportedOnce() {
    var lost = 0
    composeTestRule.setContent {
      AppTheme {
        Column {
          LocationSearchField(
              query = QUERY,
              state = LocationSearchState.Idle,
              onQueryChange = {},
              onSelect = {},
              label = LABEL,
              modifier = Modifier.testTag(FIELD_TAG),
              onFocusLost = { lost++ },
          )
          FestivarTextField(
              value = "",
              onValueChange = {},
              label = OTHER_LABEL,
              modifier = Modifier.testTag(OTHER_FIELD_TAG),
          )
        }
      }
    }
    composeTestRule.onNodeWithTag(FIELD_TAG).performClick()
    assertEquals(0, lost)

    composeTestRule.onNodeWithTag(OTHER_FIELD_TAG).performClick()

    assertEquals(1, lost)
  }

  /**
   * Breaks if a chosen place name longer than LOCATION_FIELD_MAX_LENGTH is drawn as invalid or cut,
   * or if it can still grow when the user types in it.
   */
  @Test
  fun chosenNameOverTheLimit_isShownWholeNotInvalidAndCannotGrow() {
    val reported = mutableListOf<String>()
    setField(
        { LocationSearchState.Idle },
        query = OVER_LIMIT_NAME,
        onQueryChange = { reported += it },
    )

    composeTestRule.onNodeWithTag(FIELD_TAG).performClick()

    composeTestRule
        .onNodeWithTag(FIELD_TAG)
        .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        .assertTextContains(OVER_LIMIT_NAME)

    composeTestRule.onNodeWithTag(FIELD_TAG).performTextInput("x")

    assertEquals(listOf(OVER_LIMIT_NAME), reported)
  }

  /**
   * Breaks if the text typed in the location field is not cut at LOCATION_FIELD_MAX_LENGTH: no
   * limit at all, or the default limit of 80.
   */
  @Test
  fun typingPastTheLimit_isCutAtTheLimit() {
    var query by mutableStateOf("")
    composeTestRule.setContent {
      AppTheme {
        LocationSearchField(
            query = query,
            state = LocationSearchState.Idle,
            onQueryChange = { query = it },
            onSelect = {},
            label = LABEL,
            modifier = Modifier.testTag(FIELD_TAG),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(FIELD_TAG)
        .performClick()
        .performTextInput("a".repeat(LOCATION_FIELD_MAX_LENGTH + 5))

    composeTestRule.runOnIdle { assertEquals(LOCATION_FIELD_MAX_LENGTH, query.length) }
    composeTestRule
        .onNodeWithTag(FIELD_TAG)
        .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
  }

  private companion object {
    /** A name longer than the limit, as a chosen place could have. */
    val OVER_LIMIT_NAME = "Parc de Vidy, " + "a".repeat(LOCATION_FIELD_MAX_LENGTH)

    const val FIELD_TAG = "locationField"
    const val LABEL = "Location"
    const val OTHER_FIELD_TAG = "otherField"
    const val OTHER_LABEL = "Other"
    const val QUERY = "vidy"

    /** Enough long places for the menu to be taller than the screen. */
    const val MANY_PLACES = 40
    const val LONG_NAME_REPEATS = 6
    const val ANSWER_TIMEOUT_MILLIS = 5_000L
  }
}
