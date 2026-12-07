// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.create

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import io.mockk.mockk
import java.io.IOException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tests of the location field of the Create event screen, which suggests places while typing. */
@RunWith(AndroidJUnit4::class)
class CreateEventLocationScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val parc = Location("Parc de Vidy, Lausanne, Vaud", GeoPosition(46.51, 6.60))
  private val plage = Location("Plage de Vidy, Lausanne", GeoPosition(46.52, 6.61))

  private fun string(id: Int): String =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

  /**
   * Shows the screen with a location search answered by [search], and types "vidy" in the location.
   */
  private fun typeLocation(search: suspend (String) -> List<Location>) {
    val viewModel =
        CreateEventViewModel(DataRepositoryLocal(mockk()), locationRepository = { search(it) })
    composeTestRule.setContent { CreateEventScreen(viewModel = viewModel) }
    composeTestRule.onNodeWithTag(CreateEventScreenTestTags.LOCATION_FIELD).performTextInput("vidy")
  }

  private fun waitForTag(tag: String) {
    composeTestRule.waitUntil(WAIT_MILLIS) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  /**
   * Breaks if typing in the location does not list the places found, with the OpenStreetMap credit.
   */
  @Test
  fun typing_listsThePlacesFound() {
    typeLocation { listOf(parc, plage) }

    waitForTag(CreateEventScreenTestTags.LOCATION_RESULT)
    composeTestRule
        .onAllNodesWithTag(CreateEventScreenTestTags.LOCATION_RESULT)
        .assertCountEquals(2)
    composeTestRule.onNodeWithText(parc.name).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(CreateEventScreenTestTags.LOCATION_ATTRIBUTION)
        .assertTextContains(string(R.string.location_search_attribution))
  }

  /** Breaks if choosing a place does not fill the location with its name and close the list. */
  @Test
  fun choosingAPlace_fillsTheLocationAndClosesTheList() {
    typeLocation { listOf(parc, plage) }
    waitForTag(CreateEventScreenTestTags.LOCATION_RESULT)

    composeTestRule.onNodeWithText(plage.name).performClick()

    composeTestRule
        .onNodeWithTag(CreateEventScreenTestTags.LOCATION_FIELD)
        .assertTextContains(plage.name)
    composeTestRule
        .onAllNodesWithTag(CreateEventScreenTestTags.LOCATION_RESULT)
        .assertCountEquals(0)
  }

  /**
   * Breaks if a location text that names no chosen place stays in the field when it loses focus.
   */
  @Test
  fun losingTheFocus_blanksATextWithoutAChosenPlace() {
    typeLocation { listOf(parc, plage) }
    waitForTag(CreateEventScreenTestTags.LOCATION_RESULT)

    composeTestRule.onNodeWithTag(CreateEventScreenTestTags.NAME_FIELD).performClick()

    composeTestRule.waitUntil(WAIT_MILLIS) {
      composeTestRule
          .onAllNodesWithTag(CreateEventScreenTestTags.LOCATION_FIELD)
          .fetchSemanticsNodes()
          .singleOrNull()
          ?.config
          ?.getOrNull(SemanticsProperties.EditableText)
          ?.text == ""
    }
    composeTestRule
        .onAllNodesWithTag(CreateEventScreenTestTags.LOCATION_RESULT)
        .assertCountEquals(0)
  }

  /** Breaks if the place the user chose is blanked when the field loses focus. */
  @Test
  fun losingTheFocus_keepsTheChosenPlace() {
    typeLocation { listOf(parc, plage) }
    waitForTag(CreateEventScreenTestTags.LOCATION_RESULT)
    composeTestRule.onNodeWithText(plage.name).performClick()

    composeTestRule.onNodeWithTag(CreateEventScreenTestTags.NAME_FIELD).performClick()

    composeTestRule
        .onNodeWithTag(CreateEventScreenTestTags.LOCATION_FIELD)
        .assertTextContains(plage.name)
  }

  /** Breaks if the "No place found" message is not shown when the search finds nothing. */
  @Test
  fun noPlaceFound_showsTheMessage() {
    typeLocation { emptyList() }

    waitForTag(CreateEventScreenTestTags.LOCATION_NO_RESULT)
    composeTestRule
        .onNodeWithText(string(R.string.location_search_no_result_title))
        .assertIsDisplayed()
  }

  /** Breaks if the "Search is not available" message is not shown when the search fails. */
  @Test
  fun searchFailing_showsTheErrorMessage() {
    typeLocation { throw IOException("offline") }

    waitForTag(CreateEventScreenTestTags.LOCATION_ERROR)
    composeTestRule.onNodeWithText(string(R.string.location_search_error_title)).assertIsDisplayed()
  }

  private companion object {
    const val WAIT_MILLIS = 5_000L
  }
}
