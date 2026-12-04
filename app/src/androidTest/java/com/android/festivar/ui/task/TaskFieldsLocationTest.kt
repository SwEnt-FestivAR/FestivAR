// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.map.LocationSearchState
import com.android.festivar.ui.components.map.LocationSearchTags
import com.android.festivar.ui.task.create.CreateTaskActions
import com.android.festivar.ui.task.create.CreateTaskScreenTestTags
import com.android.festivar.ui.task.create.CreateTaskUiState
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tests of the location field of [TaskFields], with and without places to suggest. */
@RunWith(AndroidJUnit4::class)
class TaskFieldsLocationTest {
  @get:Rule val composeTestRule = createComposeRule()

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
        TaskFields(
            state = CreateTaskUiState(),
            actions = CreateTaskActions(onLocationChange = { typed += it }),
        )
      }
    }
  }

  /** Shows the fields as a form that passes its search, with the callbacks recorded. */
  private fun show(
      locationSuggestions: LocationSearchState,
      state: CreateTaskUiState = CreateTaskUiState(),
      tags: LocationSearchTags = LocationSearchTags(),
  ) {
    composeTestRule.setContent {
      AppTheme {
        TaskFields(
            state = state,
            actions = CreateTaskActions(onLocationChange = { typed += it }),
            locationSuggestions = locationSuggestions,
            onLocationSelect = { selected += it },
            locationSuggestionTags = tags,
            onLocationFocusLost = { focusLost++ },
        )
      }
    }
  }

  private fun focusLocation() {
    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.LOCATION_FIELD)
        .performScrollTo()
        .performClick()
  }

  /** Breaks if a form that passes no search shows places or stops reporting the typed text. */
  @Test
  fun withoutASearch_theLocationIsPlain() {
    showWithoutSearch()

    focusLocation()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.LOCATION_FIELD).performTextInput("Stage")

    assertEquals(listOf("Stage"), typed)
    composeTestRule.onAllNodesWithTag(LocationSearchTags().list).assertCountEquals(0)
  }

  /** Breaks if the typed text is not reported, so no place is searched. */
  @Test
  fun typing_reportsTheText() {
    show(LocationSearchState.Idle)

    focusLocation()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.LOCATION_FIELD).performTextInput("Stage")

    assertEquals(listOf("Stage"), typed)
  }

  /** Breaks if the places found are not listed under the focused field. */
  @Test
  fun withResults_theFieldListsThePlaces() {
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

  /** Breaks if leaving the field does not report the focus loss, for the form to act on. */
  @Test
  fun leavingTheField_reportsTheFocusLoss() {
    show(LocationSearchState.Idle)

    focusLocation()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.TITLE_FIELD).performClick()

    assertEquals(1, focusLost)
  }

  /** Breaks if the field can be edited while the task is being saved. */
  @Test
  fun whileSaving_theFieldIsDisabled() {
    show(LocationSearchState.Idle, CreateTaskUiState(isSaving = true))

    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.LOCATION_FIELD)
        .performScrollTo()
        .assertIsNotEnabled()
  }

  /** Breaks if the field is disabled while the task is not being saved. */
  @Test
  fun whenNotSaving_theFieldIsEnabled() {
    show(LocationSearchState.Idle)

    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.LOCATION_FIELD)
        .performScrollTo()
        .assertIsEnabled()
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
