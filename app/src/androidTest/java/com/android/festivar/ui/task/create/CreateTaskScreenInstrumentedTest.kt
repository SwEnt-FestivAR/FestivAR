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
          CreateTaskScreenTestTags.TITLE_FIELD,
          CreateTaskScreenTestTags.DESCRIPTION_FIELD,
          CreateTaskScreenTestTags.LOCATION_FIELD,
          CreateTaskScreenTestTags.DATES_FIELD,
          CreateTaskScreenTestTags.START_TIME_FIELD,
          CreateTaskScreenTestTags.END_TIME_FIELD,
          CreateTaskScreenTestTags.PRIORITY_SELECTOR,
          CreateTaskScreenTestTags.MAX_ASSIGN_FIELD,
          CreateTaskScreenTestTags.ESTIMATED_TIME_FIELD,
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
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals("Create task")
    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON)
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
        CreateTaskScreenTestTags.DESCRIPTION_FIELD,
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
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON).assertIsNotEnabled()

    composeTestRule.enterCreateTaskTitle("Run power to stage")

    composeTestRule.checkNoFieldErrorIsDisplayed()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON).assertIsEnabled()
  }

  /** Breaks if the times can be set before a day is chosen, or stay disabled after one is. */
  @Test
  fun theTimesWaitForADay() {
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.START_TIME_FIELD).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.END_TIME_FIELD).assertIsNotEnabled()

    composeTestRule.pickDays(CreateTaskScreenTestTags.DATES_FIELD, completeForm.range.startDate!!)

    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.START_TIME_FIELD).assertIsEnabled()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.END_TIME_FIELD).assertIsEnabled()
  }

  /**
   * Breaks if an end that is not after the start, here the same minute on the same day, is not
   * reported under the times until the end moves to a later day.
   */
  @Test
  fun anEndNotAfterTheStartShowsAnErrorUntilTheScheduleIsFixed() {
    val day: LocalDate = completeForm.range.startDate!!
    composeTestRule.enterCreateTaskTitle("Run power to stage")
    composeTestRule.pickDays(CreateTaskScreenTestTags.DATES_FIELD, day)
    composeTestRule.pickCreateTaskTime(
        CreateTaskScreenTestTags.START_TIME_FIELD,
        PICKER_DEFAULT_TIME,
    )
    composeTestRule.pickCreateTaskTime(CreateTaskScreenTestTags.END_TIME_FIELD, PICKER_DEFAULT_TIME)
    composeTestRule.checkEndDateErrorIsDisplayed(FieldError.END_BEFORE_START)
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON).assertIsNotEnabled()

    composeTestRule.pickDays(CreateTaskScreenTestTags.DATES_FIELD, day, day.plusDays(1))

    composeTestRule.checkNoFieldErrorIsDisplayed()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON).assertIsEnabled()
  }

  /** Breaks if the create screen lets the user pick a day that is over. */
  @Test
  fun aPastDayCannotBePickedOnTheCreateScreen() {
    // The screen has no `today` parameter, so yesterday is taken from the real clock.
    composeTestRule.pickDays(CreateTaskScreenTestTags.DATES_FIELD, LocalDate.now().minusDays(1))

    assertNull(viewModel.uiState.value.range.startDate)
  }

  /**
   * Breaks if the people needed do not start at one with the minus disabled and the plus enabled.
   */
  @Test
  fun thePeopleNeededStepperStartsAtOneWithTheMinusDisabled() {
    composeTestRule.checkCreateTaskMaxAssignIs(1)
    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.MAX_ASSIGN_DECREASE_BUTTON)
        .assertIsNotEnabled()
    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.MAX_ASSIGN_INCREASE_BUTTON)
        .assertIsEnabled()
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
    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.MAX_ASSIGN_INCREASE_BUTTON)
        .assertIsNotEnabled()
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
      composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON).assertIsNotEnabled()
    }

    composeTestRule.enterCreateTaskMaxAssign("4")

    composeTestRule.checkCreateTaskMaxAssignIs(4)
    composeTestRule.checkNoFieldErrorIsDisplayed()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON).assertIsEnabled()
  }

  /** Breaks if plus on an emptied people needed does not give one person and clear the error. */
  @Test
  fun thePlusOnAnEmptiedPeopleNeededGivesOnePerson() {
    composeTestRule.enterCreateTaskTitle("Run power to stage")
    composeTestRule.enterCreateTaskMaxAssign("")

    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.MAX_ASSIGN_INCREASE_BUTTON)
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
    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.MAX_ASSIGN_DECREASE_BUTTON)
        .assertIsEnabled()

    composeTestRule.decreaseCreateTaskMaxAssign()
    composeTestRule.checkCreateTaskMaxAssignIs(2)
    composeTestRule.decreaseCreateTaskMaxAssign()
    composeTestRule.checkCreateTaskMaxAssignIs(1)

    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.MAX_ASSIGN_DECREASE_BUTTON)
        .assertIsNotEnabled()
    composeTestRule.checkNoFieldErrorIsDisplayed() // The stepper can never be invalid.
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON).assertIsEnabled()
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
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON).assertIsNotEnabled()

    composeTestRule.enterCreateTaskEstimatedTime("") // Optional: empty is fine.

    composeTestRule.checkNoFieldErrorIsDisplayed()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON).assertIsEnabled()
  }

  /** Breaks if an estimated time above the maximum shows no error of its own or allows Create. */
  @Test
  fun anEstimatedTimeAboveTheMaximumShowsAnErrorUntilItIsShortened() {
    composeTestRule.enterCreateTaskTitle("Run power to stage")
    composeTestRule.enterCreateTaskEstimatedTime((MAX_ESTIMATED_MINUTES + 1).toString())
    composeTestRule.checkEstimatedTimeErrorIsDisplayed(FieldError.TOO_LONG_ESTIMATED_TIME)
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON).assertIsNotEnabled()

    composeTestRule.enterCreateTaskEstimatedTime(MAX_ESTIMATED_MINUTES.toString())

    composeTestRule.checkNoFieldErrorIsDisplayed()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON).assertIsEnabled()
  }

  /** Breaks if a minus sign typed in the estimated time is kept. */
  @Test
  fun aMinusSignTypedInTheEstimatedTimeIsNotKept() {
    composeTestRule.enterCreateTaskEstimatedTime("-")
    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.ESTIMATED_TIME_FIELD)
        .assert(!hasText("-", substring = true))

    composeTestRule.enterCreateTaskEstimatedTime("-30")
    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.ESTIMATED_TIME_FIELD)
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
        .onNodeWithTag(CreateTaskScreenTestTags.SAVE_ERROR)
        .assertIsDisplayed()
        .assertTextEquals(message)
    assertTrue(savedTasks().isEmpty())
    assertEquals(0, createdCount)

    addTaskFails = false
    composeTestRule.clickOnCreate(waitForRedirection = true)

    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.SAVE_ERROR).assertDoesNotExist()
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
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.TITLE_FIELD).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.DESCRIPTION_FIELD).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.BACK_BUTTON).performClick()
    Espresso.pressBack()
    composeTestRule.waitForIdle()

    assertEquals(0, backCount)
    assertTrue(viewModel.uiState.value.isSaving)

    addTaskGate?.complete(Unit)
    composeTestRule.waitUntil(UI_WAIT_TIMEOUT) { createdCount == 1 }
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.TITLE_FIELD).assertIsEnabled()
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
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.DISCARD_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.create_task_discard_title)).assertIsDisplayed()
    assertEquals(0, backCount)

    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.KEEP_EDITING_BUTTON).performClick()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.DISCARD_DIALOG).assertDoesNotExist()
    assertEquals(0, backCount)
  }

  /** Breaks if system back on an untouched form asks before leaving. */
  @Test
  fun systemBackFromAnUntouchedFormLeavesWithoutAsking() {
    Espresso.pressBack()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.DISCARD_DIALOG).assertDoesNotExist()
    assertEquals(1, backCount)
  }

  /** Breaks if system back on an edited form leaves without asking. */
  @Test
  fun systemBackFromAnEditedFormAsksBeforeLeaving() {
    composeTestRule.enterCreateTaskDetails(completeForm)

    Espresso.pressBack()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.DISCARD_DIALOG).assertIsDisplayed()
    assertEquals(0, backCount)
  }

  /** Breaks if system back on the open discard dialog leaves instead of closing it. */
  @Test
  fun systemBackDismissesTheOpenDiscardDialogAndStaysOnTheForm() {
    composeTestRule.enterCreateTaskDetails(completeForm)
    Espresso.pressBack()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.DISCARD_DIALOG).assertIsDisplayed()

    Espresso.pressBack() // Closes the dialog, like "Keep editing".
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.DISCARD_DIALOG).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.TITLE).assertIsDisplayed()
    assertEquals(0, backCount)
  }

  /** Breaks if going back once the task is created asks before leaving. */
  @Test
  fun goingBackOnceTheTaskIsCreatedLeavesWithoutAsking() {
    composeTestRule.enterCreateTaskDetails(completeForm)
    composeTestRule.clickOnCreate(waitForRedirection = true)

    composeTestRule.clickOnBack()

    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.DISCARD_DIALOG).assertDoesNotExist()
    assertEquals(1, backCount)
  }

  /** Breaks if discarding an edited form saves the task or stays on the screen. */
  @Test
  fun discardingAnEditedFormLeavesTheScreenWithoutSaving() {
    composeTestRule.enterCreateTaskDetails(completeForm)
    composeTestRule.clickOnBack()
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.DISCARD_BUTTON).performClick()
    assertEquals(1, backCount)
    assertEquals(0, createdCount)
    assertTrue(savedTasks().isEmpty())
  }
}
