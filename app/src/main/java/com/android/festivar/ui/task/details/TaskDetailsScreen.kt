// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.ui.task.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.festivar.R
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Priority
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.PillStyle
import com.android.festivar.ui.components.StatusPill
import com.android.festivar.ui.components.datetime.formatDate
import com.android.festivar.ui.components.datetime.formatTime
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.components.layout.DeleteMenuItem
import com.android.festivar.ui.components.layout.EditDeleteMenu
import com.android.festivar.ui.components.layout.FixedBottomBar
import com.android.festivar.ui.components.layout.SectionLabel
import com.android.festivar.ui.components.people.PeopleCard
import com.android.festivar.ui.components.people.UserListBottomSheet
import com.android.festivar.ui.components.people.UserTag
import com.android.festivar.ui.components.people.peopleCount
import com.android.festivar.ui.components.states.EmptyStateCard
import com.android.festivar.ui.components.states.RefreshableStateList
import com.android.festivar.ui.components.states.page
import com.android.festivar.ui.task.priorityLabelRes
import com.android.festivar.ui.task.taskPriorityPillStyle
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.voicenote.VoiceNoteCallbacks
import com.android.festivar.ui.voicenote.VoiceNotePlaybackNotice
import com.android.festivar.ui.voicenote.VoiceNoteRecordBar
import com.android.festivar.ui.voicenote.VoiceNoteSection
import com.android.festivar.ui.voicenote.VoiceNoteUiState
import com.android.festivar.ui.voicenote.previewNote
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.launch

/** The space between the parts of the page. */
private val PageSpacing = 12.dp

/** The space around the page. */
private val PagePadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)

/** Test tags named after the tags of the "Task details" frames in Figma. */
object TaskDetailsScreenTestTags {
  const val BACK_BUTTON = "detailsBackButton"
  const val MORE_ACTIONS_BUTTON = "detailsMoreActionsButton"
  const val EDIT_MENU_ITEM = "detailsEditMenuItem"
  const val DELETE_MENU_ITEM = "detailsDeleteMenuItem"
  const val DELETE_DIALOG = "detailsDeleteDialog"
  const val DELETE_CONFIRM_BUTTON = "detailsDeleteConfirmButton"
  const val DELETE_DISMISS_BUTTON = "detailsDeleteDismissButton"
  const val STATUS_BADGE = "detailsStatusBadge"
  const val PRIORITY_BADGE = "detailsPriorityBadge"
  const val TITLE = "detailsTitle"
  const val EVENT_TITLE = "detailsEventTitle"
  const val WHEN = "detailsWhen"
  const val PLACE = "detailsPlace"
  const val DESCRIPTION = "detailsDescription"
  const val ON_THIS_TASK_SECTION = "detailsOnThisTask"
  const val ON_THIS_TASK_SHEET = "detailsOnThisTaskSheet"
  const val TAKE_BUTTON = "detailsTakeButton"
  const val GIVE_BACK_BUTTON = "detailsGiveBackButton"
  const val GIVE_BACK_DIALOG = "detailsGiveBackDialog"
  const val GIVE_BACK_CONFIRM_BUTTON = "detailsGiveBackConfirmButton"
  const val GIVE_BACK_KEEP_BUTTON = "detailsGiveBackKeepButton"
  const val MARK_DONE_BUTTON = "detailsMarkDoneButton"
  const val MARK_DONE_DIALOG = "detailsMarkDoneDialog"
  const val MARK_DONE_CONFIRM_BUTTON = "detailsMarkDoneConfirmButton"
  const val MARK_DONE_DISMISS_BUTTON = "detailsMarkDoneDismissButton"
  const val ERROR_MESSAGE = "detailsError"
  const val ERROR_ACTION = "detailsErrorAction"
  const val FIXED_BOTTOM_BAR = "detailsFixedBottomBar"
  const val GONE = "detailsGone"
  const val GONE_CLOSE = "detailsGoneClose"
  const val SAVED_NOTICE = "detailsSavedNotice"
}

