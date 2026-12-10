// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.task.create

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.task.Priority
import com.android.festivar.ui.components.datetime.pickDays
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.components.forms.LONG_TEXT_MAX_LENGTH
import com.android.festivar.ui.components.forms.checkTheOnlyCounterIsUnder
import com.android.festivar.ui.task.MAX_ESTIMATED_MINUTES
import com.android.festivar.ui.task.MAX_MAX_ASSIGN
import com.android.festivar.ui.task.TaskFormTags
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the Create task screen on a device or emulator, through the tags annotated in Figma. The
 * validation rules and the saving logic are tested in `CreateTaskViewModelTest`; these tests check
 * that the screen shows them and forwards the user's input.
 */
@RunWith(AndroidJUnit4::class)
class CreateTaskScreenInstrumentedTest : CreateTaskTest() {
  @get:Rule val composeTestRule = createComposeRule()

  private val fieldTags =
      listOf(
          TaskFormTags.TITLE_FIELD,
          TaskFormTags.DESCRIPTION_FIELD,
          TaskFormTags.LOCATION_FIELD,
          TaskFormTags.DATES_FIELD,
          TaskFormTags.START_TIME_FIELD,
          TaskFormTags.END_TIME_FIELD,
          TaskFormTags.PRIORITY_SELECTOR,
          TaskFormTags.MAX_ASSIGN_FIELD,
          TaskFormTags.ESTIMATED_TIME_FIELD,
      )

  @Before
  override fun setUp() {
    super.setUp()
    composeTestRule.showCreateTaskScreen()
  }

