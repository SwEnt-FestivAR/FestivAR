// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
package com.android.festivar.ui.task.edit

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.canEditTask
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.task.TaskFormEditing
import com.android.festivar.ui.task.TaskFormEditor
import com.android.festivar.ui.task.create.CreateTaskUiState
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * UI state of the Edit task screen. The form is the Create task one, filled from [task].
 *
 * @property task The task as stored, or null until it is loaded (or if it could not be loaded).
 * @property form What the user edits, with the field rules of the Create task form.
 * @property canEdit False when the current user is not a member of the event of the task or their
 *   role cannot edit it, so the screen must leave. True until the task is loaded.
 * @property isLoading True while a load runs; false before [EditTaskViewModel.load] is called.
 * @property isSaving True while a save is running, so a second tap does nothing.
 * @property isSaved True once the edit is stored; the form is then final.
 * @property errorMsg The string resource of the last failure, or null.
 * @property isGone True once the task, or its event, was found to exist no more: nothing can be
 *   loaded or saved again, so the screen says so and offers no retry.
 */
data class EditTaskUiState(
    val task: Task? = null,
    val form: CreateTaskUiState = CreateTaskUiState(),
    val canEdit: Boolean = true,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    @StringRes val errorMsg: Int? = null,
    val isGone: Boolean = false,
) {
  /**
   * Whether the form differs from [task] on a field the user can edit. Touching the title without
   * changing it, or adding spaces around a text, is not a change.
   */
  val hasChanges: Boolean
    get() = task != null && form.normalised() != task.toForm(form.zone).normalised()

  /**
   * Whether going back must ask first: a saved edit has nothing left to lose, and neither has the
   * edit of a task that is gone.
   */
  val needsDiscardConfirmation: Boolean
    get() = hasChanges && !isSaved && !isGone

  /**
   * The error of the form on the people needed, or [FieldError.TOO_FEW_SLOTS] when fewer people are
   * needed than are already assigned.
   */
  val maxAssignError: FieldError?
    get() =
        form.maxAssignError
            ?: if (task != null && form.maxAssign < task.assignees.size) FieldError.TOO_FEW_SLOTS
            else null

  /** Whether the "Save" button can be pressed. [hasChanges] implies that a task is loaded. */
  val canSave: Boolean
    get() =
        canEdit &&
            form.isValid &&
            maxAssignError == null &&
            hasChanges &&
            !isSaving &&
            !isSaved &&
            !isGone

  /**
   * Builds the edited [Task]. What the form does not own (assignees, takenAt, spot, completion,
   * voice note, owner, event) is kept from [task].
   *
   * @throws IllegalArgumentException if no task is loaded, the form is not valid, or fewer people
   *   are needed than are assigned (the rules of [CreateTaskUiState.toTask] and [Task]).
   */
  fun toTask(): Task {
    val original = requireNotNull(task) { "No task is loaded." }
    return form
        .toTask(original.taskId, original.eventId, original.ownerId)
        .copy(
            // editTask overwrites the whole task, so a take or a completion saved by someone else
            // since the load can be lost: https://github.com/SwEnt-FestivAR/FestivAR/issues/186
            assignees = original.assignees,
            takenAt = original.takenAt,
            // Only an untouched place keeps its coordinates; a typed one has none.
            // The search of the place (#709) replaces this.
            location =
                original.location.takeIf { form.location.trim() == it?.name?.trim().orEmpty() },
            spot = original.spot,
            completed = original.completed,
            voiceNote = original.voiceNote,
        )
  }
}

// Every stored time is kept explicit, even one on the START_OF_DAY or END_OF_DAY boundary: the
// form maps it back to the same instant either way, and an explicit time loses nothing.
// A time in the repeated hour of a daylight saving change maps back to the earlier offset.
// The past is allowed on purpose: a task that has ended must still be saved without changing its
// dates. The cost is that an upcoming task can be moved into the past, which is accepted.
private fun Task.toForm(zone: ZoneId): CreateTaskUiState {
  val start = startTime?.withZoneSameInstant(zone)
  val end = endTime?.withZoneSameInstant(zone)
  return CreateTaskUiState(
      title = title,
      description = description,
      location = location?.name.orEmpty(),
      range =
          DateTimeRange(
              start?.toLocalDate(),
              start?.toLocalTime(),
              end?.toLocalDate(),
              end?.toLocalTime(),
          ),
      priority = priority,
      maxAssign = maxAssign,
      estimatedMinutes = estimatedTime?.toMinutes()?.toString() ?: "",
      zone = zone,
      allowPast = true,
  )
}