/**
 * The details of a task, where the current user can take it, give it back (after a confirmation) or
 * finish it, listen to its voice note (a user who may edit the task can also record or delete it),
 * and everyone sees who took it in the read only "On this task" section. A task with a location
 * shows it on a map card; without one, a user who may edit the task is invited to place it. The
 * task is loaded each time the screen comes to the front, the first time included, so an edit shows
 * on return. Swiping down reloads it too. A user who may not see the task is sent back. A task or
 * event deleted meanwhile is said to be gone, with a button to close the screen. Leaving the screen
 * or the app stops the voice note and keeps a running recording to be sent or dropped.
 *
 * @param viewModel holds the task to show and the signed-in user, and applies the actions.
 * @param onBack Called when the user taps the back button.
 * @param onEdit Called with the task id when a user who may edit it taps the edit button.
 * @param onMapClicked Called with the task id when the map card is tapped, to open the full map.
 * @param onPinLocation Called with the task id when a user who may edit it asks to place it.
 * @param onTaskDeleted Called after the task is deleted successfully.
 * @param taskSaved True when the edit of the task was just saved, to say so once.
 * @param onTaskSavedShown Called as the saved notice shows, so it is not shown again.
 */
@Composable
fun TaskDetailsScreen(
    viewModel: TaskDetailsViewModel,
    onBack: () -> Unit = {},
    onEdit: (String) -> Unit = {},
    onMapClicked: (String) -> Unit = {},
    onPinLocation: (String) -> Unit = {},
    onTaskDeleted: () -> Unit = {},
    taskSaved: Boolean = false,
    onTaskSavedShown: () -> Unit = {},
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val voiceNote by viewModel.voiceNote.uiState.collectAsStateWithLifecycle()
  val voiceNoteCallbacks = rememberVoiceNoteCallbacks(viewModel.voiceNote, voiceNote.micDenied)
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }
  // Leaving the screen or the app stops the note and the recording, not only closing the screen.
  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.voiceNote.onLeave() }
  val canSeeTask = state.permissions.seeTaskPermission
  LaunchedEffect(canSeeTask) { if (!canSeeTask) onBack() }
  TaskDetailsContent(
      state = state,
      voiceNote = voiceNote,
      voiceNoteCallbacks = voiceNoteCallbacks,
      onBack = onBack,
      onTake = viewModel::take,
      onGiveBack = viewModel::giveBack,
      onMarkDone = viewModel::requestMarkDone,
      onConfirmMarkDone = viewModel::markDone,
      onDismissMarkDone = viewModel::dismissMarkDoneConfirmation,
      onDeleteTask = { viewModel.deleteTask(onTaskDeleted) },
      onRefresh = viewModel::load,
      onDismissError = viewModel::clearError,
      onEdit = onEdit,
      onMapClicked = onMapClicked,
      onPinLocation = onPinLocation,
      taskSaved = taskSaved,
      onTaskSavedShown = onTaskSavedShown,
  )
}