  /**
   * Breaks if the screen loses its back button, title, Create button or a field, Create is enabled
   * on an empty form, or an error shows.
   */
  @Test
  fun displayAllComponents() {
    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(TaskFormTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals("Create task")
    composeTestRule
        .onNodeWithTag(TaskFormTags.SUBMIT_BUTTON)
        .assertIsDisplayed()
        .assertIsNotEnabled() // The form is empty.
    fieldTags.forEach { composeTestRule.onNodeWithTag(it).performScrollTo().assertIsDisplayed() }
    composeTestRule.checkNoFieldErrorIsDisplayed()
  }

  /**
   * Breaks if the description loses its long limit and counter, or if another field (e.g. the
   * title) gets a counter too.
   */
  @Test
  fun onlyTheDescriptionShowsACharacterCounter() {
    composeTestRule.checkTheOnlyCounterIsUnder(
        TaskFormTags.DESCRIPTION_FIELD,
        "0/$LONG_TEXT_MAX_LENGTH",
    )
  }

  /**
   * Breaks if a blank title shows no error or allows Create, or the error stays once a title is
   * entered.
   */
  @Test
  fun aBlankTitleShowsAnErrorUntilATitleIsEntered() {
    composeTestRule.enterCreateTaskTitle(" ") // Title is mandatory
    composeTestRule.checkTitleErrorIsDisplayed()
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsNotEnabled()

    composeTestRule.enterCreateTaskTitle("Run power to stage")

    composeTestRule.checkNoFieldErrorIsDisplayed()
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsEnabled()
  }

  /** Breaks if the times can be set before a day is chosen, or stay disabled after one is. */
  @Test
  fun theTimesWaitForADay() {
    composeTestRule.onNodeWithTag(TaskFormTags.START_TIME_FIELD).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(TaskFormTags.END_TIME_FIELD).assertIsNotEnabled()

    composeTestRule.pickDays(TaskFormTags.DATES_FIELD, completeForm.range.startDate!!)

    composeTestRule.onNodeWithTag(TaskFormTags.START_TIME_FIELD).assertIsEnabled()
    composeTestRule.onNodeWithTag(TaskFormTags.END_TIME_FIELD).assertIsEnabled()
  }

  /**
   * Breaks if an end that is not after the start, here the same minute on the same day, is not
   * reported under the times until the end moves to a later day.
   */
  @Test
  fun anEndNotAfterTheStartShowsAnErrorUntilTheScheduleIsFixed() {
    val day: LocalDate = completeForm.range.startDate!!
    composeTestRule.enterCreateTaskTitle("Run power to stage")
    composeTestRule.pickDays(TaskFormTags.DATES_FIELD, day)
    composeTestRule.pickCreateTaskTime(
        TaskFormTags.START_TIME_FIELD,
        PICKER_DEFAULT_TIME,
    )
    composeTestRule.pickCreateTaskTime(TaskFormTags.END_TIME_FIELD, PICKER_DEFAULT_TIME)
    composeTestRule.checkEndDateErrorIsDisplayed(FieldError.END_BEFORE_START)
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsNotEnabled()

    composeTestRule.pickDays(TaskFormTags.DATES_FIELD, day, day.plusDays(1))

    composeTestRule.checkNoFieldErrorIsDisplayed()
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsEnabled()
  }

  /** Breaks if the create screen lets the user pick a day that is over. */
  @Test
  fun aPastDayCannotBePickedOnTheCreateScreen() {
    // The screen has no `today` parameter, so yesterday is taken from the real clock.
    composeTestRule.pickDays(TaskFormTags.DATES_FIELD, LocalDate.now().minusDays(1))

    assertNull(viewModel.uiState.value.form.range.startDate)
  }

  /**
   * Breaks if the people needed do not start at one with the minus disabled and the plus enabled.
   */
  @Test
  fun thePeopleNeededStepperStartsAtOneWithTheMinusDisabled() {
    composeTestRule.checkCreateTaskMaxAssignIs(1)
    composeTestRule.onNodeWithTag(TaskFormTags.MAX_ASSIGN_DECREASE_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(TaskFormTags.MAX_ASSIGN_INCREASE_BUTTON).assertIsEnabled()
  }

  /** Breaks if the screen does not give the people needed stepper its maximum. */
  @Test
  fun typingAHugeNumberOfPeopleKeepsOnlyThreeDigits() {
    composeTestRule.enterCreateTaskMaxAssign("2147483647")

    // The state description is the number of the form, not the typed text.
    composeTestRule.checkCreateTaskMaxAssignIs(214)
  }

  /** Breaks if plus stays enabled once the people needed reach the maximum. */
  @Test
  fun thePlusIsDisabledAtTheMaximumNumberOfPeople() {
    composeTestRule.enterCreateTaskMaxAssign(MAX_MAX_ASSIGN.toString())

    composeTestRule.checkCreateTaskMaxAssignIs(MAX_MAX_ASSIGN)
    composeTestRule.onNodeWithTag(TaskFormTags.MAX_ASSIGN_INCREASE_BUTTON).assertIsNotEnabled()
  }

  /**
   * Breaks if emptying the people needed, or typing 0, shows no error or allows Create, if the
   * field is filled again with the number of before, or if the error stays once a number is typed.
   */
  @Test
  fun emptyingThePeopleNeededShowsAnErrorUntilANumberIsTyped() {
    composeTestRule.enterCreateTaskTitle("Run power to stage")
    composeTestRule.enterCreateTaskMaxAssign("5")

    listOf("", "0").forEach { typed ->
      composeTestRule.enterCreateTaskMaxAssign(typed)

      composeTestRule.checkCreateTaskMaxAssignFieldShows(typed)
      composeTestRule.checkMaxAssignErrorIsDisplayed()
      composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsNotEnabled()
    }

    composeTestRule.enterCreateTaskMaxAssign("4")

    composeTestRule.checkCreateTaskMaxAssignIs(4)
    composeTestRule.checkNoFieldErrorIsDisplayed()
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsEnabled()
  }

  /** Breaks if plus on an emptied people needed does not give one person and clear the error. */
  @Test
  fun thePlusOnAnEmptiedPeopleNeededGivesOnePerson() {
    composeTestRule.enterCreateTaskTitle("Run power to stage")
    composeTestRule.enterCreateTaskMaxAssign("")

    composeTestRule
        .onNodeWithTag(TaskFormTags.MAX_ASSIGN_INCREASE_BUTTON)
        .performScrollTo()
        .performClick()

    composeTestRule.checkCreateTaskMaxAssignIs(1)
    composeTestRule.checkCreateTaskMaxAssignFieldShows("1")
    composeTestRule.checkNoFieldErrorIsDisplayed()
  }

  /**
   * Breaks if plus and minus do not change the people needed by one, down to one, or the stepper
   * shows an error.
   */
  @Test
  fun thePlusAndMinusChangeThePeopleNeededByOneDownToOne() {
    composeTestRule.enterCreateTaskTitle("Run power to stage")

    composeTestRule.increaseCreateTaskMaxAssign(times = 2)
    composeTestRule.checkCreateTaskMaxAssignIs(3)
    composeTestRule.onNodeWithTag(TaskFormTags.MAX_ASSIGN_DECREASE_BUTTON).assertIsEnabled()

    composeTestRule.decreaseCreateTaskMaxAssign()
    composeTestRule.checkCreateTaskMaxAssignIs(2)
    composeTestRule.decreaseCreateTaskMaxAssign()
    composeTestRule.checkCreateTaskMaxAssignIs(1)

    composeTestRule.onNodeWithTag(TaskFormTags.MAX_ASSIGN_DECREASE_BUTTON).assertIsNotEnabled()
    composeTestRule.checkNoFieldErrorIsDisplayed() // The stepper can never be invalid.
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsEnabled()
  }

  /**
   * Breaks if an estimate of zero shows no error or allows Create, or the error stays once it is
   * cleared.
   */
  @Test
  fun anEstimatedTimeOfZeroShowsAnErrorUntilItIsFixedOrCleared() {
    composeTestRule.enterCreateTaskTitle("Run power to stage")
    composeTestRule.enterCreateTaskEstimatedTime("0")
    composeTestRule.checkEstimatedTimeErrorIsDisplayed()
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsNotEnabled()

    composeTestRule.enterCreateTaskEstimatedTime("") // Optional: empty is fine.

    composeTestRule.checkNoFieldErrorIsDisplayed()
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsEnabled()
  }

  /** Breaks if an estimated time above the maximum shows no error of its own or allows Create. */
  @Test
  fun anEstimatedTimeAboveTheMaximumShowsAnErrorUntilItIsShortened() {
    composeTestRule.enterCreateTaskTitle("Run power to stage")
    composeTestRule.enterCreateTaskEstimatedTime((MAX_ESTIMATED_MINUTES + 1).toString())
    composeTestRule.checkEstimatedTimeErrorIsDisplayed(FieldError.TOO_LONG_ESTIMATED_TIME)
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsNotEnabled()

    composeTestRule.enterCreateTaskEstimatedTime(MAX_ESTIMATED_MINUTES.toString())

    composeTestRule.checkNoFieldErrorIsDisplayed()
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsEnabled()
  }

  /** Breaks if a minus sign typed in the estimated time is kept. */
  @Test
  fun aMinusSignTypedInTheEstimatedTimeIsNotKept() {
    composeTestRule.enterCreateTaskEstimatedTime("-")
    composeTestRule
        .onNodeWithTag(TaskFormTags.ESTIMATED_TIME_FIELD)
        .assert(!hasText("-", substring = true))

    composeTestRule.enterCreateTaskEstimatedTime("-30")
    composeTestRule
        .onNodeWithTag(TaskFormTags.ESTIMATED_TIME_FIELD)
        .assert(hasText("30", substring = true) and !hasText("-", substring = true))
  }

  /** Breaks if the priority, the people needed or the estimated time are not saved on the task. */
  @Test
  fun savingThePriorityThePeopleAndTheEstimatedTimeAddsThemToTheTask() {
    composeTestRule.enterCreateTaskTitle("Run power to stage")
    composeTestRule.pickCreateTaskPriority(Priority.URGENT)
    composeTestRule.increaseCreateTaskMaxAssign(times = 2)
    composeTestRule.enterCreateTaskEstimatedTime("90")
    composeTestRule.clickOnCreate(waitForRedirection = true)

    val saved = savedTasks().single()
    assertEquals(Priority.URGENT, saved.priority)
    assertEquals(3, saved.maxAssign)
    assertEquals(Duration.ofMinutes(90), saved.estimatedTime)
  }

  /**
   * Breaks if saving a complete form does not store the task with its fields, or does not call
   * onCreated instead of onBack.
   */
  @Test
  fun savingACompleteFormAddsTheTaskAndRedirects() {
    composeTestRule.enterCreateTaskDetails(completeForm)
    composeTestRule.clickOnCreate(waitForRedirection = true)

    val saved = savedTasks().single()
    assertEquals(EVENT_ID, saved.eventId)
    assertEquals(completeForm.title, saved.title)
    assertEquals(completeForm.description, saved.description)
    assertNull(saved.location)
    assertEquals(completeForm.startDateTime, saved.startTime)
    assertEquals(completeForm.endDateTime, saved.endTime)
    assertEquals(1, createdCount)
    assertEquals(0, backCount)
  }

  /**
   * Breaks if a failed save shows no error or stores a task, or the retry does not save it and
   * clear the error.
   */
  @Test
  fun aFailedSaveShowsAnErrorAndCanBeRetried() {
    addTaskFails = true
    composeTestRule.enterCreateTaskDetails(titleOnlyForm)
    composeTestRule.clickOnCreate()

    composeTestRule.waitUntil(UI_WAIT_TIMEOUT) { viewModel.uiState.value.errorMsg != null }
    val message =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(R.string.create_task_error_save_failed)
    composeTestRule
        .onNodeWithTag(TaskFormTags.SAVE_ERROR)
        .assertIsDisplayed()
        .assertTextEquals(message)
    assertTrue(savedTasks().isEmpty())
    assertEquals(0, createdCount)

    addTaskFails = false
    composeTestRule.clickOnCreate(waitForRedirection = true)

    composeTestRule.onNodeWithTag(TaskFormTags.SAVE_ERROR).assertDoesNotExist()
    assertEquals(titleOnlyForm.title, savedTasks().single().title)
    assertEquals(1, createdCount)
  }

  /**
   * Breaks if back leaves or the inputs stay enabled while saving, or they are not enabled again
   * once saved.
   */
  @Test
  fun savingBlocksBackAndDisablesInputsUntilSaveFinishes() {
    addTaskGate = CompletableDeferred()
    composeTestRule.enterCreateTaskDetails(titleOnlyForm)
    composeTestRule.clickOnCreate()

    composeTestRule.waitUntil(UI_WAIT_TIMEOUT) { viewModel.uiState.value.isSaving }
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(TaskFormTags.DESCRIPTION_FIELD).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).performClick()
    Espresso.pressBack()
    composeTestRule.waitForIdle()

    assertEquals(0, backCount)
    assertTrue(viewModel.uiState.value.isSaving)

    addTaskGate?.complete(Unit)
    composeTestRule.waitUntil(UI_WAIT_TIMEOUT) { createdCount == 1 }
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).assertIsEnabled()
  }

