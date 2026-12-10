// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.ui.task.details

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.audio.PlayerState
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Priority
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.datetime.formatDate
import com.android.festivar.ui.components.datetime.formatTime
import com.android.festivar.ui.components.people.PeopleCardTestTags
import com.android.festivar.ui.components.people.UserListTestTags
import com.android.festivar.ui.components.states.RefreshableListTestTags
import com.android.festivar.ui.textFitsOnOneLine
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.voicenote.VoiceNoteCallbacks
import com.android.festivar.ui.voicenote.VoiceNoteRecordTestTags
import com.android.festivar.ui.voicenote.VoiceNoteTestTags
import com.android.festivar.ui.voicenote.VoiceNoteUiState
import com.android.festivar.ui.voicenote.previewNote
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The stateless details screen: what it renders for a given state, with no ViewModel. */
@RunWith(AndroidJUnit4::class)
class TaskDetailsContentTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val sami = User("u1", "Sami", "Kabbaj")
  private val yasser = User("u2", "Yasser", "Ameur")

  /** Free for the second place, and held by [sami], so it is "yours" for him. */
  private val task =
      Task(
          "t1",
          "e1",
          "Run power to stage",
          description = "Use the blue crate.",
          startTime = ZonedDateTime.of(2026, 10, 17, 9, 30, 0, 0, ZoneId.of("Europe/Zurich")),
          endTime = ZonedDateTime.of(2026, 10, 17, 9, 50, 0, 0, ZoneId.of("Europe/Zurich")),
          location = Location("Stage, north corner", GeoPosition(46.5191, 6.5668)),
          maxAssign = 2,
          assignees = listOf(sami),
          ownerId = "owner-1",
      )

  /** What a staff member may do: take tasks and mark the ones they hold done. */
  private val volunteer = TaskDetailsPermissions(takePermission = true, markDonePermission = true)

  /** What a role that may edit the task may do on it. */
  private val editor =
      volunteer.copy(
          editPermission = true,
          deletePermission = true,
          manageVoiceNotePermission = true,
      )

  /** The state seen by [sami]; the status is derived from [task] as the ViewModel does. */
  private fun state(
      task: Task? = this.task,
      isLoading: Boolean = false,
      isUpdating: Boolean = false,
      errorMsg: Int? = null,
      hasLoadError: Boolean = false,
      ownerName: String = "",
      permissions: TaskDetailsPermissions = volunteer,
  ) =
      TaskDetailsUiState(
          sami.uid,
          task,
          isLoading,
          isUpdating,
          errorMsg,
          ownerName,
          permissions = permissions,
          hasLoadError = hasLoadError,
      )

  /** Draws [content] with the strings of [locale], or of the device when it is null. */
  @Composable
  private fun InLocale(locale: Locale?, content: @Composable () -> Unit) {
    if (locale == null) return content()
    val context = LocalContext.current
    val configuration = Configuration(LocalConfiguration.current).apply { setLocale(locale) }
    CompositionLocalProvider(
        LocalContext provides context.createConfigurationContext(configuration),
        LocalConfiguration provides configuration,
        content = content,
    )
  }

  private fun show(
      state: TaskDetailsUiState,
      onTake: () -> Unit = {},
      onGiveBack: () -> Unit = {},
      onMarkDone: () -> Unit = {},
      onConfirmMarkDone: () -> Unit = onMarkDone,
      onDismissMarkDone: () -> Unit = {},
      onRefresh: () -> Unit = {},
      onDismissError: () -> Unit = {},
      onBack: () -> Unit = {},
      onEdit: (String) -> Unit = {},
      onDeleteTask: () -> Unit = {},
      voiceNote: VoiceNoteUiState = VoiceNoteUiState(),
      voiceNoteCallbacks: VoiceNoteCallbacks = VoiceNoteCallbacks.NoOp,
      width: Dp? = null,
      locale: Locale? = null,
  ) = composeTestRule.setContent {
    InLocale(locale) {
      AppTheme {
        Box(if (width != null) Modifier.width(width) else Modifier) {
          TaskDetailsContent(
              state,
              onBack = onBack,
              onTake = onTake,
              onGiveBack = onGiveBack,
              onMarkDone = onMarkDone,
              onConfirmMarkDone = onConfirmMarkDone,
              onDismissMarkDone = onDismissMarkDone,
              onRefresh = onRefresh,
              onDismissError = onDismissError,
              onEdit = onEdit,
              onDeleteTask = onDeleteTask,
              voiceNote = voiceNote,
              voiceNoteCallbacks = voiceNoteCallbacks,
          )
        }
      }
    }
  }

  /** Breaks if the screen loses the task's title, badge, time, place or description. */
  @Test
  fun showsTheTask() {
    show(state())
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TITLE).assertTextContains(task.title)
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.STATUS_BADGE)
        .onChild()
        .assertTextContains("Yours")
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.WHEN)
        .assertTextContains("Sat 17 Oct, 09:30 to 09:50")
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.PLACE)
        .assertTextContains("Location: Stage, north corner")
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DESCRIPTION).assertIsDisplayed()
  }

  /** Breaks if a task with a priority does not show it next to its status, in the forms' words. */
  @Test
  fun taskWithAPriorityShowsItsPriorityBadge() {
    show(state(task.copy(priority = Priority.URGENT)))
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.PRIORITY_BADGE)
        .onChild()
        .assertTextContains("Urgent")
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.STATUS_BADGE)
        .onChild()
        .assertTextContains("Yours")
  }

  /** Breaks if a task without a priority shows a priority badge. */
  @Test
  fun taskWithoutAPriorityShowsNoPriorityBadge() {
    show(state(task.copy(priority = Priority.NONE)))
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.PRIORITY_BADGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.STATUS_BADGE).assertIsDisplayed()
  }

  /** Breaks if a completed task does not show the Done badge. */
  @Test
  fun doneTaskShowsTheDoneBadge() {
    show(state(task.complete()))
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.STATUS_BADGE)
        .onChild()
        .assertTextContains("Done")
  }

  /** Breaks if an open task does not offer Take, or offers Mark done. */
  @Test
  fun openTaskOffersTake() {
    var taken = 0
    show(state(task.removeAssignee(sami.uid)), onTake = { taken++ })
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).performClick()
    assertEquals(1, taken)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertDoesNotExist()
  }

  /**
   * Breaks if the user's task does not offer a confirmed give back and Mark done, or offers Take.
   */
  @Test
  fun yourTaskOffersGiveBackAndMarkDone() {
    var givenBack = 0
    var requestedMarkDone = 0
    var done = 0
    show(
        state(),
        onGiveBack = { givenBack++ },
        onMarkDone = { requestedMarkDone++ },
        onConfirmMarkDone = { done++ },
    )
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_CONFIRM_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).performClick()
    assertEquals(1, givenBack)
    assertEquals(1, requestedMarkDone)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).assertDoesNotExist()
  }

  /** Breaks if state requesting mark done confirmation does not show the dialog. */
  @Test
  fun markDoneConfirmationDialogIsDisplayedWhenRequested() {
    show(state().copy(showMarkDoneConfirmation = true))
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_DIALOG).assertIsDisplayed()
  }

  /** Breaks if confirming mark done does not call onConfirmMarkDone. */
  @Test
  fun confirmingMarkDoneCallsOnConfirmMarkDone() {
    var confirmed = 0
    show(state().copy(showMarkDoneConfirmation = true), onConfirmMarkDone = { confirmed++ })
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_CONFIRM_BUTTON).performClick()
    assertEquals(1, confirmed)
  }

  /** Breaks if dismissing mark done does not call onDismissMarkDone. */
  @Test
  fun leavingItUndoneCallsOnDismissMarkDone() {
    var dismissed = 0
    show(state().copy(showMarkDoneConfirmation = true), onDismissMarkDone = { dismissed++ })
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_DISMISS_BUTTON).performClick()
    assertEquals(1, dismissed)
  }

  /** Breaks if the mark done dialog does not say which task is marked done. */
  @Test
  fun theMarkDoneDialogNamesTheTask() {
    show(state().copy(showMarkDoneConfirmation = true))
    composeTestRule
        .onNode(
            hasTestTag(TaskDetailsScreenTestTags.MARK_DONE_DIALOG)
                .and(hasAnyDescendant(hasText(task.title, substring = true))),
            useUnmergedTree = true,
        )
        .assertExists()
  }

  /** Breaks if tapping Give it back changes the task before the user has confirmed. */
  @Test
  fun giveBackOpensTheConfirmationWithoutGivingBack() {
    var givenBack = 0
    show(state(), onGiveBack = { givenBack++ })
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_DIALOG).assertIsDisplayed()
    assertEquals(0, givenBack)
  }

  /** Breaks if confirming does not give the task back exactly once, or leaves the dialog open. */
  @Test
  fun confirmingGivesTheTaskBackAndClosesTheDialog() {
    var givenBack = 0
    show(state(), onGiveBack = { givenBack++ })
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_CONFIRM_BUTTON).performClick()
    assertEquals(1, givenBack)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_DIALOG).assertDoesNotExist()
  }

  /** Breaks if the dialog flag goes back to remember, so recreating the screen drops the dialog. */
  @Test
  fun confirmationSurvivesRecreation() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent { TaskDetailsContent(state(), {}, {}, {}, {}, {}, {}) }
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).performClick()
    restorationTester.emulateSavedInstanceStateRestore()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_DIALOG).assertIsDisplayed()
  }

  /** Breaks if Keep it gives the task back anyway, or leaves the dialog open. */
  @Test
  fun keepingItClosesTheDialogAndChangesNothing() {
    var givenBack = 0
    show(state(), onGiveBack = { givenBack++ })
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_KEEP_BUTTON).performClick()
    assertEquals(0, givenBack)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_DIALOG).assertDoesNotExist()
  }

  /** Breaks if the dialog does not say which task is given back. */
  @Test
  fun theDialogNamesTheTask() {
    show(state())
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).performClick()
    composeTestRule
        .onNode(
            hasTestTag(TaskDetailsScreenTestTags.GIVE_BACK_DIALOG)
                .and(hasAnyDescendant(hasText(task.title, substring = true))),
            useUnmergedTree = true,
        )
        .assertExists()
  }

  /** Breaks if the actions can be tapped while a save is running. */
  @Test
  fun actionsAreDisabledWhileSaving() {
    show(state(isUpdating = true))
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertIsNotEnabled()
  }

  /** Breaks if a task filled by others offers an action. */
  @Test
  fun takenTaskHasNoActions() =
      assertNoActions(
          Task("t2", "e1", "Full", maxAssign = 1, assignees = listOf(yasser), ownerId = "owner-1")
      )

  private fun callbacks(
      onTogglePlay: () -> Unit = VoiceNoteCallbacks.NoOp.onTogglePlay,
      onDelete: () -> Unit = VoiceNoteCallbacks.NoOp.onDelete,
      onRecordStart: () -> Unit = VoiceNoteCallbacks.NoOp.onRecordStart,
      onRecordRelease: () -> Unit = VoiceNoteCallbacks.NoOp.onRecordRelease,
  ) =
      VoiceNoteCallbacks(
          onTogglePlay = onTogglePlay,
          onDelete = onDelete,
          onConfirmDelete = VoiceNoteCallbacks.NoOp.onConfirmDelete,
          onDismissDelete = VoiceNoteCallbacks.NoOp.onDismissDelete,
          onRecordStart = onRecordStart,
          onRecordRelease = onRecordRelease,
          onConfirmSend = VoiceNoteCallbacks.NoOp.onConfirmSend,
          onCancelSend = VoiceNoteCallbacks.NoOp.onCancelSend,
          onDismissRecordingFailed = VoiceNoteCallbacks.NoOp.onDismissRecordingFailed,
          onRetry = VoiceNoteCallbacks.NoOp.onRetry,
          onOpenSettings = VoiceNoteCallbacks.NoOp.onOpenSettings,
      )

  /** Breaks if a completed task offers an action. */
  @Test fun doneTaskHasNoActions() = assertNoActions(task.complete())

  private fun assertNoActions(task: Task) {
    show(state(task))
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertDoesNotExist()
  }

  /** Breaks if the load does not show the spinner, or shows a task. */
  @Test
  fun loadingShowsASpinnerAndNoTask() {
    show(state(task = null, isLoading = true))
    composeTestRule.onNodeWithTag(RefreshableListTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TITLE).assertDoesNotExist()
  }

  /** Breaks if a load error does not show its message with a Retry calling onRetry. */
  @Test
  fun loadErrorOffersRetry() {
    var retries = 0
    show(
        state(task = null, hasLoadError = true),
        onRefresh = { retries++ },
    )
    composeTestRule.onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()
    assertEquals(1, retries)
  }

  /** Breaks if a save error's action does not call onDismissError. */
  @Test
  fun saveErrorOffersDismiss() {
    var dismissed = 0
    show(state(errorMsg = R.string.task_details_save_failed), onDismissError = { dismissed++ })
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.ERROR_ACTION).performClick()
    assertEquals(1, dismissed)
  }

  /** Asserts that the two action buttons show [giveBack] and [markDone] whole, at 320dp wide. */
  private fun assertActionLabelsFit(locale: Locale, giveBack: String, markDone: String) {
    show(state(), width = 320.dp, locale = locale)
    listOf(
            TaskDetailsScreenTestTags.GIVE_BACK_BUTTON to giveBack,
            TaskDetailsScreenTestTags.MARK_DONE_BUTTON to markDone,
        )
        .forEach { (tag, label) ->
          val text = hasText(label) and hasAnyAncestor(hasTestTag(tag))
          assertTrue(
              label,
              composeTestRule.onNode(text, useUnmergedTree = true).textFitsOnOneLine(),
          )
        }
  }

  /**
   * Breaks if the label of Give it back or of Mark done wraps or is cut on a narrow phone: the
   * button has one line of height, so a second line cannot be read.
   */
  @Test
  fun actionLabelsFitOnOneLine_onANarrowPhone() =
      assertActionLabelsFit(Locale.ENGLISH, "Give it back", "Mark done")

  /**
   * Breaks if the French labels of the two action buttons, the longer ones, wrap or are cut on a
   * narrow phone.
   */
  @Test
  fun frenchActionLabelsFitOnOneLine_onANarrowPhone() =
      assertActionLabelsFit(Locale.FRENCH, "Rendre la tâche", "Terminée")

  /** Breaks if the back button does not call onBack once. */
  @Test
  fun backIsForwarded() {
    var backs = 0
    show(state(), onBack = { backs++ })
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.BACK_BUTTON).performClick()
    assertEquals(1, backs)
  }

  private val tookItAt = ZonedDateTime.of(2026, 10, 17, 9, 12, 0, 0, ZoneId.of("Europe/Zurich"))

  private val tookItLater = tookItAt.plusMinutes(28)

  /** [sami] took the task at [tookItAt], [yasser] at [tookItLater]. */
  private val sharedTask =
      task
          .copy(assignees = emptyList(), takenAt = emptyMap())
          .addAssignee(sami, tookItAt)
          .addAssignee(yasser, tookItLater)

  private fun tookItLine(at: ZonedDateTime) =
      "Took it ${formatDate(at.toLocalDate())}, ${formatTime(at.toLocalTime())}"

  private fun rowWithText(user: User, text: String) =
      composeTestRule.onNode(
          hasTestTag(UserListTestTags.row(user.uid)).and(hasAnyDescendant(hasText(text))),
          useUnmergedTree = true,
      )

  private fun openThePeopleSheet(task: Task) {
    show(state(task))
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.ON_THIS_TASK_SECTION).performClick()
    composeTestRule.waitForIdle()
  }

  private fun row(user: User) =
      composeTestRule.onNodeWithTag(UserListTestTags.row(user.uid), useUnmergedTree = true)

  /** Breaks if the section shows for a task nobody took. */
  @Test
  fun noAssigneesShowsNoOnThisTaskSection() {
    show(state(task.removeAssignee(sami.uid)))
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.ON_THIS_TASK_SECTION)
        .assertDoesNotExist()
  }

  /** Breaks if one person is counted as "1 people". */
  @Test
  fun onePersonShowsTheSingularCount() {
    show(state())
    composeTestRule
        .onNode(
            hasTestTag(PeopleCardTestTags.COUNT).and(hasText("1 person")),
            useUnmergedTree = true,
        )
        .performScrollTo()
        .assertIsDisplayed()
  }

  /** Breaks if the count does not follow the number of assignees. */
  @Test
  fun twoPeopleShowThePluralCount() {
    show(state(sharedTask))
    composeTestRule
        .onNode(
            hasTestTag(PeopleCardTestTags.COUNT).and(hasText("2 people")),
            useUnmergedTree = true,
        )
        .performScrollTo()
        .assertIsDisplayed()
  }

  /** Breaks if more than two people hide the third behind a "+N" that does not count them. */
  @Test
  fun moreThanTwoPeopleShowThePlusCount() {
    val third = User("u3", "Marie", "Dupont")
    show(state(sharedTask.copy(maxAssign = 3).addAssignee(third, tookItAt)))
    composeTestRule.onNodeWithText("+1").assertIsDisplayed()
  }

  /** Breaks if the tap does not open the sheet, or the sheet leaves someone out. */
  @Test
  fun tappingTheSectionOpensTheSheetWithEveryAssignee() {
    openThePeopleSheet(sharedTask)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.ON_THIS_TASK_SHEET).assertExists()
    row(sami).assertIsDisplayed()
    row(yasser).assertIsDisplayed()
  }

  /** Breaks if the sheet flag goes back to remember, so recreating the screen closes the sheet. */
  @Test
  fun thePeopleSheetSurvivesRecreation() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent { TaskDetailsContent(state(sharedTask), {}, {}, {}, {}, {}, {}) }
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.ON_THIS_TASK_SECTION).performClick()
    composeTestRule.waitForIdle()
    restorationTester.emulateSavedInstanceStateRestore()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.ON_THIS_TASK_SHEET).assertExists()
  }

  /** Breaks if the time shown is not the one stored for that person, or loses its zone. */
  @Test
  fun theSheetShowsWhenEachPersonTookTheTask() {
    openThePeopleSheet(sharedTask)
    rowWithText(sami, tookItLine(tookItAt)).assertExists()
    rowWithText(yasser, tookItLine(tookItLater)).assertExists()
  }

  /** Breaks if an older assignee, stored without a time, gets an invented one. */
  @Test
  fun aPersonWithoutATimeHasNoTookItLine() {
    openThePeopleSheet(sharedTask.copy(takenAt = mapOf(sami.uid to tookItAt)))
    composeTestRule
        .onNode(
            hasTestTag(UserListTestTags.row(yasser.uid))
                .and(hasAnyDescendant(hasText("Took it", substring = true))),
            useUnmergedTree = true,
        )
        .assertDoesNotExist()
    composeTestRule
        .onNode(
            hasTestTag(UserListTestTags.row(sami.uid))
                .and(hasAnyDescendant(hasText("Took it", substring = true))),
            useUnmergedTree = true,
        )
        .assertExists()
  }

  /** Breaks if a finished task still tags its people as only taken. */
  @Test
  fun aDoneTaskTagsPeopleDone() {
    openThePeopleSheet(sharedTask.complete())
    rowWithText(sami, "Done").assertExists()
    rowWithText(yasser, "Done").assertExists()
  }

  /** Breaks if a task in progress tags its people as done. */
  @Test
  fun aTakenTaskTagsPeopleTaken() {
    openThePeopleSheet(sharedTask)
    rowWithText(sami, "Taken").assertExists()
    rowWithText(yasser, "Taken").assertExists()
  }

  /** Breaks if the sheet lets anyone remove a person: its rows must do nothing when tapped. */
  @Test
  fun nobodyCanRemoveAPerson() {
    openThePeopleSheet(sharedTask)
    row(sami).assertHasNoClickAction()
    row(yasser).assertHasNoClickAction()
    composeTestRule.onAllNodesWithText("Remove", useUnmergedTree = true).assertCountEquals(0)
  }

  /**
   * Breaks if the menu of a user who may edit and delete the task does not edit it, or confirming
   * the deletion does not delete it and close the dialog.
   */
  @Test
  fun ownerMenuEditsTaskAndCanConfirmDeletion() {
    val edited = mutableListOf<String>()
    var deletes = 0
    show(
        state(permissions = editor),
        onEdit = { edited += it },
        onDeleteTask = { deletes++ },
    )

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.EDIT_MENU_ITEM).performClick()
    assertEquals(listOf(task.taskId), edited)

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_MENU_ITEM).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_CONFIRM_BUTTON).performClick()

    assertEquals(1, deletes)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_DIALOG).assertDoesNotExist()
  }

  /** Breaks if dismissing the deletion dialog deletes the task or keeps the dialog open. */
  @Test
  fun deleteConfirmationCanBeDismissed() {
    var deletes = 0
    show(state(permissions = editor), onDeleteTask = { deletes++ })

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_MENU_ITEM).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_DISMISS_BUTTON).performClick()

    assertEquals(0, deletes)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_DIALOG).assertDoesNotExist()
  }

  /** Breaks if a user whose role may not edit the task is offered the edit menu. */
  @Test
  fun noMenuWithoutTheEditPermission() {
    show(state(task.copy(ownerId = sami.uid)))

    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
        .assertDoesNotExist()
  }

  /** Breaks if the menu offers to delete the task to a user whose role may not delete it. */
  @Test
  fun menuWithoutTheDeletePermissionOffersOnlyTheEdit() {
    show(state(permissions = editor.copy(deletePermission = false)))

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.EDIT_MENU_ITEM).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_MENU_ITEM).assertDoesNotExist()
  }

  /** Breaks if an open task offers "Take" to a user whose role may not take tasks. */
  @Test
  fun openTaskOffersNoTakeWithoutTheTakePermission() {
    show(state(task.copy(assignees = emptyList()), permissions = TaskDetailsPermissions()))

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.FIXED_BOTTOM_BAR).assertDoesNotExist()
  }

  /** Breaks if "Mark done" can be tapped by a user whose role may not mark tasks done. */
  @Test
  fun yourTaskDisablesMarkDoneWithoutTheMarkDonePermission() {
    show(state(permissions = volunteer.copy(markDonePermission = false)))

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).assertIsEnabled()
  }

  // Voice note

  /** Breaks if the owner of a task without a note gets no empty state or no record bar. */
  @Test
  fun ownerWithoutANoteSeesTheEmptyStateAndTheRecordBar() {
    show(state(), voiceNote = VoiceNoteUiState(canManage = true))
    composeTestRule
        .onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_EMPTY)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.VOICE_NOTE_RECORD).assertIsDisplayed()
  }

  /** Breaks if the voice note is drawn below the "On this task" card. */
  @Test
  fun voiceNoteSitsAboveThePeopleCard() {
    show(state(), voiceNote = VoiceNoteUiState(canManage = true))
    val voiceNote =
        composeTestRule.onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_EMPTY).getUnclippedBoundsInRoot()
    val people =
        composeTestRule
            .onNodeWithTag(TaskDetailsScreenTestTags.ON_THIS_TASK_SECTION)
            .getUnclippedBoundsInRoot()
    assertTrue(voiceNote.bottom <= people.top)
  }

  /**
   * Breaks if the task screen does not forward the record gestures to the voice-note controller.
   */
  @Test
  fun recordingControlsForwardTheirCallbacks() {
    var started = 0
    var released = 0
    val voiceNoteCallbacks =
        callbacks(onRecordStart = { started++ }, onRecordRelease = { released++ })
    show(
        state(),
        voiceNote = VoiceNoteUiState(canManage = true),
        voiceNoteCallbacks = voiceNoteCallbacks,
    )

    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.VOICE_NOTE_RECORD).performTouchInput {
      down(center)
      up()
    }

    assertEquals(1, started)
    assertEquals(1, released)
  }

  /** Breaks if tapping the task note's player does not invoke its playback callback. */
  @Test
  fun playbackControlForwardsItsCallback() {
    var toggled = 0
    val voiceNoteCallbacks = callbacks(onTogglePlay = { toggled++ })
    show(
        state(ownerName = "Marie Dupont"),
        voiceNote = VoiceNoteUiState(note = previewNote),
        voiceNoteCallbacks = voiceNoteCallbacks,
    )

    composeTestRule.onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_PLAY).performClick()

    assertEquals(1, toggled)
  }

  /** Breaks if the trash of the note does not invoke the task screen delete callback. */
  @Test
  fun deletingControlForwardsItsCallback() {
    var deleted = 0
    val voiceNoteCallbacks = callbacks(onDelete = { deleted++ })
    show(
        state(),
        voiceNote = VoiceNoteUiState(note = previewNote, canManage = true),
        voiceNoteCallbacks = voiceNoteCallbacks,
    )

    composeTestRule.onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_DELETE).performClick()

    assertEquals(1, deleted)
  }

  /** Breaks if the record bar replaces the buttons of the task instead of sharing the bottom. */
  @Test
  fun recordBarAndTheButtonsOfTheTaskShareTheBottom() {
    show(state(), voiceNote = VoiceNoteUiState(canManage = true))
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.VOICE_NOTE_RECORD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertIsDisplayed()
  }

  /** Breaks if an owner's record bar disappears when a completed task has no task actions. */
  @Test
  fun recordBarIsShownWithoutTaskActions() {
    show(state(task.complete()), voiceNote = VoiceNoteUiState(canManage = true))
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.VOICE_NOTE_RECORD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertDoesNotExist()
  }

  /** Breaks if a volunteer is not shown the note and who recorded it, or gets a record bar. */
  @Test
  fun volunteerSeesTheNoteAndWhoRecordedIt() {
    show(state(ownerName = "Marie Dupont"), voiceNote = VoiceNoteUiState(note = previewNote))
    composeTestRule
        .onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_AUTHOR)
        .assertTextContains("Marie Dupont", substring = true)
    composeTestRule.onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_PLAY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.VOICE_NOTE_RECORD).assertDoesNotExist()
  }

  /** Breaks if a failed playback shows no notice next to the buttons of the task. */
  @Test
  fun failedPlaybackShowsItsNoticeNextToTheButtonsOfTheTask() {
    val failed =
        VoiceNoteUiState(note = previewNote, player = PlayerState.Failed(previewNote.audioUrl))
    show(state(), voiceNote = failed)
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.PLAYBACK_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertIsDisplayed()
  }

  /** Breaks if a failed playback shows no notice once the task has no buttons. */
  @Test
  fun failedPlaybackShowsItsNoticeWithoutTaskActions() {
    val failed =
        VoiceNoteUiState(note = previewNote, player = PlayerState.Failed(previewNote.audioUrl))
    show(state(task.complete()), voiceNote = failed)
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.PLAYBACK_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertDoesNotExist()
  }

  /** Breaks if a task with nothing to do and no voice note to record still draws a bottom bar. */
  @Test
  fun nothingIsFixedAtTheBottomWhenThereIsNothingToShowThere() {
    show(state(task.complete()), voiceNote = VoiceNoteUiState(note = previewNote))
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.RECORD_BAR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.PLAYBACK_ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.FIXED_BOTTOM_BAR).assertDoesNotExist()
  }
}
