// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/**
 * The back handling shared by the forms, around a stub form whose back button calls `requestBack`,
 * with test-only texts and tags so that a dialog falling back to other ones fails.
 */
class FormBackHandlingTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val backButton = "testBack"
  private val tags =
      DiscardDialogTags(
          dialog = "testDiscardDialog",
          discardButton = "testDiscard",
          keepEditingButton = "testKeepEditing",
      )

  // Plain values, not Compose state: the back handling must read them when back is pressed.
  private var saving = false
  private var needsConfirmation = false
  private var backCount = 0

  private fun string(@StringRes id: Int) = composeTestRule.activity.getString(id)

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  private fun setHandling(withDialog: Boolean = true, withOwnMessage: Boolean = true) {
    val discard =
        if (withOwnMessage) {
          FormDiscard(
              needsConfirmation = { needsConfirmation },
              title = R.string.edit_task_discard_title,
              tags = tags,
              message = R.string.edit_task_error_save_failed,
          )
        } else {
          FormDiscard(
              needsConfirmation = { needsConfirmation },
              title = R.string.edit_task_discard_title,
              tags = tags,
          )
        }
    composeTestRule.setContent {
      AppTheme {
        FormBackHandling(
            isSaving = { saving },
            onBack = { backCount++ },
            discard = discard.takeIf { withDialog },
        ) { requestBack ->
          Text("Back", Modifier.testTag(backButton).clickable(onClick = requestBack))
        }
      }
    }
  }

  private fun pressSystemBack() {
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
  }

  /** Breaks if either back asks, or does not leave, when there is nothing to lose. */
  @Test
  fun withNothingToLoseBothBacksLeaveAtOnce() {
    setHandling()

    node(backButton).performClick()
    pressSystemBack()

    assertEquals(2, backCount)
    node(tags.dialog).assertDoesNotExist()
  }

  /**
   * Breaks if a back leaves an edited form without asking, if the dialog shows another title or
   * message than the given ones, if "Keep editing" leaves, or if "Discard" does not leave once.
   */
  @Test
  fun withSomethingToLoseBothBacksAskAndOnlyDiscardLeaves() {
    needsConfirmation = true
    setHandling()

    node(backButton).performClick()
    node(tags.dialog).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.edit_task_discard_title)).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.edit_task_error_save_failed)).assertIsDisplayed()
    node(tags.keepEditingButton).performClick()
    node(tags.dialog).assertDoesNotExist()
    assertEquals(0, backCount)

    pressSystemBack()
    node(tags.discardButton).performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, backCount)
    node(tags.dialog).assertDoesNotExist()
  }

  /**
   * Breaks if either back leaves or asks during a save, with or without something to lose, or if
   * the back handler is turned off so that system back closes the activity.
   */
  @Test
  fun duringASaveBothBacksDoNothing() {
    saving = true
    needsConfirmation = true
    setHandling()

    node(backButton).performClick()
    pressSystemBack()
    needsConfirmation = false
    node(backButton).performClick()
    pressSystemBack()

    assertEquals(0, backCount)
    node(tags.dialog).assertDoesNotExist()
    assertFalse(composeTestRule.activity.isFinishing)
  }

  /**
   * Breaks if a flag is read at composition: a back pressed right after a change, before the next
   * recomposition, would then act on the old value.
   */
  @Test
  fun theFlagsAreReadWhenBackIsPressed() {
    setHandling()

    needsConfirmation = true
    node(backButton).performClick()
    node(tags.dialog).assertIsDisplayed()
    node(tags.keepEditingButton).performClick()
    composeTestRule.waitForIdle()

    saving = true
    pressSystemBack()
    node(tags.dialog).assertDoesNotExist()
    assertEquals(0, backCount)

    saving = false
    needsConfirmation = false
    pressSystemBack()
    assertEquals(1, backCount)
  }

  /**
   * Breaks if a form without a discard dialog cannot leave, asks anyway, or can leave during a
   * save.
   */
  @Test
  fun withoutADialogBackLeavesAtOnceExceptDuringASave() {
    needsConfirmation = true
    saving = true
    setHandling(withDialog = false)

    node(backButton).performClick()
    pressSystemBack()
    assertEquals(0, backCount)

    saving = false
    node(backButton).performClick()
    pressSystemBack()
    assertEquals(2, backCount)
    node(tags.dialog).assertDoesNotExist()
  }

  /** Breaks if a dialog given no message of its own does not say that what was typed is lost. */
  @Test
  fun aDialogWithoutAMessageSaysWhatWasTypedIsLost() {
    needsConfirmation = true
    setHandling(withOwnMessage = false)

    node(backButton).performClick()

    composeTestRule.onNodeWithText(string(R.string.discard_message)).assertIsDisplayed()
  }
}