/**
 * The stateless details screen: everything it shows comes from [state] and [voiceNote]. Giving the
 * task back first asks for a confirmation; [onGiveBack] is called only once the user confirms. The
 * voice note is in the page, and its notices and record bar are fixed at the bottom with the
 * buttons of the task. The "On this task" section, shown once someone took the task, opens the list
 * of people with the time each took it in a sheet; nothing in it removes a person. When [taskSaved]
 * is true, a short "Task saved" snackbar shows and [onTaskSavedShown] is called right away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailsContent(
    state: TaskDetailsUiState,
    onBack: () -> Unit = {},
    onTake: () -> Unit = {},
    onGiveBack: () -> Unit = {},
    onMarkDone: () -> Unit = {},
    onConfirmMarkDone: () -> Unit = onMarkDone,
    onDismissMarkDone: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onEdit: (String) -> Unit = {},
    onMapClicked: (String) -> Unit = {},
    onPinLocation: (String) -> Unit = {},
    onDeleteTask: () -> Unit = {},
    voiceNote: VoiceNoteUiState = VoiceNoteUiState(),
    voiceNoteCallbacks: VoiceNoteCallbacks = VoiceNoteCallbacks.NoOp,
    taskSaved: Boolean = false,
    onTaskSavedShown: () -> Unit = {},
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val savedMessage = stringResource(R.string.task_details_saved)
  LaunchedEffect(taskSaved) {
    if (taskSaved) {
      // Cleared first, so a rotation or a return does not show it again. Shown in the screen's own
      // scope, since clearing the flag ends this effect.
      onTaskSavedShown()
      scope.launch { snackbarHostState.showSnackbar(savedMessage) }
    }
  }
  var showDeleteConfirmation by rememberSaveable { mutableStateOf(false) }

  var showGiveBackConfirmation by rememberSaveable { mutableStateOf(false) }
  var showPeople by rememberSaveable { mutableStateOf(false) }
  Scaffold(
      snackbarHost = {
        SnackbarHost(snackbarHostState) {
          Snackbar(it, Modifier.testTag(TaskDetailsScreenTestTags.SAVED_NOTICE))
        }
      },
      topBar = {
        TopAppBar(
            title = {
              if (state.eventTitle.isNotBlank()) {
                Text(
                    text = state.eventTitle,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(TaskDetailsScreenTestTags.EVENT_TITLE),
                )
              }
            },
            navigationIcon = {
              IconButton(
                  onClick = onBack,
                  Modifier.testTag(TaskDetailsScreenTestTags.BACK_BUTTON),
              ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.tasks_back))
              }
            },
            actions = {
              // The menu is disabled while a load or a save runs, not removed: removing it gives
              // its room to the event title, which is laid out again (issue 1266).
              state.task
                  ?.takeIf { state.canEdit }
                  ?.let { task ->
                    EditDeleteMenu(
                        moreActionsDescription = stringResource(R.string.task_details_more_actions),
                        moreActionsTag = TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON,
                        editLabel = stringResource(R.string.edit_task),
                        editTag = TaskDetailsScreenTestTags.EDIT_MENU_ITEM,
                        onEdit = { onEdit(task.taskId) },
                        delete =
                            DeleteMenuItem(
                                    label = stringResource(R.string.task_details_delete_task),
                                    testTag = TaskDetailsScreenTestTags.DELETE_MENU_ITEM,
                                    onClick = { showDeleteConfirmation = true },
                                )
                                .takeIf { state.canDelete },
                        enabled = !state.isLoading && !state.isUpdating,
                    )
                  }
            },
        )
      },
      bottomBar = {
        if (state.hasActions || voiceNote.hasBottomContent) {
          FixedBottomBar(modifier = Modifier.testTag(TaskDetailsScreenTestTags.FIXED_BOTTOM_BAR)) {
            VoiceNotePlaybackNotice(voiceNote, voiceNoteCallbacks)
            VoiceNoteRecordBar(voiceNote, voiceNoteCallbacks)
            if (state.hasActions)
                Actions(state, onTake, { showGiveBackConfirmation = true }, onMarkDone)
          }
        }
      },
  ) { padding ->
    if (state.isGone) {
      Gone(onBack, Modifier.fillMaxSize().padding(padding))
      return@Scaffold
    }
    RefreshableStateList(
        isLoading = state.isLoading,
        hasNoItems = state.task == null,
        errorMessage =
            if (state.hasLoadError) stringResource(R.string.task_details_load_failed) else null,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PagePadding,
    ) {
      page(state.task) { task ->
        // The status is computed from the task, so it is there too
        val status = checkNotNull(state.status)
        Column(verticalArrangement = Arrangement.spacedBy(PageSpacing)) {
          state.errorMsg?.let { ErrorLine(stringResource(it), onDismissError) }
          Body(task, status)
          VoiceNoteSection(voiceNote, voiceNoteCallbacks, state.ownerName)
          PeopleOnTask(task) { showPeople = true }
          val location = task.location
          if (location != null) {
            TaskMapCard(location.position, location.name, { onMapClicked(task.taskId) })
          } else if (state.canEdit) {
            EmptyStateCard(
                title = stringResource(R.string.details_pin_title),
                subtitle = stringResource(R.string.details_pin_subtitle),
                actionLabel = stringResource(R.string.details_pin_action),
                onAction = { onPinLocation(task.taskId) },
                modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }
    }
  }
  if (showDeleteConfirmation) {
    state.task?.let { task ->
      FestivarConfirmDialog(
          title = stringResource(R.string.task_details_delete_confirmation_title),
          message = stringResource(R.string.task_details_delete_confirmation_message, task.title),
          confirmText = stringResource(R.string.task_details_delete_task),
          dismissText = stringResource(R.string.task_details_keep_task),
          onConfirm = {
            showDeleteConfirmation = false
            onDeleteTask()
          },
          onDismiss = { showDeleteConfirmation = false },
          modifier = Modifier.testTag(TaskDetailsScreenTestTags.DELETE_DIALOG),
          confirmModifier = Modifier.testTag(TaskDetailsScreenTestTags.DELETE_CONFIRM_BUTTON),
          dismissModifier = Modifier.testTag(TaskDetailsScreenTestTags.DELETE_DISMISS_BUTTON),
      )
    }
  }
  val taskToGiveBack = state.task
  if (showGiveBackConfirmation && taskToGiveBack != null) {
    FestivarConfirmDialog(
        title = stringResource(R.string.details_give_back_title),
        message = stringResource(R.string.details_give_back_message, taskToGiveBack.title),
        confirmText = stringResource(R.string.details_give_back),
        dismissText = stringResource(R.string.details_give_back_keep),
        onConfirm = {
          showGiveBackConfirmation = false
          onGiveBack()
        },
        onDismiss = { showGiveBackConfirmation = false },
        modifier = Modifier.testTag(TaskDetailsScreenTestTags.GIVE_BACK_DIALOG),
        confirmModifier = Modifier.testTag(TaskDetailsScreenTestTags.GIVE_BACK_CONFIRM_BUTTON),
        dismissModifier = Modifier.testTag(TaskDetailsScreenTestTags.GIVE_BACK_KEEP_BUTTON),
    )
  }
  val taskToMarkDone = state.task
  if (state.showMarkDoneConfirmation && taskToMarkDone != null) {
    FestivarConfirmDialog(
        title = stringResource(R.string.details_mark_done_title),
        message = stringResource(R.string.details_mark_done_message, taskToMarkDone.title),
        confirmText = stringResource(R.string.details_mark_done_confirm),
        dismissText = stringResource(R.string.details_mark_done_leave_undone),
        onConfirm = onConfirmMarkDone,
        onDismiss = onDismissMarkDone,
        modifier = Modifier.testTag(TaskDetailsScreenTestTags.MARK_DONE_DIALOG),
        confirmModifier = Modifier.testTag(TaskDetailsScreenTestTags.MARK_DONE_CONFIRM_BUTTON),
        dismissModifier = Modifier.testTag(TaskDetailsScreenTestTags.MARK_DONE_DISMISS_BUTTON),
        destructive = false,
    )
  }
  val taskWithPeople = state.task
  if (showPeople && taskWithPeople != null) {
    PeopleSheet(taskWithPeople, onDismiss = { showPeople = false })
  }
}

/** Whether the voice note fixes something at the bottom: a failed playback or the record bar. */
private val VoiceNoteUiState.hasBottomContent: Boolean
  get() = playbackFailed || showRecordBar

