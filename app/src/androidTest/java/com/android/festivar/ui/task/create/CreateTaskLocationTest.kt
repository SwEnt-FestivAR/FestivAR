// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.create

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.task.TaskFormTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the connected Create task screen with a place search that finds one place. The rules of the
 * search are tested in `FormLocationSearchTest`; these tests check that the screen shows the places
 * and that what is chosen reaches the saved task.
 */
@RunWith(AndroidJUnit4::class)
class CreateTaskLocationTest : CreateTaskTest() {
  @get:Rule val composeTestRule = createComposeRule()

  private val vidy = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012))

  // FAKE: finds the same place whatever is typed.
  override val locationRepository = LocationRepository { listOf(vidy) }

  @Before
  override fun setUp() {
    super.setUp()
    composeTestRule.showCreateTaskScreen()
    composeTestRule.enterCreateTaskTitle("Run power to stage")
  }

  /** Types [text] in the location field and waits for the places to be listed. */
  private fun typeLocation(text: String) {
    composeTestRule
        .onNodeWithTag(TaskFormTags.LOCATION_FIELD)
        .performScrollTo()
        .performClick()
        .performTextInput(text)
    composeTestRule.waitUntil(UI_WAIT_TIMEOUT) {
      composeTestRule
          .onAllNodesWithTag(TaskFormTags.LOCATION_RESULT)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  /** Breaks if the screen does not list the places, or loses the chosen one before saving. */
  @Test
  fun aSuggestedPlaceThatIsChosen_isSavedWithTheTask() {
    typeLocation("Vidy")
    composeTestRule.onNodeWithText(vidy.name).assertIsDisplayed().performClick()

    composeTestRule.clickOnCreate(waitForRedirection = true)

    assertEquals(vidy, savedTasks().single().location)
  }

  /** Breaks if leaving the field keeps a text that names no place, or saves a place for it. */
  @Test
  fun leavingATypedTextWithoutChoosing_blanksItAndSavesNoPlace() {
    typeLocation("Vid")

    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).performClick()

    composeTestRule
        .onNodeWithTag(TaskFormTags.LOCATION_FIELD)
        .assert(!hasText("Vid", substring = true))
    composeTestRule.clickOnCreate(waitForRedirection = true)
    assertNull(savedTasks().single().location)
  }
}
