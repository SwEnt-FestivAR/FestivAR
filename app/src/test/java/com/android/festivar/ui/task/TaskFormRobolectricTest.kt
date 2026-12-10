// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests for [TaskFormContent] running on Robolectric. */
@RunWith(AndroidJUnit4::class)
class TaskFormRobolectricTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Breaks if the task form shows no spinner while saving, or keeps it once the save has ended. */
  @Test
  fun spinnerShowsOnlyWhileSaving() {
    var isSaving by mutableStateOf(true)
    composeTestRule.setContent {
      AppTheme {
        TaskFormContent(
            state = TaskFormState(),
            actions = TaskFormActions(),
            labels = TaskFormLabels(R.string.create_task, R.string.create_task),
            canSubmit = !isSaving,
            isSaving = isSaving,
        )
      }
    }
    val spinner = composeTestRule.onNodeWithTag(TaskFormTags.SAVING_INDICATOR, true)
    spinner.assertExists()

    isSaving = false

    spinner.assertDoesNotExist()
  }
}
