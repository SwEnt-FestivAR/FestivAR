// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The back handling shared by the forms, drawn with a stub form and a stub discard dialog. */
class FormBackHandlingTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val backButton = "backButton"
  private val dialog = "discardDialog"
  private val confirm = "confirmDiscard"
  private val dismiss = "keepEditing"

  private var saving by mutableStateOf(false)
  private var needsConfirmation by mutableStateOf(false)
  private var backCount = 0

  private fun setHandling() {
    composeTestRule.setContent {
      AppTheme {
        FormBackHandling(
            isSaving = { saving },
            needsConfirmation = { needsConfirmation },
            onBack = { backCount++ },
            discardDialog = { onConfirm, onDismiss ->
              Text("Discard?", Modifier.testTag(dialog))
              Text("Yes", Modifier.testTag(confirm).clickable(onClick = onConfirm))
              Text("No", Modifier.testTag(dismiss).clickable(onClick = onDismiss))
            },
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

    composeTestRule.onNodeWithTag(backButton).performClick()
    pressSystemBack()

    assertEquals(2, backCount)
    composeTestRule.onNodeWithTag(dialog).assertDoesNotExist()
  }

  /**
   * Breaks if a back leaves an edited form without asking, if "Keep editing" leaves, or if
   * "Discard" does not leave exactly once.
   */
  @Test
  fun withSomethingToLoseBackAsksAndOnlyDiscardLeaves() {
    needsConfirmation = true
    setHandling()

    composeTestRule.onNodeWithTag(backButton).performClick()
    composeTestRule.onNodeWithTag(dialog).assertIsDisplayed()
    composeTestRule.onNodeWithTag(dismiss).performClick()
    composeTestRule.onNodeWithTag(dialog).assertDoesNotExist()
    assertEquals(0, backCount)

    pressSystemBack()
    composeTestRule.onNodeWithTag(confirm).performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, backCount)
    composeTestRule.onNodeWithTag(dialog).assertDoesNotExist()
  }

  /**
   * Breaks if either back leaves or asks while a save runs, with or without something to lose, or
   * if back stays blocked once the save is over.
   */
  @Test
  fun whileSavingBackDoesNothingThenWorksAgain() {
    saving = true
    setHandling()

    composeTestRule.onNodeWithTag(backButton).performClick()
    pressSystemBack()
    needsConfirmation = true
    composeTestRule.onNodeWithTag(backButton).performClick()
    pressSystemBack()

    assertEquals(0, backCount)
    composeTestRule.onNodeWithTag(dialog).assertDoesNotExist()

    saving = false
    composeTestRule.onNodeWithTag(backButton).performClick()
    composeTestRule.onNodeWithTag(dialog).assertIsDisplayed()
  }
}
