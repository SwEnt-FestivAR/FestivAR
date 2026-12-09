// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The top bar, the save bar and the column that the forms share, with test-only tags. */
class FormBarsTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val tags =
      FormBarTags(
          title = "testTitle",
          backButton = "testBack",
          submitButton = "testSubmit",
          saveError = "testSaveError",
          savingIndicator = "testSaving",
      )
  private val style =
      FormSaveBarStyle(
          height = 48.dp,
          cornerRadius = 8.dp,
          horizontalPadding = 12.dp,
          verticalPadding = 12.dp,
          colors = { ButtonDefaults.buttonColors() },
      )

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  private fun setSaveBar(
      canSubmit: Boolean = true,
      isSaving: Boolean = false,
      errorMsg: Int? = null,
      tags: FormBarTags = this.tags,
      onSubmit: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      AppTheme {
        FormSaveBar(
            submit = R.string.create_task,
            canSubmit = canSubmit,
            errorMsg = errorMsg,
            tags = tags,
            style = style,
            onSubmit = onSubmit,
            isSaving = isSaving,
        )
      }
    }
  }

  /**
   * Breaks if the back button or the title lose their tags or their texts, or back does not call.
   */
  @Test
  fun topBar_showsTheTitleAndTheBackButton() {
    var backs = 0
    composeTestRule.setContent {
      AppTheme { FormTopBar(R.string.edit_task, R.string.create_task_back, tags) { backs++ } }
    }

    node(tags.title).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.edit_task))
        .assertIsDisplayed()
    node(tags.backButton).performClick()
    assertEquals(1, backs)
  }

  /** Breaks if the button does not call, or stays enabled when the form cannot be submitted. */
  @Test
  fun saveBar_buttonFollowsCanSubmit() {
    var submits = 0
    setSaveBar(onSubmit = { submits++ })

    node(tags.submitButton).assertIsEnabled().performClick()
    assertEquals(1, submits)
  }

  /** Breaks if the button can be pressed when the form cannot be submitted. */
  @Test
  fun saveBar_buttonIsDisabledWhenTheFormCannotBeSubmitted() {
    setSaveBar(canSubmit = false)

    node(tags.submitButton).assertIsNotEnabled()
  }

  /** Breaks if the error line is missing when a save failed, or shown when none did. */
  @Test
  fun saveBar_showsTheErrorOnlyWhenThereIsOne() {
    setSaveBar(errorMsg = R.string.edit_task_error_save_failed)

    node(tags.saveError).assertIsDisplayed()
  }

  /** Breaks if an error line appears without an error. */
  @Test
  fun saveBar_withoutAnErrorShowsNoErrorLine() {
    setSaveBar()

    node(tags.saveError).assertDoesNotExist()
  }

  /** Breaks if the spinner does not replace the text while saving, or the text is still read. */
  @Test
  fun saveBar_whileSavingShowsTheSpinnerInsteadOfTheText() {
    setSaveBar(isSaving = true)

    node(tags.savingIndicator!!).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.create_task))
        .assertDoesNotExist()
  }

  /** Breaks if a form that has no spinner tag loses its button text while saving. */
  @Test
  fun saveBar_withoutASpinnerTagKeepsTheTextWhileSaving() {
    setSaveBar(isSaving = true, tags = tags.copy(savingIndicator = null))

    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.create_task))
        .assertIsDisplayed()
  }

  /** Breaks if the column does not hold its content. */
  @Test
  fun formColumn_holdsItsContent() {
    composeTestRule.setContent {
      AppTheme {
        androidx.compose.foundation.layout.Column(
            Modifier.formColumn(PaddingValues(), PaddingValues(horizontal = 12.dp))
        ) {
          Text("Field", Modifier.testTag("testField"))
        }
      }
    }

    node("testField").assertIsDisplayed()
  }
}
