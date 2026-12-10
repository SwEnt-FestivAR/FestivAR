// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.task

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.map.Location
import com.android.festivar.model.task.Priority
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.forms.DiscardDialogTags
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.components.forms.FormBarTags
import com.android.festivar.ui.components.forms.FormDiscard
import com.android.festivar.ui.components.forms.FormSaveBar
import com.android.festivar.ui.components.forms.FormTopBar
import com.android.festivar.ui.components.forms.formColumn
import com.android.festivar.ui.components.map.LocationSearchState

/** The side padding of the form's fields. */
private val FormSidePadding = 16.dp

/** The space above the form's fields, under the top bar. */
private val FormTopPadding = 8.dp

/** The test tags of the task forms, the same on the create and the edit screen. */
object TaskFormTags {
  const val BACK_BUTTON = "taskFormBackButton"
  const val TITLE = "taskFormTitle"
  const val TITLE_FIELD = "taskFormTitleField"
  const val DESCRIPTION_FIELD = "taskFormDescriptionField"
  const val LOCATION_FIELD = "taskFormLocationField"
  const val LOCATION_RESULT = "taskFormLocationResult"
  const val LOCATION_ATTRIBUTION = "taskFormLocationAttribution"
  const val LOCATION_NO_RESULT = "taskFormLocationNoResult"
  const val LOCATION_ERROR = "taskFormLocationError"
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
  const val SAVING_INDICATOR = "taskFormSaving"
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
        savingIndicator = TaskFormTags.SAVING_INDICATOR,
    )

/** What the user can do on a task form. Lets [TaskFormContent] stay stateless. */
class TaskFormActions(
    val onBack: () -> Unit = {},
    val onTitleChange: (String) -> Unit = {},
    val onDescriptionChange: (String) -> Unit = {},
    val onLocationChange: (String) -> Unit = {},
    val onLocationSelect: (Location) -> Unit = {},
    val onLocationFocusLost: () -> Unit = {},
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
 * @param isSaving Whether a save runs: the fields are disabled and the button shows a spinner.
 * @param errorMsg The string resource of the error shown above the button, or null for none.
 * @param maxAssignError The error shown under the people needed, or null for none.
 * @param locationSuggestions What the location field lists below the text;
 *   [LocationSearchState.Idle] lists nothing.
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
    locationSuggestions: LocationSearchState = LocationSearchState.Idle,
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
            onSubmit = actions.onSubmit,
            isSaving = isSaving,
        )
      },
  ) { padding ->
    TaskFields(
        state = state,
        actions = actions,
        enabled = !isSaving,
        maxAssignError = maxAssignError,
        locationSuggestions = locationSuggestions,
        modifier =
            Modifier.formColumn(
                padding,
                PaddingValues(start = FormSidePadding, top = FormTopPadding, end = FormSidePadding),
            ),
    )
  }
}

/** The actions of a task form whose fields are set through [viewModel]. */
fun taskFormActions(
    viewModel: TaskFormViewModel,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
): TaskFormActions =
    TaskFormActions(
        onBack = onBack,
        onTitleChange = viewModel::updateTitle,
        onDescriptionChange = viewModel::updateDescription,
        onLocationChange = viewModel::updateLocation,
        onLocationSelect = viewModel::selectLocation,
        onLocationFocusLost = viewModel::onLocationFocusLost,
        onPriorityChange = viewModel::updatePriority,
        onMaxAssignDecrease = viewModel::decrementMaxAssign,
        onMaxAssignIncrease = viewModel::incrementMaxAssign,
        onMaxAssignChange = viewModel::updateMaxAssign,
        onEstimatedMinutesChange = viewModel::updateEstimatedMinutes,
        onRangeChange = viewModel::updateRange,
        onSubmit = onSubmit,
    )

/**
 * The discard dialog of the task forms, asked for when going back from an edited form.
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
                dialog = TaskFormTags.DISCARD_DIALOG,
                discardButton = TaskFormTags.DISCARD_BUTTON,
                keepEditingButton = TaskFormTags.KEEP_EDITING_BUTTON,
            ),
    )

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
