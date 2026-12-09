// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.task

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.android.festivar.model.map.Location
import com.android.festivar.model.task.Priority
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.dialogs.FestivarDiscardDialog
import com.android.festivar.ui.components.forms.FestivarFieldError
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.components.map.LocationSearchState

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
  const val DISCARD_DIALOG = "taskFormDiscardDialog"
  const val KEEP_EDITING_BUTTON = "taskFormKeepEditingButton"
  const val DISCARD_BUTTON = "taskFormDiscardButton"
}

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
 * @param isSaving Whether the fields are disabled for a running save.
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
        Column {
          errorMsg?.let {
            FestivarFieldError(
                message = stringResource(it),
                modifier = Modifier.testTag(TaskFormTags.SAVE_ERROR),
            )
          }
          Button(
              onClick = actions.onSubmit,
              enabled = canSubmit,
              shape = RoundedCornerShape(12.dp),
              // As in Figma, the disabled button is the beige of the hairlines with dark text;
              // Material would draw it grey with faded text.
              colors =
                  ButtonDefaults.buttonColors(
                      disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                      disabledContentColor = MaterialTheme.colorScheme.onSurface,
                  ),
              modifier =
                  Modifier.fillMaxWidth()
                      .padding(horizontal = 16.dp, vertical = 12.dp)
                      .height(52.dp)
                      .testTag(TaskFormTags.SUBMIT_BUTTON),
          ) {
            Text(stringResource(labels.submit), style = MaterialTheme.typography.labelLarge)
          }
        }
      },
  ) { padding ->
    TaskFields(
        state = state,
        actions = actions,
        enabled = !isSaving,
        maxAssignError = maxAssignError,
        locationSuggestions = locationSuggestions,
        modifier =
            Modifier.fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 8.dp, end = 16.dp),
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskFormTopBar(@StringRes title: Int, onBack: () -> Unit) {
  TopAppBar(
      title = {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.testTag(TaskFormTags.TITLE),
        )
      },
      navigationIcon = {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag(TaskFormTags.BACK_BUTTON),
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
 * The texts that differ between the forms built on [TaskFormContent].
 *
 * @property title The title in the top bar.
 * @property submit The text of the button at the bottom.
 */
data class TaskFormLabels(@StringRes val title: Int, @StringRes val submit: Int)
