// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.RetryButton
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.forms.FormBackHandling
import com.android.festivar.ui.components.forms.FormDiscardDialog
import com.android.festivar.ui.components.map.LocationSearchState
import com.android.festivar.ui.task.TaskFormActions
import com.android.festivar.ui.task.TaskFormContent
import com.android.festivar.ui.task.TaskFormLabels
import com.android.festivar.ui.task.TaskFormState
import com.android.festivar.ui.task.TaskFormTopBar
import com.android.festivar.ui.task.taskDiscard
import com.android.festivar.ui.task.taskFormActions
import com.android.festivar.ui.theme.AppTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** The side padding of the full-screen messages: load error and task gone. */
private val MessageHorizontalPadding = 32.dp

/** The space between a full-screen message and its button. */
private val MessageSpacing = 8.dp

/**
 * Test tags of the Edit task screen. The new ones are the screen, the spinner and the load error;
 * its retry is the shared [RetryButton], with its own tag. Everything else keeps its tag from
 * [com.android.festivar.ui.task.TaskFormTags], as the Figma legend says.
 */
object EditTaskScreenTestTags {
  const val SCREEN = "editTaskScreen"
  const val LOADING = "editTaskLoading"
  const val LOAD_ERROR = "editTaskLoadError"
  const val GONE = "editTaskGone"
  const val GONE_CLOSE = "editTaskGoneClose"
}

/**
 * Edit task screen, connected to its [viewModel], which knows the task to edit and who is signed
 * in.
 *
 * @param onBack Called when the user leaves without saving, or right away once the [viewModel]
 *   finds that they cannot edit the task (role, membership or sign out).
 * @param onSaved Called once the edit has been saved.
 */
@Composable
fun EditTaskScreen(
    viewModel: EditTaskViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsState()
  val locationSuggestions by viewModel.locationSuggestions.collectAsState()
  LaunchedEffect(Unit) { viewModel.load() }

  // The latest callback is called, even if the caller passed a new one during the save.
  val currentOnSaved by rememberUpdatedState(onSaved)
  LaunchedEffect(state.isSaved) { if (state.isSaved) currentOnSaved() }
  val canEdit = state.canEdit
  LaunchedEffect(canEdit) { if (!canEdit) onBack() }

  FormBackHandling(
      isSaving = { state.isSaving },
      onBack = onBack,
      discard = taskDiscard(R.string.edit_task_discard_title) { state.needsDiscardConfirmation },
  ) { requestBack ->
    EditTaskContent(
        state = state,
        actions = taskFormActions(viewModel, onBack = requestBack, onSubmit = viewModel::save),
        onRetry = viewModel::load,
        modifier = modifier,
        locationSuggestions = locationSuggestions,
    )
  }
}

/**
 * Stateless Edit task screen: the task form filled with the task once it is loaded, the load error
 * with a retry when a load failed, a sentence and a way out with no retry when the task exists no
 * more, and otherwise a spinner. A user who cannot edit the task never gets the form:
 * [EditTaskScreen] leaves when [EditTaskUiState.canEdit] is false.
 *
 * @param actions The form's input; `onSubmit` saves the edit.
 * @param onRetry Loads the task again after a failed load.
 * @param locationSuggestions What the location field lists below the text. With the default, the
 *   list stays closed.
 */
@Composable
fun EditTaskContent(
    state: EditTaskUiState,
    actions: TaskFormActions,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    locationSuggestions: LocationSearchState = LocationSearchState.Idle,
) {
  Box(modifier = modifier.testTag(EditTaskScreenTestTags.SCREEN)) {
    val loadError = state.errorMsg
    when {
      // First: a task deleted while its form is open leaves the form as well.
      state.isGone -> NoForm(actions.onBack) { Gone(actions.onBack) }
      state.task != null ->
          TaskFormContent(
              state = state.form,
              actions = actions,
              labels = TaskFormLabels(R.string.edit_task, R.string.edit_task_save),
              canSubmit = state.canSave,
              isSaving = state.isSaving,
              errorMsg = state.errorMsg,
              maxAssignError = state.maxAssignError,
              locationSuggestions = locationSuggestions,
          )
      loadError != null && !state.isLoading ->
          NoForm(actions.onBack) { LoadError(loadError, onRetry) }
      // The spinner also covers the first frames, before load() has run.
      else ->
          NoForm(actions.onBack) {
            CircularProgressIndicator(Modifier.testTag(EditTaskScreenTestTags.LOADING))
          }
    }
  }
}