// What the user cannot see in the form: the edited flag, the flags of the create screen, the flag
// that allows the past, and spaces around the texts, which the save trims anyway.
private fun CreateTaskUiState.normalised(): CreateTaskUiState =
    copy(
        title = title.trim(),
        description = description.trim(),
        location = location.trim(),
        titleEdited = false,
        allowPast = true,
        isSaving = false,
        createdTaskId = null,
        errorMsg = null,
    )

private const val TAG = "EditTaskViewModel"

private const val SAVE_TIMEOUT_MS = 15_000L

/**
 * Holds the state of the Edit task screen: loads the task, edits it in the Create task form and
 * saves it through the tasks repository of [dataRepository]. Only a member whose role in the event
 * of the task allows it (see [Event.canEditTask]) gets the form, and the role is checked again
 * before each save.
 *
 * @param taskId The task to edit. It cannot be blank.
 * @param userId The uid of the signed-in user, whose role in the event decides whether they can
 *   edit the task. The signed-in gate closes the screen on sign-out, so it stays the same for the
 *   life of the view model.
 * @param dataRepository Gives the tasks repository the task is read from and saved to, and the
 *   events repository the roles are read from.
 * @param saveTimeoutMs How long each step of a save may last before it is reported as failed: the
 *   read of the event that checks the role first, then the write, and after a failed write the read
 *   of the task that checks whether it was stored.
 * @param zone The time zone the form shows the times in. The device's one by default.
 */
