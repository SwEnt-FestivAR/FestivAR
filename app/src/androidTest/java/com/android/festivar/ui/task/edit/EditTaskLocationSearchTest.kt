// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.edit

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.ui.task.TaskFormTags
import com.android.festivar.ui.theme.AppTheme
import java.io.IOException
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tests of the places suggested for the location on [EditTaskScreen]. */
@RunWith(AndroidJUnit4::class)
class EditTaskLocationSearchTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val stage = Location("Stage", GeoPosition(46.5191, 6.5668))
  private val vidy = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012))

  private val task =
      Task(
          taskId = "t1",
          eventId = "e1",
          title = "Run power to stage",
          location = stage,
          ownerId = "owner-1",
      )

  private val tasks = TasksRepositoryLocal().also { runBlocking { it.addTask(task) } }

  private val event =
      ZonedDateTime.now().plusDays(1).let { start ->
        Event(
            eventId = "e1",
            ownerId = "owner-1",
            title = "Summer festival",
            members = listOf(User("owner-1")),
            roles = mapOf("owner-1" to Role.OWNER),
            startDate = start,
            endDate = start.plusDays(1),
        )
      }

  private var savedCount = 0

  /** Shows the loaded screen, with [places] as the place search, and focuses the location. */
  private fun showAndFocusLocation(places: LocationRepository) {
    val viewModel =
        EditTaskViewModel(
            task.taskId,
            "owner-1",
            DataRepositoryLocal(
                FakeAuthRepository(),
                tasksRepository = tasks,
                eventsRepository = EventsRepositoryLocal(listOf(event)),
            ),
            locationRepository = places,
        )
    composeTestRule.setContent {
      AppTheme { EditTaskScreen(viewModel = viewModel, onBack = {}, onSaved = { savedCount++ }) }
    }
    composeTestRule.waitUntil(5_000) { exists(TaskFormTags.LOCATION_FIELD) }
    composeTestRule.onNodeWithTag(TaskFormTags.LOCATION_FIELD).performScrollTo().performClick()
  }

  private fun exists(tag: String) =
      composeTestRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

  private fun type(text: String) =
      composeTestRule.onNodeWithTag(TaskFormTags.LOCATION_FIELD).performTextReplacement(text)

  /** Breaks if the screen does not list the places found, or a tapped one is not saved. */
  @Test
  fun aSuggestedPlaceCanBeChosenAndSaved() {
    showAndFocusLocation { listOf(vidy) }

    type("Vidy")
    composeTestRule.waitUntil(5_000) { exists(TaskFormTags.LOCATION_RESULT) }
    composeTestRule.onNodeWithText(vidy.name).performClick()
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).performClick()

    composeTestRule.waitUntil(5_000) { savedCount > 0 }
    assertEquals(vidy, runBlocking { tasks.getTask(task.taskId) }.location)
  }

  /** Breaks if the screen shows no message when no place matches the text. */
  @Test
  fun aSearchWithoutResultSaysNoPlaceWasFound() {
    showAndFocusLocation { emptyList() }

    type("Nowhere")

    composeTestRule.waitUntil(5_000) { exists(TaskFormTags.LOCATION_NO_RESULT) }
    composeTestRule.onNodeWithTag(TaskFormTags.LOCATION_NO_RESULT).assertIsDisplayed()
  }

  /** Breaks if the screen shows no message when the search fails. */
  @Test
  fun aFailedSearchSaysTheSearchIsNotAvailable() {
    showAndFocusLocation { throw IOException("offline") }

    type("Vidy")

    composeTestRule.waitUntil(5_000) { exists(TaskFormTags.LOCATION_ERROR) }
    composeTestRule.onNodeWithTag(TaskFormTags.LOCATION_ERROR).assertIsDisplayed()
  }

  /** Breaks if the screen does not report that the location lost the focus. */
  @Test
  fun leavingATypedTextWithoutChoosingAPlaceBlanksTheField() {
    showAndFocusLocation { emptyList() }
    type("Main stage")

    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).performScrollTo().performClick()

    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(TaskFormTags.LOCATION_FIELD)
        .assert(!hasText("Main stage", substring = true))
  }
}