/** The form's top bar over [content] centered, for the states without a form. */
@Composable
private fun NoForm(onBack: () -> Unit, content: @Composable () -> Unit) {
  Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      topBar = { TaskFormTopBar(R.string.edit_task, onBack) },
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { content() }
  }
}

/** The load failure [message] in the theme's error colour, with its retry button. */
@Composable
private fun LoadError(@StringRes message: Int, onRetry: () -> Unit) {
  Column(
      modifier = Modifier.padding(horizontal = MessageHorizontalPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(MessageSpacing),
  ) {
    Text(
        text = stringResource(message),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(EditTaskScreenTestTags.LOAD_ERROR),
    )
    RetryButton(onClick = onRetry)
  }
}

/** Says that the task exists no more, with the one thing left to do: leave. */
@Composable
private fun Gone(onClose: () -> Unit) {
  Column(
      modifier = Modifier.padding(horizontal = MessageHorizontalPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(MessageSpacing),
  ) {
    Text(
        text = stringResource(R.string.edit_task_gone),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(EditTaskScreenTestTags.GONE),
    )
    TextButton(onClick = onClose, modifier = Modifier.testTag(EditTaskScreenTestTags.GONE_CLOSE)) {
      Text(stringResource(R.string.action_close))
    }
  }
}

// A fixed zone and dates keep the previews the same on every machine; 2037 has the weekdays of
// 2026.
private val previewStart = ZonedDateTime.of(2037, 10, 17, 9, 0, 0, 0, ZoneOffset.UTC)

private val previewTask =
    Task(
        taskId = "t1",
        eventId = "e1",
        title = "Run power to stage",
        description = "Extension reel is in the blue crate by the van.",
        location = Location("Stage, north corner", GeoPosition(46.5191, 6.5668)),
        startTime = previewStart,
        endTime = previewStart.plusHours(2),
        maxAssign = 3,
        assignees = listOf(User("u1"), User("u2")),
        ownerId = "owner-1",
    )

private val previewForm =
    TaskFormState(
        title = previewTask.title,
        description = previewTask.description,
        query = previewTask.location?.name.orEmpty(),
        range =
            DateTimeRange(
                LocalDate.of(2037, 10, 17),
                LocalTime.of(9, 0),
                LocalDate.of(2037, 10, 17),
                LocalTime.of(11, 0),
            ),
        maxAssign = previewTask.maxAssign,
        zone = ZoneOffset.UTC,
        allowPast = true,
    )

private val previewLoaded = EditTaskUiState(task = previewTask, form = previewForm)

@Composable
private fun EditTaskPreview(state: EditTaskUiState) {
  AppTheme { EditTaskContent(state = state, actions = TaskFormActions(), onRetry = {}) }
}

@Preview(showBackground = true, heightDp = 1000)
@Composable
internal fun EditTaskLoadingPreview() {
  EditTaskPreview(EditTaskUiState())
}

/** The task could not be loaded. */
@Preview(showBackground = true, heightDp = 1000)
@Composable
internal fun EditTaskLoadErrorPreview() {
  EditTaskPreview(
      EditTaskUiState(isLoading = false, errorMsg = R.string.edit_task_error_load_failed)
  )
}

/** The form filled with the task, with the title changed so "Save changes" is enabled. */
@Preview(showBackground = true, heightDp = 1000)
@Composable
internal fun EditTaskLoadedPreview() {
  EditTaskPreview(previewLoaded.copy(form = previewForm.copy(title = "Run power to the stage")))
}

/** A blank title and fewer people needed than the two already assigned. */
@Preview(showBackground = true, heightDp = 1000)
@Composable
internal fun EditTaskErrorsPreview() {
  EditTaskPreview(
      previewLoaded.copy(form = previewForm.copy(title = "", titleEdited = true, maxAssign = 1))
  )
}

/** The dialog shown when going back from an edited form. */
@Preview(showBackground = true, heightDp = 1000)
@Composable
internal fun EditTaskDiscardDialogPreview() {
  AppTheme {
    EditTaskContent(
        state = previewLoaded.copy(form = previewForm.copy(title = "Run power to the stage")),
        actions = TaskFormActions(),
        onRetry = {},
    )
    FormDiscardDialog(
        taskDiscard(R.string.edit_task_discard_title),
        onConfirm = {},
        onDismiss = {},
    )
  }
}