@Composable
private fun Body(task: Task, status: TaskStatus) {
  Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    StatusPill(
        label = stringResource(status.label()),
        style = status.pillStyle(),
        modifier = Modifier.testTag(TaskDetailsScreenTestTags.STATUS_BADGE),
    )
    taskPriorityPillStyle(task.priority)?.let { style ->
      StatusPill(
          label = stringResource(priorityLabelRes(task.priority)),
          style = style,
          modifier = Modifier.testTag(TaskDetailsScreenTestTags.PRIORITY_BADGE),
      )
    }
  }
  Text(
      task.title,
      style = MaterialTheme.typography.displaySmall,
      modifier = Modifier.testTag(TaskDetailsScreenTestTags.TITLE),
  )
  val rangeFormat = stringResource(R.string.details_time_range)
  whenLine(task, rangeFormat)?.let { SubtitleText(it, TaskDetailsScreenTestTags.WHEN) }
  task.location?.let { place ->
    SubtitleText(
        stringResource(R.string.details_location, place.name),
        TaskDetailsScreenTestTags.PLACE,
    )
  }
  if (task.description.isNotBlank()) {
    SectionLabel(stringResource(R.string.details_description))
    Text(
        task.description,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.testTag(TaskDetailsScreenTestTags.DESCRIPTION),
    )
  }
}

