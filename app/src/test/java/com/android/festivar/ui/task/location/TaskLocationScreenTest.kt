// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.location

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.map.LocationChoice
import com.android.festivar.ui.components.map.LocationContent
import com.android.festivar.ui.components.map.LocationScreenKind
import com.android.festivar.ui.components.map.LocationUiState
import com.android.festivar.ui.components.map.MapStateScreenTestTags
import com.android.festivar.ui.theme.AppTheme
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests of the position screen of a task. The map itself cannot be tapped here. */
@RunWith(AndroidJUnit4::class)
class TaskLocationScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var saves = 0
  private var retries = 0

  private val chosen =
      LocationUiState(
          choice = LocationChoice(EPFL_LOCATION, "Stage"),
          cameraCenter = EPFL_LOCATION,
          isLoading = false,
      )

  private fun setContent(state: LocationUiState) {
    composeTestRule.setContent {
      AppTheme {
        LocationContent(
            state = state,
            kind = LocationScreenKind.TASK,
            onBack = {},
            onRetry = { retries++ },
            onMapClick = {},
            onNameChange = {},
            onSave = { saves++ },
        )
      }
    }
  }

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  /** Breaks if a loading screen has no spinner, or already shows the sheet. */
  @Test
  fun whileLoading_showsASpinner() {
    setContent(LocationUiState())

    node(MapStateScreenTestTags.LOADING).assertIsDisplayed()
    node(TaskLocationScreenTestTags.PLACE_HERE).assertDoesNotExist()
  }

  /** Breaks if a failed load offers no way to try again. */
  @Test
  fun afterAFailedLoad_retryLoadsAgain() {
    setContent(LocationUiState(isLoading = false))

    node(MapStateScreenTestTags.RETRY).performClick()

    composeTestRule.runOnIdle { assertEquals(1, retries) }
  }

  /** Breaks if "Place here" is offered before a place is chosen. */
  @Test
  fun withoutPlace_hasNoButton() {
    setContent(chosen.copy(choice = LocationChoice()))

    node(TaskLocationScreenTestTags.BACK).assertIsDisplayed()
    node(TaskLocationScreenTestTags.PLACE_HERE).assertDoesNotExist()
  }

  /** Breaks if "Place here" can be pressed with a blank name. */
  @Test
  fun withABlankName_theButtonIsDisabled() {
    setContent(chosen.copy(choice = LocationChoice(EPFL_LOCATION, " ")))

    node(TaskLocationScreenTestTags.PLACE_HERE).assertIsNotEnabled()
  }

  /** Breaks if a named place cannot be saved, or an error shows before any save. */
  @Test
  fun withANamedPlace_theButtonSaves() {
    setContent(chosen)

    node(TaskLocationScreenTestTags.PLACE_HERE).assertIsEnabled().performClick()

    node(TaskLocationScreenTestTags.SAVE_ERROR).assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(1, saves) }
  }

  /** Breaks if saving shows no spinner, or the button can be pressed again. */
  @Test
  fun whileSaving_showsTheSpinnerInTheDisabledButton() {
    setContent(chosen.copy(isSaving = true))

    composeTestRule
        .onNodeWithTag(TaskLocationScreenTestTags.SAVING_INDICATOR, useUnmergedTree = true)
        .assertExists()
    node(TaskLocationScreenTestTags.PLACE_HERE).assertIsNotEnabled()
  }

  /** Breaks if a failed save is silent, or does not let the user try again. */
  @Test
  fun afterAFailedSave_showsTheErrorAboveTheButton() {
    setContent(chosen.copy(errorMsg = R.string.task_location_save_failed))

    node(TaskLocationScreenTestTags.SAVE_ERROR).assertIsDisplayed()
    node(TaskLocationScreenTestTags.PLACE_HERE).assertIsEnabled()
  }

  /** Breaks if the preview no longer shows a chosen place. */
  @Test
  fun preview_showsAChosenPlace() {
    composeTestRule.setContent { TaskLocationContentPreview() }

    node(TaskLocationScreenTestTags.PLACE_HERE).assertIsDisplayed()
  }

  /** Breaks if the preview ignores what is typed, so the screen cannot be tried from it. */
  @Test
  fun preview_keepsTheTypedName() {
    composeTestRule.setContent { TaskLocationContentPreview() }

    node(TaskLocationScreenTestTags.NAME_FIELD).performTextReplacement("Bar")

    node(TaskLocationScreenTestTags.NAME_FIELD).assertTextContains("Bar")
  }

  /** Breaks if the loading preview no longer shows the spinner. */
  @Test
  fun loadingPreview_showsASpinner() {
    composeTestRule.setContent { TaskLocationLoadingPreview() }

    node(MapStateScreenTestTags.LOADING).assertIsDisplayed()
  }

  /** Breaks if the load error preview no longer offers a retry. */
  @Test
  fun loadErrorPreview_offersARetry() {
    composeTestRule.setContent { TaskLocationLoadErrorPreview() }

    node(MapStateScreenTestTags.RETRY).assertIsDisplayed()
  }

  /** Breaks if the save error preview no longer shows the error. */
  @Test
  fun saveErrorPreview_showsTheError() {
    composeTestRule.setContent { TaskLocationSaveErrorPreview() }

    node(TaskLocationScreenTestTags.SAVE_ERROR).assertIsDisplayed()
  }

  /**
   * A ViewModel for "lead", who can edit the task, or for "staff", who cannot. Its first
   * [failedReads] reads of the task fail, and its writes wait for [editGate] when there is one.
   */
  private fun viewModel(
      userId: String,
      failedReads: Int = 0,
      editGate: CompletableDeferred<Unit>? = null,
  ): TaskLocationViewModel {
    val start = ZonedDateTime.now().plusDays(1)
    val event =
        Event(
            eventId = "event-1",
            ownerId = "lead",
            title = "Summer festival",
            members = listOf(User(uid = "lead"), User(uid = "staff")),
            roles = mapOf("lead" to Role.OWNER, "staff" to Role.STAFF),
            startDate = start,
            endDate = start.plusDays(1),
        )
    val tasks = TasksRepositoryLocal()
    runBlocking {
      tasks.addTask(
          Task(taskId = "task-1", eventId = "event-1", title = "Run power", ownerId = "lead")
      )
    }
    var failures = failedReads
    val unreliable =
        object : TasksRepository by tasks {
          override suspend fun getTask(taskId: String): Task {
            if (failures-- > 0) throw IllegalStateException("offline")
            return tasks.getTask(taskId)
          }

          override suspend fun editTask(taskId: String, newValue: Task) {
            editGate?.await()
            tasks.editTask(taskId, newValue)
          }
        }
    return TaskLocationViewModel(
        "task-1",
        userId,
        DataRepositoryLocal(
            FakeAuthRepository(),
            tasksRepository = unreliable,
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        ),
    )
  }

  /** Breaks if the typed name is not kept, or the screen does not leave once the place is saved. */
  @Test
  fun screen_afterASave_callsOnSaved() {
    val viewModel = viewModel("lead")
    var saved = 0
    composeTestRule.setContent {
      AppTheme { TaskLocationScreen(viewModel, onBack = {}, onSaved = { saved++ }) }
    }
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { viewModel.placeAt(EPFL_LOCATION) }
    node(TaskLocationScreenTestTags.NAME_FIELD).performTextInput("Stage")

    node(TaskLocationScreenTestTags.PLACE_HERE).performClick()

    composeTestRule.waitForIdle()

    composeTestRule.runOnIdle { assertEquals(1, saved) }
  }

  /** Breaks if the retry of the screen does not load the task again. */
  @Test
  fun screen_afterAFailedLoad_retryShowsTheMap() {
    val viewModel = viewModel("lead", failedReads = 1)
    composeTestRule.setContent {
      AppTheme { TaskLocationScreen(viewModel, onBack = {}, onSaved = {}) }
    }
    composeTestRule.waitForIdle()

    node(MapStateScreenTestTags.RETRY).performClick()
    composeTestRule.waitForIdle()

    node(MapStateScreenTestTags.RETRY).assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(EPFL_LOCATION, viewModel.uiState.value.cameraCenter) }
  }

  /** Breaks if the back arrow or system back leaves the screen while the place is saved. */
  @Test
  fun screen_whileSaving_backDoesNotLeave() {
    val viewModel = viewModel("lead", editGate = CompletableDeferred())
    var backs = 0
    lateinit var dispatcher: OnBackPressedDispatcher
    composeTestRule.setContent {
      dispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
      AppTheme { TaskLocationScreen(viewModel, onBack = { backs++ }, onSaved = {}) }
    }
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { viewModel.placeAt(EPFL_LOCATION) }
    node(TaskLocationScreenTestTags.NAME_FIELD).performTextInput("Stage")
    node(TaskLocationScreenTestTags.PLACE_HERE).performClick()
    node(TaskLocationScreenTestTags.SAVING_INDICATOR).assertIsDisplayed()

    node(TaskLocationScreenTestTags.BACK).performClick()
    composeTestRule.runOnIdle { dispatcher.onBackPressed() }

    composeTestRule.runOnIdle { assertEquals(0, backs) }
  }

  /** Breaks if the back arrow or system back no longer leaves a screen which is not saving. */
  @Test
  fun screen_whenNotSaving_backLeaves() {
    val viewModel = viewModel("lead")
    var backs = 0
    lateinit var dispatcher: OnBackPressedDispatcher
    composeTestRule.setContent {
      dispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
      AppTheme { TaskLocationScreen(viewModel, onBack = { backs++ }, onSaved = {}) }
    }
    composeTestRule.waitForIdle()

    node(TaskLocationScreenTestTags.BACK).performClick()
    composeTestRule.runOnIdle { dispatcher.onBackPressed() }

    composeTestRule.runOnIdle { assertEquals(2, backs) }
  }

  /** Breaks if a member who cannot edit the task stays on the screen, or is sent back twice. */
  @Test
  fun screen_withoutPermission_callsOnBack() {
    var backs = 0
    val viewModel = viewModel("staff")
    composeTestRule.setContent {
      AppTheme { TaskLocationScreen(viewModel, onBack = { backs++ }, onSaved = {}) }
    }

    composeTestRule.waitForIdle()

    composeTestRule.runOnIdle { assertEquals(1, backs) }
  }
}
