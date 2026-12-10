// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.task.create

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.festivar.R
import com.android.festivar.model.task.Priority
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.forms.FormBackHandling
import com.android.festivar.ui.components.forms.FormDiscardDialog
import com.android.festivar.ui.components.map.LocationSearchState
import com.android.festivar.ui.task.TaskFormActions
import com.android.festivar.ui.task.TaskFormContent
import com.android.festivar.ui.task.TaskFormLabels
import com.android.festivar.ui.task.TaskFormState
import com.android.festivar.ui.task.taskDiscard
import com.android.festivar.ui.task.taskFormActions
import com.android.festivar.ui.theme.AppTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * Create task screen, connected to its [viewModel], which knows the event the task belongs to and
 * its owner.
 *
 * @param onBack Called when the user leaves without creating a task, and when their role in the
 *   event cannot create one ([CreateTaskUiState.canActTask]).
 * @param onTaskCreated Called once the task has been saved, with its id.
 */
@Composable
fun CreateTaskScreen(
    viewModel: CreateTaskViewModel,
    onBack: () -> Unit,
    onTaskCreated: (taskId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsState()
  val locationSuggestions by viewModel.locationSuggestions.collectAsState()

  // The latest callback is called, even if the caller passed a new one during the save.
  val currentOnTaskCreated by rememberUpdatedState(onTaskCreated)
  val createdTaskId = state.createdTaskId
  LaunchedEffect(createdTaskId) { createdTaskId?.let { currentOnTaskCreated(it) } }

  // A user whose role cannot create a task leaves at once, without the discard dialog: whatever
  // they typed could not be saved anyway.
  val canActTask = state.canActTask
  LaunchedEffect(canActTask) { if (!canActTask) onBack() }

  FormBackHandling(
      isSaving = { state.isSaving },
      onBack = onBack,
      discard = taskDiscard(R.string.create_task_discard_title) { state.needsDiscardConfirmation },
  ) { requestBack ->
    CreateTaskContent(
        state = state,
        actions =
            taskFormActions(viewModel, onBack = requestBack, onSubmit = viewModel::createTask),
        modifier = modifier,
        locationSuggestions = locationSuggestions,
    )
  }
}

/**
 * Stateless Create task screen: draws [state] and [locationSuggestions] (the places listed under
 * the location) and reports user input through [actions].
 */
@Composable
fun CreateTaskContent(
    state: CreateTaskUiState,
    actions: TaskFormActions,
    modifier: Modifier = Modifier,
    locationSuggestions: LocationSearchState = LocationSearchState.Idle,
) {
  TaskFormContent(
      state = state.form,
      actions = actions,
      labels = TaskFormLabels(R.string.create_task, R.string.create_task),
      canSubmit = state.canCreate,
      modifier = modifier,
      isSaving = state.isSaving,
      errorMsg = state.errorMsg,
      maxAssignError = state.form.maxAssignError,
      locationSuggestions = locationSuggestions,
  )
}

// A fixed zone and dates keep the previews the same on every machine. The day is far ahead, since
// the form shows an error for an end in the past; 2037 has the weekdays of 2026.
private val previewForm =
    TaskFormState(
        title = "Run power to stage",
        description = "Extension reel is in the blue crate by the van.",
        query = "Stage, north corner",
        range =
            DateTimeRange(
                LocalDate.of(2037, 10, 17),
                LocalTime.of(9, 0),
                LocalDate.of(2037, 10, 17),
                LocalTime.of(11, 0),
            ),
        zone = ZoneOffset.UTC,
    )

@Preview(showBackground = true, heightDp = 1000)
@Composable
internal fun CreateTaskEmptyPreview() {
  AppTheme { CreateTaskContent(state = CreateTaskUiState(), actions = TaskFormActions()) }
}

/** The priority, people needed and estimated time set. */
@Preview(showBackground = true, heightDp = 1000)
@Composable
internal fun CreateTaskFilledPreview() {
  val form = previewForm.copy(priority = Priority.URGENT, maxAssign = 3, estimatedMinutes = "90")
  val state = CreateTaskUiState(form)
  AppTheme { CreateTaskContent(state = state, actions = TaskFormActions()) }
}

/** A blank title and an estimated time of zero: two errors. */
@Preview(showBackground = true, heightDp = 1000)
@Composable
internal fun CreateTaskErrorsPreview() {
  val state = CreateTaskUiState(TaskFormState(titleEdited = true, estimatedMinutes = "0"))
  AppTheme { CreateTaskContent(state = state, actions = TaskFormActions()) }
}

/** The dialog shown when going back from an edited form. */
@Preview(showBackground = true, heightDp = 1000)
@Composable
internal fun CreateTaskDiscardDialogPreview() {
  AppTheme {
    CreateTaskContent(state = CreateTaskUiState(previewForm), actions = TaskFormActions())
    FormDiscardDialog(
        taskDiscard(R.string.create_task_discard_title),
        onConfirm = {},
        onDismiss = {},
    )
  }
}
