// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.map.LocationSearchState
import com.android.festivar.ui.components.map.LocationSearchTags
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tests of the location field of [EventFields], with and without places to suggest. */
@RunWith(AndroidJUnit4::class)
class EventFieldsLocationTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val fieldTags =
      EventFieldsTestTags(
          name = "name",
          dates = "dates",
          startTime = "startTime",
          endTime = "endTime",
          location = "location",
          notes = "notes",
          nameError = "nameError",
          timesError = "timesError",
      )
  private val vidy = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012))

  private val typed = mutableListOf<String>()
  private val selected = mutableListOf<Location>()
  private var focusLost = 0

  /**
   * Shows the fields as a form that passes no search does: every location parameter is a default.
   */
  private fun showWithoutSearch() {
    composeTestRule.setContent {
      AppTheme {
        EventFields(
            name = "",
            nameError = null,
            range = DateTimeRange(),
            timesError = null,
            location = "",
            notes = "",
            allowPast = false,
            testTags = fieldTags,
            onNameChange = {},
            onRangeChange = {},
            onLocationChange = { typed += it },
            onNotesChange = {},
        )
      }
    }
  }

  /** Shows the fields as a form that passes its search, with the callbacks recorded. */
  private fun show(
      suggestions: LocationSearchState,
      enabled: Boolean = true,
      tags: LocationSearchTags = LocationSearchTags(),
  ) {
    composeTestRule.setContent {
      AppTheme {
        EventFields(
            name = "",
            nameError = null,
            range = DateTimeRange(),
            timesError = null,
            location = "",
            notes = "",
            allowPast = false,
            enabled = enabled,
            testTags = fieldTags,
            onNameChange = {},
            onRangeChange = {},
            onLocationChange = { typed += it },
            onNotesChange = {},
            locationSuggestions = suggestions,
            onLocationSelect = { selected += it },
            locationSuggestionTags = tags,
            onLocationFocusLost = { focusLost++ },
        )
      }
    }
  }

  private fun focusLocation() {
    composeTestRule.onNodeWithTag(fieldTags.location).performClick()
  }

  /** Breaks if a form that passes no search shows places or stops reporting the typed text. */
  @Test
  fun withoutASearch_theLocationIsPlain() {
    showWithoutSearch()

    focusLocation()
    composeTestRule.onNodeWithTag(fieldTags.location).performTextInput("Stage")

    assertEquals(listOf("Stage"), typed)
    composeTestRule.onAllNodesWithTag(LocationSearchTags().list).assertCountEquals(0)
  }

  /** Breaks if the places found are not listed under the focused location. */
  @Test
  fun withResults_theLocationListsThePlaces() {
    show(LocationSearchState.Results(listOf(vidy)))

    focusLocation()

    composeTestRule.onNodeWithText(vidy.name).assertIsDisplayed()
  }

  /** Breaks if tapping a place does not report it. */
  @Test
  fun tappingAPlace_reportsIt() {
    show(LocationSearchState.Results(listOf(vidy)))

    focusLocation()
    composeTestRule.onNodeWithText(vidy.name).performClick()

    assertEquals(listOf(vidy), selected)
  }

  /** Breaks if typing in the location is not reported. */
  @Test
  fun typing_reportsTheText() {
    show(LocationSearchState.Idle)

    focusLocation()
    composeTestRule.onNodeWithTag(fieldTags.location).performTextInput("Vid")

    assertEquals(listOf("Vid"), typed)
  }

  /**
   * Breaks if leaving the location does not report the focus loss, which blanks an unchosen text.
   */
  @Test
  fun leavingTheLocation_reportsTheFocusLoss() {
    show(LocationSearchState.Idle)

    focusLocation()
    composeTestRule.onNodeWithTag(fieldTags.name).performClick()

    assertEquals(1, focusLost)
  }

  /** Breaks if the location can be edited while the form is disabled. */
  @Test
  fun whenDisabled_theLocationIsDisabled() {
    show(LocationSearchState.Idle, enabled = false)

    composeTestRule.onNodeWithTag(fieldTags.location).assertIsNotEnabled()
  }

  /** Breaks if the location is disabled while the form is enabled. */
  @Test
  fun whenEnabled_theLocationIsEnabled() {
    show(LocationSearchState.Idle)

    composeTestRule.onNodeWithTag(fieldTags.location).assertIsEnabled()
  }

  /** Breaks if the tags given for the menu do not reach it. */
  @Test
  fun theGivenTags_reachTheMenu() {
    val tags = LocationSearchTags(list = "locationList", result = "locationResult")
    show(LocationSearchState.Results(listOf(vidy)), tags = tags)

    focusLocation()

    composeTestRule.onNodeWithTag("locationList").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag("locationResult").assertCountEquals(1)
    composeTestRule.onAllNodesWithTag(LocationSearchTags().list).assertCountEquals(0)
  }
}
