// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.task

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.task.Priority
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.dialogs.FestivarDiscardDialog
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.components.forms.FormBarTags
import com.android.festivar.ui.components.forms.FormSaveBar
import com.android.festivar.ui.components.forms.FormSaveBarStyle
import com.android.festivar.ui.components.forms.FormTopBar
import com.android.festivar.ui.components.forms.formColumn

/** The test tags of the task forms, the same on the create and the edit screen. */
object TaskFormTags {
  const val BACK_BUTTON = "taskFormBackButton"
  const val TITLE = "taskFormTitle"
  const val TITLE_FIELD = "taskFormTitleField"
  const val DESCRIPTION_FIELD = "taskFormDescriptionField"
  const val LOCATION_FIELD = "taskFormLocationField"
  const val DATES_FIELD = "taskFormDatesField"
  const val START_TIME_FIELD = "taskFormStartTimeField"
  const val END_TIME_FIELD = "taskFormEndTimeField"
  const val PRIORITY_SELECTOR = "taskFormPrioritySelector"
  const val MAX_ASSIGN_FIELD = "taskFormMaxAssignField"
  const val MAX_ASSIGN_DECREASE_BUTTON = "taskFormMaxAssignDecreaseButton"
  const val MAX_ASSIGN_INCREASE_BUTTON = "taskFormMaxAssignIncreaseButton"
  const val MAX_ASSIGN_ERROR = "taskFormMaxAssignError"
  const val ESTIMATED_TIME_FIELD = "taskFormEstimatedTimeField"
  const val ESTIMATED_TIME_ERROR = "taskFormEstimatedTimeError"
  const val TITLE_ERROR = "taskFormTitleError"
  const val END_DATE_ERROR = "taskFormEndDateError"
  const val SAVE_ERROR = "taskFormSaveError"
  const val SUBMIT_BUTTON = "taskFormSubmitButton"
  const val DISCARD_DIALOG = "taskFormDiscardDialog"
  const val KEEP_EDITING_BUTTON = "taskFormKeepEditingButton"
  const val DISCARD_BUTTON = "taskFormDiscardButton"
}

/** The tags of the bars of the task forms. */
private val taskFormBarTags =
    FormBarTags(
        title = TaskFormTags.TITLE,
        backButton = TaskFormTags.BACK_BUTTON,
        submitButton = TaskFormTags.SUBMIT_BUTTON,
        saveError = TaskFormTags.SAVE_ERROR,
    )

// As in Figma, the disabled button is the beige of the hairlines with dark text; Material would
// draw it grey with faded text.
/** The save button of the task forms. */
private val taskFormSaveBarStyle =
    FormSaveBarStyle(
        height = 52.dp,
        cornerRadius = 12.dp,
        horizontalPadding = 16.dp,
        verticalPadding = 12.dp,
        colors = {
          ButtonDefaults.buttonColors(
              disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              disabledContentColor = MaterialTheme.colorScheme.onSurface,
          )
        },
    )

/** What the user can do on a task form. Lets [TaskFormContent] stay stateless. */
class TaskFormActions(
    val onBack: () -> Unit = {},
    val onTitleChange: (String) -> Unit = {},
    val onDescriptionChange: (String) -> Unit = {},
    val onLocationChange: (String) -> Unit = {},
    val onPriorityChange: (Priority) -> Unit = {},
    val onMaxAssignDecrease: () -> Unit = {},
    val onMaxAssignIncrease: () -> Unit = {},
    val onMaxAssignChange: (String) -> Unit = {},
    val onEstimatedMinutesChange: (String) -> Unit = {},
    val onRangeChange: (DateTimeRange) -> Unit = {},
    val onSubmit: () -> Unit = {},
)

/**
 * The stateless layout of the task forms: the top bar, the fields and the button at the bottom.
 *
 * @param state The values of the fields and their errors.
 * @param actions Where the input of the user is reported.
 * @param labels The top bar title and the button text.
 * @param canSubmit Whether the button at the bottom can be pressed.
 * @param isSaving Whether the fields are disabled for a running save.
 * @param errorMsg The string resource of the error shown above the button, or null for none.
 * @param maxAssignError The error shown under the people needed, or null for none.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskFormContent(
    state: TaskFormState,
    actions: TaskFormActions,
    labels: TaskFormLabels,
    canSubmit: Boolean,
    modifier: Modifier = Modifier,
    isSaving: Boolean = false,
    @StringRes errorMsg: Int? = null,
    maxAssignError: FieldError? = null,
) {
  Scaffold(
      modifier = modifier,
      containerColor = MaterialTheme.colorScheme.background,
      topBar = { TaskFormTopBar(labels.title, actions.onBack) },
      bottomBar = {
        FormSaveBar(
            submit = labels.submit,
            canSubmit = canSubmit,
            errorMsg = errorMsg,
            tags = taskFormBarTags,
            style = taskFormSaveBarStyle,
            onSubmit = actions.onSubmit,
        )
      },
  ) { padding ->
    TaskFields(
        state = state,
        actions = actions,
        enabled = !isSaving,
        maxAssignError = maxAssignError,
        modifier =
            Modifier.formColumn(padding, PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp)),
    )
  }
}

/** The actions of a task form whose fields are set through [editor]. */
fun taskFormActions(
    editor: TaskFormEditor,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
): TaskFormActions =
    TaskFormActions(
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
        onSubmit = onSubmit,
    )

/**
 * Back handling of the task forms: going back, by the system or by the top bar button passed to
 * [content] as `requestBack`, asks first in the discard dialog when [needsConfirmation].
 *
 * @param onBack Called when the user leaves, at once or after confirming the discard.
 * @param dialogTitle The question the discard dialog asks.
 */
@Composable
internal fun TaskFormBackHandling(
    needsConfirmation: Boolean,
    isSaving: Boolean = false,
    onBack: () -> Unit,
    @StringRes dialogTitle: Int,
    content: @Composable (requestBack: () -> Unit) -> Unit,
) {
  var askToDiscard by rememberSaveable { mutableStateOf(false) }
  val requestBack = {
    if (!isSaving) {
      if (needsConfirmation) askToDiscard = true else onBack()
    }
  }
  BackHandler(onBack = requestBack)

  content(requestBack)

  if (askToDiscard) {
    DiscardTaskDialog(
        onConfirm = {
          askToDiscard = false
          onBack()
        },
        onDismiss = { askToDiscard = false },
        title = dialogTitle,
    )
  }
}

/**
 * The discard dialog of the task forms, shown when going back from an edited form.
 *
 * @param title The question asked, "Discard this task?" by default.
 */
@Composable
internal fun DiscardTaskDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    @StringRes title: Int = R.string.create_task_discard_title,
) {
  FestivarDiscardDialog(
      title = stringResource(title),
      onConfirm = onConfirm,
      onDismiss = onDismiss,
      modifier = Modifier.testTag(TaskFormTags.DISCARD_DIALOG),
      confirmModifier = Modifier.testTag(TaskFormTags.DISCARD_BUTTON),
      dismissModifier = Modifier.testTag(TaskFormTags.KEEP_EDITING_BUTTON),
  )
}

/** The top bar of the task forms: the back button and the [title]. */
@Composable
internal fun TaskFormTopBar(@StringRes title: Int, onBack: () -> Unit) {
  FormTopBar(title, R.string.create_task_back, taskFormBarTags, onBack)
}

/**
 * The texts that differ between the forms built on [TaskFormContent].
 *
 * @property title The title in the top bar.
 * @property submit The text of the button at the bottom.
 */
data class TaskFormLabels(@StringRes val title: Int, @StringRes val submit: Int)