class EditTaskViewModel
private constructor(
    private val taskId: String,
    private val userId: String,
    private val dataRepository: DataRepository,
    private val saveTimeoutMs: Long,
    private val zone: ZoneId,
    private val formEditing: TaskFormEditing,
) : ViewModel(), TaskFormEditor by formEditing {

  constructor(
      taskId: String,
      userId: String,
      dataRepository: DataRepository,
      saveTimeoutMs: Long = SAVE_TIMEOUT_MS,
      zone: ZoneId = ZoneId.systemDefault(),
  ) : this(taskId, userId, dataRepository, saveTimeoutMs, zone, TaskFormEditing())

  private val repository: TasksRepository = dataRepository.tasksRepository

  private val eventsRepository: EventsRepository = dataRepository.eventsRepository

  private val _uiState = MutableStateFlow(EditTaskUiState(form = CreateTaskUiState(zone = zone)))

  /** The state of the form, read by the screen. */
  val uiState: StateFlow<EditTaskUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  /**
   * Loads the task and its event once, and fills the form only if the current user can edit the
   * task; otherwise sets [EditTaskUiState.canEdit] to false without filling it. A running load is
   * not started twice, and a resume never wipes unsaved edits. After a failed load it can be called
   * again, unless the task or its event exists no more ([EditTaskUiState.isGone]).
   */
  fun load() {
    val state = _uiState.value
    if (loadJob?.isActive == true || state.task != null || state.isGone) return
    _uiState.update { it.copy(isLoading = true, errorMsg = null) }
    loadJob = viewModelScope.launch {
      try {
        val task = repository.getTask(taskId)
        val event = eventsRepository.getEvent(task.eventId)
        _uiState.update {
          if (event.allowsEditing(task)) {
            it.copy(task = task, form = task.toForm(zone), isLoading = false, errorMsg = null)
          } else {
            it.copy(canEdit = false, isLoading = false, errorMsg = null)
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: NoSuchElementException) {
        markGone(e)
      } catch (e: Exception) {
        Log.e(TAG, "Error loading task $taskId", e)
        _uiState.update {
          it.copy(isLoading = false, errorMsg = R.string.edit_task_error_load_failed)
        }
      }
    }
  }

  // A finished form ignores every change, since the screen leaves on save.
  private fun edit(change: (CreateTaskUiState) -> CreateTaskUiState) = _uiState.update {
    if (it.task == null || it.isSaved) it else it.copy(form = change(it.form))
  }

  init {
    require(taskId.isNotBlank()) { "taskId must not be blank" }
    // The form setters come from TaskFormEditing and follow the same guard as the fields.
    formEditing.applyEdit = ::edit
  }

  /** Clears the error message. */
  fun clearError() = _uiState.update { it.copy(errorMsg = null) }

  /**
   * Saves the edited task. Does nothing unless [EditTaskUiState.canSave]. The latest stored event
   * is read first: if the current user can no longer edit the task (role changed or removed from
   * the event), nothing is written and [EditTaskUiState.canEdit] is set to false; if the event
   * cannot be read, nothing is written and the save error is shown.
   */
  fun save() {
    val state = _uiState.value
    if (!state.canSave) return
    // Built outside the try: the state was just checked, so a failure here is a bug.
    val newTask = state.toTask()
    _uiState.update { it.copy(isSaving = true, errorMsg = null) }
    viewModelScope.launch {
      when (canStillEdit(newTask)) {
        true -> Unit
        false -> {
          Log.w(TAG, "The current user can no longer edit task $taskId")
          _uiState.update { it.copy(isSaving = false, canEdit = false) }
          return@launch
        }
        null -> {
          showSaveError()
          return@launch
        }
      }
      if (store(newTask)) {
        _uiState.update { it.copy(task = newTask, isSaving = false, isSaved = true) }
      } else {
        showSaveError()
      }
    }
  }

  /**
   * Writes [newTask] to the repository. A write that fails or gives no answer within the save
   * timeout may still have reached the server, so the task is read back ([isStored]). A
   * cancellation resets [EditTaskUiState.isSaving] and is rethrown.
   *
   * @param newTask The edited task to store.
   * @return `true` if the repository holds [newTask], `false` otherwise.
   */
  private suspend fun store(newTask: Task): Boolean {
    return try {
      withTimeout(saveTimeoutMs) { repository.editTask(newTask.taskId, newTask) }
      true
    } catch (e: TimeoutCancellationException) {
      isStored(newTask, e)
    } catch (e: CancellationException) {
      _uiState.update { it.copy(isSaving = false) }
      throw e
    } catch (e: Exception) {
      isStored(newTask, e)
    }
  }

  // A task that exists no more keeps the state markGone gave it, without the save error.
  private fun showSaveError() = _uiState.update {
    if (it.isGone) it
    else it.copy(isSaving = false, errorMsg = R.string.edit_task_error_save_failed)
  }

  /**
   * Tells whether the current user can edit [task] in this [Event], as decided by
   * [Event.canEditTask]. A non-member (kicked out) cannot edit, and is checked first since
   * [Event.roleOf] throws for them.
   *
   * @param task The task to edit, linked to this [Event].
   * @return `true` if the current user can edit [task], `false` otherwise.
   */
  private fun Event.allowsEditing(task: Task): Boolean =
      userId in roles && canEditTask(userId, task)

  /**
   * Reads the latest stored event of [task] and tells whether the current user can still edit it. A
   * cancellation resets [EditTaskUiState.isSaving] and is rethrown.
   *
   * @param task The task about to be saved.
   * @return `true` or `false` as [allowsEditing] decides, or `null` if the event could not be read
   *   (a failure, no answer within the save timeout, or an event that exists no more, which also
   *   sets [EditTaskUiState.isGone]).
   */
  private suspend fun canStillEdit(task: Task): Boolean? {
    return try {
      withTimeout(saveTimeoutMs) { eventsRepository.getEvent(task.eventId) }.allowsEditing(task)
    } catch (_: TimeoutCancellationException) {
      Log.e(TAG, "The event of task $taskId could not be read in time before saving")
      null
    } catch (e: CancellationException) {
      _uiState.update { it.copy(isSaving = false) }
      throw e
    } catch (e: NoSuchElementException) {
      markGone(e)
      null
    } catch (e: Exception) {
      Log.e(TAG, "The event of task $taskId could not be read before saving", e)
      null
    }
  }

  // A failed save may still have reached the server (for example a timeout): read the task back.
  private suspend fun isStored(newTask: Task, e: Exception): Boolean {
    Log.w(TAG, "Editing the task failed, checking whether it was stored", e)
    return try {
      withTimeout(saveTimeoutMs) { repository.getTask(taskId) } == newTask
    } catch (_: TimeoutCancellationException) {
      Log.e(TAG, "The task could not be checked in time")
      false
    } catch (e: CancellationException) {
      throw e
    } catch (gone: NoSuchElementException) {
      markGone(gone)
      false
    } catch (checkError: Exception) {
      Log.e(TAG, "The task could not be checked", checkError)
      false
    }
  }

  // The repositories throw NoSuchElementException for a task or an event that is not stored.
  private fun markGone(e: NoSuchElementException) {
    Log.w(TAG, "Task $taskId or its event exists no more", e)
    _uiState.update { it.copy(isLoading = false, isSaving = false, errorMsg = null, isGone = true) }
  }
}