  /** Breaks if the fields or back stay blocked once a save has failed. */
  @Test
  fun afterAFailedSave_theFieldsAndBackWorkAgain() {
    addTaskFails = true
    composeTestRule.enterCreateTaskDetails(titleOnlyForm)
    composeTestRule.clickOnCreate()

    composeTestRule.waitUntil(UI_WAIT_TIMEOUT) { viewModel.uiState.value.errorMsg != null }

    composeTestRule.onNodeWithTag(TaskFormTags.SAVE_ERROR).assertIsDisplayed()
    listOf(
            TaskFormTags.TITLE_FIELD,
            TaskFormTags.DESCRIPTION_FIELD,
            TaskFormTags.LOCATION_FIELD,
        )
        .forEach { composeTestRule.onNodeWithTag(it).assertIsEnabled() }
    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertIsDisplayed()
  }

  /** Breaks if the back arrow on an untouched form asks before leaving. */
  @Test
  fun goingBackFromAnUntouchedFormLeavesWithoutAsking() {
    composeTestRule.clickOnBack()
    assertEquals(1, backCount)
  }

  /** Breaks if the back arrow on an edited form leaves without asking, or Keep editing leaves. */
  @Test
  fun goingBackFromAnEditedFormAsksBeforeLeaving() {
    composeTestRule.enterCreateTaskDetails(completeForm)
    composeTestRule.clickOnBack()
    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.create_task_discard_title)).assertIsDisplayed()
    assertEquals(0, backCount)

    composeTestRule.onNodeWithTag(TaskFormTags.KEEP_EDITING_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertDoesNotExist()
    assertEquals(0, backCount)
  }

  /** Breaks if system back on an untouched form asks before leaving. */
  @Test
  fun systemBackFromAnUntouchedFormLeavesWithoutAsking() {
    Espresso.pressBack()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertDoesNotExist()
    assertEquals(1, backCount)
  }

  /** Breaks if system back on an edited form leaves without asking. */
  @Test
  fun systemBackFromAnEditedFormAsksBeforeLeaving() {
    composeTestRule.enterCreateTaskDetails(completeForm)

    Espresso.pressBack()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertIsDisplayed()
    assertEquals(0, backCount)
  }

  /** Breaks if system back on the open discard dialog leaves instead of closing it. */
  @Test
  fun systemBackDismissesTheOpenDiscardDialogAndStaysOnTheForm() {
    composeTestRule.enterCreateTaskDetails(completeForm)
    Espresso.pressBack()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertIsDisplayed()

    Espresso.pressBack() // Closes the dialog, like "Keep editing".
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE).assertIsDisplayed()
    assertEquals(0, backCount)
  }

  /** Breaks if going back once the task is created asks before leaving. */
  @Test
  fun goingBackOnceTheTaskIsCreatedLeavesWithoutAsking() {
    composeTestRule.enterCreateTaskDetails(completeForm)
    composeTestRule.clickOnCreate(waitForRedirection = true)

    composeTestRule.clickOnBack()

    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertDoesNotExist()
    assertEquals(1, backCount)
  }

  /** Breaks if discarding an edited form saves the task or stays on the screen. */
  @Test
  fun discardingAnEditedFormLeavesTheScreenWithoutSaving() {
    composeTestRule.enterCreateTaskDetails(completeForm)
    composeTestRule.clickOnBack()
    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_BUTTON).performClick()
    assertEquals(1, backCount)
    assertEquals(0, createdCount)
    assertTrue(savedTasks().isEmpty())
  }
}
