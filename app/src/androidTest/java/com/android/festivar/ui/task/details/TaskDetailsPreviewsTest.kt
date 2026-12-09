// Co-authored-by: Copilot App
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.details

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.components.states.RefreshableListTestTags
import com.android.festivar.ui.voicenote.VoiceNoteRecordTestTags
import com.android.festivar.ui.voicenote.VoiceNoteTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Renders the task details previews so that preview regressions are caught by instrumented tests
 * and not only in Android Studio.
 */
@RunWith(AndroidJUnit4::class)
class TaskDetailsPreviewsTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Breaks if the open preview no longer shows the task or its Take button. */
  @Test
  fun openPreview_showsTaskAndTakeAction() {
    composeTestRule.setContent { TaskDetailsOpenPreview() }

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).assertIsDisplayed()
  }

  /** Breaks if the taken preview no longer shows the task, or still offers to take it. */
  @Test
  fun takenPreview_showsTaskWithoutActions() {
    composeTestRule.setContent { TaskDetailsTakenPreview() }

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).assertDoesNotExist()
  }

  /** Breaks if the yours preview hides either action available to the assignee. */
  @Test
  fun yoursPreview_showsGiveBackAndMarkDoneActions() {
    composeTestRule.setContent { TaskDetailsYoursPreview() }

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertIsDisplayed()
  }

  /** Breaks if the done preview loses its status badge, or still offers to mark the task done. */
  @Test
  fun donePreview_showsDoneTaskWithoutActions() {
    composeTestRule.setContent { TaskDetailsDonePreview() }

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.STATUS_BADGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertDoesNotExist()
  }

  /** Breaks if the owner preview loses its empty voice-note state or record control. */
  @Test
  fun voiceNoteOwnerPreview_showsEmptyStateAndRecordBar() {
    composeTestRule.setContent { TaskDetailsVoiceNoteOwnerPreview() }

    composeTestRule
        .onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_EMPTY)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.VOICE_NOTE_RECORD).assertIsDisplayed()
  }

  /** Breaks if the volunteer preview loses playback or incorrectly shows recording controls. */
  @Test
  fun voiceNoteVolunteerPreview_showsNoteWithoutRecordBar() {
    composeTestRule.setContent { TaskDetailsVoiceNoteVolunteerPreview() }

    composeTestRule.onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_AUTHOR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_PLAY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.VOICE_NOTE_RECORD).assertDoesNotExist()
  }

  /** Breaks if the load-error preview stops offering its retry action. */
  @Test
  fun loadErrorPreview_showsRetryError() {
    composeTestRule.setContent { TaskDetailsLoadErrorPreview() }

    composeTestRule.onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).assertIsDisplayed()
  }

  /** Breaks if the save-error preview loses either the task or its dismissible error. */
  @Test
  fun saveErrorPreview_showsTaskAndDismissError() {
    composeTestRule.setContent { TaskDetailsSaveErrorPreview() }

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.ERROR_ACTION).assertIsDisplayed()
  }

  /**
   * Breaks if the task-changed preview does not show the task as Taken without Take, or shows
   * another message than the task changed one, or not with Dismiss.
   */
  @Test
  fun taskChangedPreview_showsTheLatestTaskAndDismissError() {
    composeTestRule.setContent { TaskDetailsTaskChangedPreview() }

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.STATUS_BADGE)
        .onChild()
        .assertTextContains("Taken")
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.ERROR_MESSAGE)
        .assertTextEquals("The task changed meanwhile. Here is its latest version.")
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.ERROR_ACTION)
        .assertTextContains("Dismiss")
  }
}