/** The "On this task" card, only when someone took [task]. */
@Composable
private fun PeopleOnTask(task: Task, onOpenPeople: () -> Unit) {
  if (task.assignees.isNotEmpty()) {
    PeopleCard(
        stringResource(R.string.details_on_this_task),
        task.assignees,
        onOpenPeople,
        Modifier.testTag(TaskDetailsScreenTestTags.ON_THIS_TASK_SECTION),
    )
  }
}

/** Everyone who took [task], read only, each with the time they took it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeopleSheet(task: Task, onDismiss: () -> Unit) {
  val tag =
      if (task.completed) {
        UserTag(
            stringResource(R.string.details_status_done),
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
      } else {
        UserTag(
            stringResource(R.string.details_status_taken),
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
      }
  val tookIt = stringResource(R.string.details_took_it)
  UserListBottomSheet(
      users = task.assignees,
      onDismissRequest = onDismiss,
      title = stringResource(R.string.details_on_this_task),
      subtitle =
          stringResource(
              R.string.details_people_sheet_subtitle,
              peopleCount(task.assignees.size),
              task.title,
          ),
      supportingText = { user ->
        task.takenAt[user.uid]?.let {
          tookIt.format(formatDate(it.toLocalDate()), formatTime(it.toLocalTime()))
        }
      },
      tags = { listOf(tag) },
      onUserClick = null,
      modifier = Modifier.testTag(TaskDetailsScreenTestTags.ON_THIS_TASK_SHEET),
  )
}

/** A muted line under the title: the time or the place. */
@Composable
private fun SubtitleText(text: String, tag: String) {
  Text(
      text,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.testTag(tag),
  )
}

/**
 * The side padding of the two buttons that share the bottom row. Material's 24dp leaves too little
 * room on a narrow phone: the label wraps and its second line is cut by the button. 8dp is what the
 * longest label, the French "Rendre la tâche", needs at 320dp.
 */
private val PairedButtonPadding = PaddingValues(horizontal = 8.dp)

