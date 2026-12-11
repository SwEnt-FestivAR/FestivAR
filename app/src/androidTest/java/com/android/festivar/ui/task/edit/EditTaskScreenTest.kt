// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.edit

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.components.datetime.DateRangePickerTestTags
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.datetime.formatDate
import com.android.festivar.ui.components.datetime.pickDays
import com.android.festivar.ui.task.TaskFormActions
import com.android.festivar.ui.task.TaskFormState
import com.android.festivar.ui.task.TaskFormTags
import com.android.festivar.ui.theme.AppTheme
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Wiring of the Edit task screen: it shows the ViewModel's state and forwards the user's input. The
 * rules (what can be saved, what counts as a change) are unit tested in `EditTaskViewModelTest`.
 */
@RunWith(AndroidJUnit4::class)
class EditTaskScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val task =
      Task(
          taskId = "t1",
          eventId = "e1",
          title = "Run power to stage",
          maxAssign = 3,
          assignees = listOf(User("u1"), User("u2")),
          ownerId = "owner-1",
      )

  // FAKE: the in-memory repository. STUB over it: getTask waits for loadGate while it is not null,
  // so the spinner can be seen before the task arrives, and fails while loadFails. editTask waits
  // for saveGate the same way, so a save can be kept running, and fails while editFails.
  private val local = TasksRepositoryLocal()
  private var loadGate: CompletableDeferred<Unit>? = null
  private var saveGate: CompletableDeferred<Unit>? = null
  private var editFails = false
  private var loadFails = false
  private val repository =
      object : TasksRepository by local {
        override suspend fun getTask(taskId: String): Task {
          loadGate?.await()
          if (loadFails) throw IllegalStateException("offline")
          return local.getTask(taskId)
        }

        override suspend fun editTask(taskId: String, newValue: Task) {
          saveGate?.await()
          if (editFails) throw IllegalStateException("offline")
          local.editTask(taskId, newValue)
        }
      }
  // The event of the task: "owner-1" created it as a team lead, "volunteer-1" is staff.
  private val event =
      ZonedDateTime.now().plusDays(1).let { start ->
        Event(
            eventId = "e1",
            ownerId = "organizer",
            title = "Summer festival",
            members = listOf("organizer", "owner-1", "volunteer-1").map { User(it) },
            roles =
                mapOf(
                    "organizer" to Role.OWNER,
                    "owner-1" to Role.TEAM_LEAD,
                    "volunteer-1" to Role.STAFF,
                ),
            startDate = start,
            endDate = start.plusDays(1),
        )
      }
  // The ViewModel only reaches the tasks and the events through the DataRepository.
  private val dataRepository =
      DataRepositoryLocal(
          FakeAuthRepository(),
          tasksRepository = repository,
          eventsRepository = EventsRepositoryLocal(listOf(event)),
      )

  private var savedCount = 0
  private var backCount = 0

  private fun seed() = runBlocking { local.addTask(task) }

  private fun stored(): Task = runBlocking { local.getTask(task.taskId) }

  private fun exists(tag: String) =
      composeTestRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

  private fun showScreen(userId: String = "owner-1") {
    val viewModel = EditTaskViewModel(task.taskId, userId, dataRepository)
    composeTestRule.setContent {
      AppTheme {
        EditTaskScreen(
            viewModel = viewModel,
            onBack = { backCount++ },
            onSaved = { savedCount++ },
        )
      }
    }
  }

  private fun showLoadedScreen(userId: String = "owner-1") {
    seed()
    showScreen(userId)
    composeTestRule.waitUntil(5_000) { exists(TaskFormTags.TITLE_FIELD) }
  }

  private fun editTitle(title: String) =
      composeTestRule
          .onNodeWithTag(TaskFormTags.TITLE_FIELD)
          .performScrollTo()
          .performTextReplacement(title)

  private fun startASave() {
    saveGate = CompletableDeferred()
    showLoadedScreen()
    editTitle("Run power to the stage")
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).performClick()
  }

  /** Breaks if the spinner is not shown while loading, or the form is not filled from the task. */
  @Test
  fun theScreenShowsTheSpinnerThenTheFilledForm() {
    seed()
    loadGate = CompletableDeferred()
    showScreen()

    composeTestRule.onNodeWithTag(EditTaskScreenTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EditTaskScreenTestTags.LOADING).assertIsDisplayed()

    loadGate?.complete(Unit)
    composeTestRule.waitUntil(5_000) { exists(TaskFormTags.TITLE_FIELD) }
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).assert(hasText(task.title))
    assertFalse(exists(EditTaskScreenTestTags.LOADING))
  }

  /** Breaks if the edit screen does not open the days of a task that already ended, selected. */
  @Test
  fun aTaskThatEndedOpensItsDaysSelected() {
    val start = ZonedDateTime.of(2020, 3, 10, 9, 0, 0, 0, ZoneId.systemDefault())
    runBlocking { local.addTask(task.copy(startTime = start, endTime = start.plusHours(1))) }
    showScreen()
    composeTestRule.waitUntil(5_000) { exists(TaskFormTags.TITLE_FIELD) }

    composeTestRule.onNodeWithTag(TaskFormTags.DATES_FIELD).performScrollTo().performClick()

    composeTestRule
        .onNode(
            hasText(formatDate(start.toLocalDate()), substring = true) and
                hasAnyAncestor(hasTestTag(DateRangePickerTestTags.SUMMARY))
        )
        .assertIsDisplayed()
  }

  /** Breaks if the dates picker of the edit screen refuses days that are over. */
  @Test
  fun pastDaysCanBePicked() {
    val pastDay = LocalDate.of(2020, 3, 10)
    val ranges = mutableListOf<DateTimeRange>()
    composeTestRule.setContent {
      AppTheme {
        EditTaskContent(
            state =
                EditTaskUiState(
                    task = task,
                    form = TaskFormState(title = task.title, allowPast = true),
                ),
            actions = TaskFormActions(onRangeChange = ranges::add),
            onRetry = {},
        )
      }
    }

    composeTestRule.pickDays(TaskFormTags.DATES_FIELD, pastDay)

    assertEquals(pastDay, ranges.single().startDate)
  }

  /** Breaks if a state that has not been loaded yet shows the load error instead of the spinner. */
  @Test
  fun beforeTheLoadRunsTheScreenShowsTheSpinnerNotTheLoadError() {
    val notLoaded = EditTaskViewModel(task.taskId, "owner-1", dataRepository).uiState.value
    composeTestRule.setContent {
      AppTheme {
        EditTaskContent(
            state = notLoaded,
            actions = TaskFormActions(),
            onRetry = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(EditTaskScreenTestTags.LOADING).assertIsDisplayed()
    assertFalse(exists(EditTaskScreenTestTags.LOAD_ERROR))
  }

  /** Breaks if a failed load shows no error, or the retry does not load the task again. */
  @Test
  fun aFailedLoadShowsTheLoadErrorAndRetryReloads() {
    seed()
    loadFails = true
    showScreen()
    composeTestRule.waitUntil(5_000) { exists(EditTaskScreenTestTags.LOAD_ERROR) }
    composeTestRule.onNodeWithTag(EditTaskScreenTestTags.LOAD_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).assertIsDisplayed()

    loadFails = false
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).performClick()

    composeTestRule.waitUntil(5_000) { exists(TaskFormTags.TITLE_FIELD) }
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).assert(hasText(task.title))
  }

  /**
   * Breaks if a task that is not stored shows the load error or a retry that can never succeed,
   * says nothing, or "Close" does not leave the screen exactly once.
   */
  @Test
  fun aMissingTaskSaysSoWithNoRetryAndCloseLeaves() {
    showScreen()
    composeTestRule.waitUntil(5_000) { exists(EditTaskScreenTestTags.GONE) }

    composeTestRule
        .onNodeWithTag(EditTaskScreenTestTags.GONE)
        .assertIsDisplayed()
        .assertTextEquals(
            InstrumentationRegistry.getInstrumentation()
                .targetContext
                .getString(R.string.edit_task_gone)
        )
    assertFalse(exists(EditTaskScreenTestTags.LOAD_ERROR))
    assertFalse(exists(RetryButtonTestTags.BUTTON))
    composeTestRule.onNodeWithTag(EditTaskScreenTestTags.GONE_CLOSE).performClick()

    composeTestRule.waitForIdle()
    assertEquals(1, backCount)
  }

  /**
   * Breaks if saving a task deleted meanwhile keeps the form with a save error, or if leaving then
   * asks to discard edits that can no longer be saved.
   */
  @Test
  fun aTaskDeletedWhileEditingSaysSoAndLeavesWithoutAsking() {
    showLoadedScreen()
    editTitle("Run power to the stage")
    runBlocking { local.deleteTask(task.taskId) }

    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).performClick()

    composeTestRule.waitUntil(5_000) { exists(EditTaskScreenTestTags.GONE) }
    assertFalse(exists(TaskFormTags.TITLE_FIELD))
    assertFalse(exists(TaskFormTags.SAVE_ERROR))
    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()
    assertFalse(exists(TaskFormTags.DISCARD_DIALOG))
    assertEquals(1, backCount)
    assertEquals(0, savedCount)
  }

  /** Breaks if the screen does not pass maxAssignError or canSave to the form. */
  @Test
  fun peopleNeededBelowTheAssigneesShowsTheErrorAndDisablesSave() {
    showLoadedScreen()
    repeat(2) {
      composeTestRule
          .onNodeWithTag(TaskFormTags.MAX_ASSIGN_DECREASE_BUTTON)
          .performScrollTo()
          .performClick()
    }

    composeTestRule
        .onNodeWithTag(TaskFormTags.MAX_ASSIGN_ERROR)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsNotEnabled()
  }

  /** Breaks if the button does not call save, or onSaved is not called exactly once. */
  @Test
  fun savingCallsOnSavedOnce() {
    showLoadedScreen()
    editTitle("Run power to the stage")

    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).performClick()

    composeTestRule.waitUntil(5_000) { savedCount > 0 }
    composeTestRule.waitForIdle()
    assertEquals(1, savedCount)
    assertEquals("Run power to the stage", stored().title)
  }

  /** Breaks if back leaves an edited form without asking, or "Keep editing" leaves anyway. */
  @Test
  fun backWithChangesAsksBeforeLeaving() {
    showLoadedScreen()
    editTitle("Run power to the stage")

    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertIsDisplayed()

    composeTestRule.onNodeWithTag(TaskFormTags.KEEP_EDITING_BUTTON).performClick()
    composeTestRule.waitForIdle()
    assertFalse(exists(TaskFormTags.DISCARD_DIALOG))
    composeTestRule.onNodeWithTag(EditTaskScreenTestTags.SCREEN).assertIsDisplayed()
    assertEquals(0, backCount)
  }

  /**
   * Breaks if a user whose role cannot edit the task gets the form, or is not sent back exactly
   * once.
   */
  @Test
  fun aUserWhoCannotEditIsSentBackWithoutTheForm() {
    seed()
    showScreen(userId = "volunteer-1")

    composeTestRule.waitUntil(5_000) { backCount > 0 }
    composeTestRule.waitForIdle()
    assertEquals(1, backCount)
    assertFalse(exists(TaskFormTags.TITLE_FIELD))
    assertFalse(exists(TaskFormTags.DISCARD_DIALOG))
  }

  /** Breaks if the screen drops the save error from the form, or a failed save clears the edit. */
  @Test
  fun aFailedSaveShowsTheSaveErrorAndKeepsTheForm() {
    editFails = true
    showLoadedScreen()
    editTitle("Run power to the stage")

    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).performClick()

    composeTestRule.waitUntil(5_000) { exists(TaskFormTags.SAVE_ERROR) }
    composeTestRule.onNodeWithTag(TaskFormTags.SAVE_ERROR).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(TaskFormTags.TITLE_FIELD)
        .assert(hasText("Run power to the stage"))
    assertEquals(0, savedCount)
  }

  /** Breaks if "Discard" in the dialog does not leave the screen, or leaves it twice. */
  @Test
  fun discardingLeavesTheScreen() {
    showLoadedScreen()
    editTitle("Run power to the stage")

    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_BUTTON).performClick()

    composeTestRule.waitForIdle()
    assertEquals(1, backCount)
  }

  /** Breaks if the form can still be edited while it is being saved. */
  @Test
  fun whileSaving_theFieldsAreDisabled() {
    startASave()

    listOf(
            TaskFormTags.TITLE_FIELD,
            TaskFormTags.DESCRIPTION_FIELD,
            TaskFormTags.LOCATION_FIELD,
        )
        .forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }
  }

  /** Breaks if the user can leave while the save is still running. */
  @Test
  fun whileSaving_backDoesNothing() {
    startASave()

    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).performClick()

    composeTestRule.waitForIdle()
    assertFalse(exists(TaskFormTags.DISCARD_DIALOG))
    assertEquals(0, backCount)
  }

  /** Breaks if the fields or back stay blocked once a save has failed. */
  @Test
  fun afterAFailedSave_theFieldsAndBackWorkAgain() {
    editFails = true
    startASave()

    saveGate?.complete(Unit)
    composeTestRule.waitUntil(5_000) { exists(TaskFormTags.SAVE_ERROR) }

    listOf(
            TaskFormTags.TITLE_FIELD,
            TaskFormTags.DESCRIPTION_FIELD,
            TaskFormTags.LOCATION_FIELD,
        )
        .forEach { composeTestRule.onNodeWithTag(it).assertIsEnabled() }
    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertIsDisplayed()
  }
}
