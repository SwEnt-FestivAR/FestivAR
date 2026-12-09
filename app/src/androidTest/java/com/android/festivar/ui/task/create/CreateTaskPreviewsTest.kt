// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.create

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.ui.task.TaskFormTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Renders the previews of the Create task screen, the ones the Figma comparison and the PR
 * screenshots are made from, so that a preview that no longer compiles or crashes when drawn is
 * caught by the tests and not only in Android Studio.
 */
@RunWith(AndroidJUnit4::class)
class CreateTaskPreviewsTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun checkPeopleNeededIs(value: Int) {
    composeTestRule
        .onNodeWithTag(TaskFormTags.MAX_ASSIGN_FIELD)
        .performScrollTo()
        .assertIsDisplayed()
        .assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value.toString())
        )
  }

  /** Breaks if the empty preview does not start with one person and a disabled minus button. */
  @Test
  fun emptyPreview_showsTheDefaults() {
    composeTestRule.setContent { CreateTaskEmptyPreview() }

    composeTestRule
        .onNodeWithTag(TaskFormTags.PRIORITY_SELECTOR)
        .performScrollTo()
        .assertIsDisplayed()
    checkPeopleNeededIs(1)
    composeTestRule
        .onNodeWithTag(TaskFormTags.MAX_ASSIGN_DECREASE_BUTTON)
        .performScrollTo()
        .assertIsNotEnabled()
  }

  /** Breaks if the filled preview loses the title, the people needed or the estimated time. */
  @Test
  fun filledPreview_showsTheNewFields() {
    composeTestRule.setContent { CreateTaskFilledPreview() }

    composeTestRule.onNodeWithText("Run power to stage").assertIsDisplayed()
    checkPeopleNeededIs(3)
    composeTestRule.onNodeWithText("90").performScrollTo().assertIsDisplayed()
  }

  /** Breaks if the errors preview does not show the title and estimated time errors. */
  @Test
  fun errorsPreview_showsTheTwoErrors() {
    composeTestRule.setContent { CreateTaskErrorsPreview() }

    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_ERROR).performScrollTo().assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(TaskFormTags.ESTIMATED_TIME_ERROR)
        .performScrollTo()
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.field_error_invalid_estimated_time))
  }

  /** Breaks if the dialog preview does not show the dialog with both its buttons. */
  @Test
  fun discardDialogPreview_showsTheDialog() {
    composeTestRule.setContent { CreateTaskDiscardDialogPreview() }

    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskFormTags.KEEP_EDITING_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_BUTTON).assertIsDisplayed()
  }
}