/** The buttons at the bottom: only the actions the current status allows. */
@Composable
private fun Actions(
    state: TaskDetailsUiState,
    onTake: () -> Unit,
    onGiveBackRequested: () -> Unit,
    onMarkDone: () -> Unit,
) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val buttonModifier = Modifier.weight(1f).height(52.dp)
    if (state.status == TaskStatus.OPEN) {
      Button(
          onClick = onTake,
          enabled = state.canTake,
          shape = MaterialTheme.shapes.medium,
          modifier = buttonModifier.testTag(TaskDetailsScreenTestTags.TAKE_BUTTON),
      ) {
        Text(stringResource(R.string.details_take), style = MaterialTheme.typography.labelLarge)
      }
    } else {
      OutlinedButton(
          onClick = onGiveBackRequested,
          enabled = state.canGiveBack,
          shape = MaterialTheme.shapes.medium,
          colors =
              ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
          contentPadding = PairedButtonPadding,
          modifier = buttonModifier.testTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON),
      ) {
        Text(
            stringResource(R.string.details_give_back),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
      }
      Button(
          onClick = onMarkDone,
          enabled = state.canMarkDone,
          shape = MaterialTheme.shapes.medium,
          contentPadding = PairedButtonPadding,
          modifier = buttonModifier.testTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON),
      ) {
        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(
            stringResource(R.string.details_mark_done),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp),
        )
      }
    }
  }
}

/** Says that the task exists no more, with the one thing left to do: leave. */
@Composable
private fun Gone(onClose: () -> Unit, modifier: Modifier) {
  Column(
      modifier = modifier.padding(horizontal = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
  ) {
    Text(
        text = stringResource(R.string.task_details_gone),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(TaskDetailsScreenTestTags.GONE),
    )
    TextButton(
        onClick = onClose,
        modifier = Modifier.testTag(TaskDetailsScreenTestTags.GONE_CLOSE),
    ) {
      Text(stringResource(R.string.action_close))
    }
  }
}

/** The failed save or deletion in the theme's error colour, until the user dismisses it. */
@Composable
private fun ErrorLine(message: String, onDismiss: () -> Unit) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.weight(1f).testTag(TaskDetailsScreenTestTags.ERROR_MESSAGE),
    )
    TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag(TaskDetailsScreenTestTags.ERROR_ACTION),
    ) {
      Text(stringResource(R.string.details_dismiss))
    }
  }
}

private fun TaskStatus.label(): Int =
    when (this) {
      TaskStatus.OPEN -> R.string.details_status_open
      TaskStatus.TAKEN -> R.string.details_status_taken
      TaskStatus.YOURS -> R.string.details_status_yours
      TaskStatus.DONE -> R.string.details_status_done
    }

private fun TaskStatus.pillStyle(): PillStyle =
    when (this) {
      TaskStatus.OPEN -> PillStyle.MUTED
      TaskStatus.TAKEN -> PillStyle.AMBER
      TaskStatus.YOURS,
      TaskStatus.DONE -> PillStyle.LIME
    }

/**
 * "Sat 17 Oct, 09:30 to 09:50" ([rangeFormat] joins the two), "Sat 17 Oct, 22:00 to Sun 18 Oct,
 * 02:00" for an end on another day, or "Sat 17 Oct, 09:30" without an end; null without a start.
 */
internal fun whenLine(task: Task, rangeFormat: String): String? {
  val start = task.startTime ?: return null
  val startDate = formatDate(start.toLocalDate())
  val startTime = formatTime(start.toLocalTime())
  val end = task.endTime ?: return "$startDate, $startTime"
  val endTime = formatTime(end.toLocalTime())
  if (end.toLocalDate() == start.toLocalDate()) {
    return "$startDate, ${rangeFormat.format(startTime, endTime)}"
  }
  return rangeFormat.format(
      "$startDate, $startTime",
      "${formatDate(end.toLocalDate())}, $endTime",
  )
}

private val previewZone = ZoneId.of("Europe/Zurich")

private val previewUser = User("u1", "Sami", "Kabbaj")

private val previewTookItAt = ZonedDateTime.of(2026, 10, 17, 9, 12, 0, 0, previewZone)

