// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.task

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.android.festivar.R
import com.android.festivar.ui.components.forms.DiscardDialogTags
import com.android.festivar.ui.components.forms.FormDiscard
import com.android.festivar.ui.task.create.CreateTaskActions
import com.android.festivar.ui.task.create.CreateTaskContent
import com.android.festivar.ui.task.create.CreateTaskScreenTestTags

/** The actions of a task form whose fields are set through [editor]. */
fun taskFormActions(
    editor: TaskFormEditor,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
): CreateTaskActions =
    CreateTaskActions(
        onBack = onBack,
        onTitleChange = editor::updateTitle,
        onDescriptionChange = editor::updateDescription,
        onLocationChange = editor::updateLocation,
        onPriorityChange = editor::updatePriority,
        onMaxAssignDecrease = editor::decrementMaxAssign,
        onMaxAssignIncrease = editor::incrementMaxAssign,
        onMaxAssignChange = editor::updateMaxAssign,
        onEstimatedMinutesChange = editor::updateEstimatedMinutes,
        onRangeChange = editor::updateRange,
        onCreate = onSubmit,
    )

/**
 * The discard dialog of the task forms, shown when going back from an edited form.
 *
 * @param title The question asked.
 * @param needsConfirmation Gives whether leaving would lose something.
 */
internal fun taskDiscard(@StringRes title: Int, needsConfirmation: () -> Boolean = { true }) =
    FormDiscard(
        needsConfirmation = needsConfirmation,
        title = title,
        tags =
            DiscardDialogTags(
                dialog = CreateTaskScreenTestTags.DISCARD_DIALOG,
                discardButton = CreateTaskScreenTestTags.DISCARD_BUTTON,
                keepEditingButton = CreateTaskScreenTestTags.KEEP_EDITING_BUTTON,
            ),
    )

/** The top bar of the task forms: the back button and the [title]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskFormTopBar(@StringRes title: Int, onBack: () -> Unit) {
  TopAppBar(
      title = {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.testTag(CreateTaskScreenTestTags.TITLE),
        )
      },
      navigationIcon = {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag(CreateTaskScreenTestTags.BACK_BUTTON),
        ) {
          Icon(
              Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.create_task_back),
          )
        }
      },
      colors =
          TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background,
          ),
  )
}

/**
 * The texts that differ between the forms built on [CreateTaskContent].
 *
 * @property title The title in the top bar.
 * @property submit The text of the button at the bottom.
 */
data class TaskFormLabels(@StringRes val title: Int, @StringRes val submit: Int)