private val previewTask =
    Task(
        taskId = "t1",
        eventId = "e1",
        title = "Run power to stage",
        description =
            "Extension reel is in the blue crate by the van. Run it along the fence, not across " +
                "the path. Ask Marie for the gaffer tape.",
        startTime = ZonedDateTime.of(2026, 10, 17, 9, 30, 0, 0, previewZone),
        endTime = ZonedDateTime.of(2026, 10, 17, 9, 50, 0, 0, previewZone),
        location =
            Location(
                "Centre sportif universitaire de Dorigny",
                GeoPosition(46.51951352520137, 6.580084656998283),
            ),
        maxAssign = 1,
        ownerId = previewUser.uid,
        priority = Priority.HIGH,
    )

private val previewOtherUser = User("u2", "Yasser", "Ameur")

/** Every permission: [previewUser] owns [previewTask] with a role that may do anything on it. */
private val previewPermissions =
    TaskDetailsPermissions(
        takePermission = true,
        markDonePermission = true,
        editPermission = true,
        deletePermission = true,
        manageVoiceNotePermission = true,
    )

/** The state whose derived status is [status] for [previewUser]. */
private fun previewState(status: TaskStatus) =
    TaskDetailsUiState(
        currentUserId = previewUser.uid,
        task =
            when (status) {
              TaskStatus.OPEN -> previewTask
              TaskStatus.TAKEN -> previewTask.addAssignee(previewOtherUser, previewTookItAt)
              TaskStatus.YOURS -> previewTask.addAssignee(previewUser, previewTookItAt)
              TaskStatus.DONE ->
                  previewTask.addAssignee(previewOtherUser, previewTookItAt).complete()
            },
        isLoading = false,
        eventTitle = "Summer Festival",
        permissions = previewPermissions,
    )

@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun TaskDetailsOpenPreview() {
  AppTheme { TaskDetailsContent(previewState(TaskStatus.OPEN)) }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun TaskDetailsTakenPreview() {
  AppTheme { TaskDetailsContent(previewState(TaskStatus.TAKEN)) }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun TaskDetailsYoursPreview() {
  AppTheme { TaskDetailsContent(previewState(TaskStatus.YOURS)) }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun TaskDetailsDonePreview() {
  AppTheme { TaskDetailsContent(previewState(TaskStatus.DONE)) }
}

/** The owner of a task without a note: the empty state, and the record bar at the bottom. */
@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun TaskDetailsVoiceNoteOwnerPreview() {
  AppTheme {
    TaskDetailsContent(
        previewState(TaskStatus.YOURS),
        voiceNote = VoiceNoteUiState(canManage = true),
    )
  }
}

/** A volunteer listens to the note of the owner. */
@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun TaskDetailsVoiceNoteVolunteerPreview() {
  AppTheme {
    TaskDetailsContent(
        previewState(TaskStatus.TAKEN).copy(ownerName = "Sami Kabbaj"),
        voiceNote = VoiceNoteUiState(note = previewNote),
    )
  }
}

/** A task without a location, seen by a user who may edit it: the invitation to place it. */
@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun TaskDetailsNoLocationPreview() {
  val state = previewState(TaskStatus.OPEN).copy(task = previewTask.copy(location = null))
  AppTheme { TaskDetailsContent(state) }
}

/** The load failed: nothing to show, so the error offers Retry. */
@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun TaskDetailsLoadErrorPreview() {
  val state =
      TaskDetailsUiState(
          currentUserId = previewUser.uid,
          isLoading = false,
          hasLoadError = true,
      )
  AppTheme { TaskDetailsContent(state) }
}

/** An action failed to save: the task stays shown and the error offers Dismiss. */
@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun TaskDetailsSaveErrorPreview() {
  val state = previewState(TaskStatus.YOURS).copy(errorMsg = R.string.task_details_save_failed)
  AppTheme { TaskDetailsContent(state) }
}

/**
 * The task changed meanwhile: its latest version is shown, here taken by someone else, and the
 * error offers Dismiss.
 */
@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun TaskDetailsTaskChangedPreview() {
  val state = previewState(TaskStatus.TAKEN).copy(errorMsg = R.string.task_details_task_changed)
  AppTheme { TaskDetailsContent(state) }
}
