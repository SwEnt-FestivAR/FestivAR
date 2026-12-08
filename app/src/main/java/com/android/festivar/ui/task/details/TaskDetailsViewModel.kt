// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.ui.task.details

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.canDeleteTask
import com.android.festivar.model.event.canEditTask
import com.android.festivar.model.event.canMarkTaskDone
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.user.User
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOG_TAG = "TaskDetailsViewModel"

/** The badge at the top of the Task details screen. */
enum class TaskStatus {
  /** Not done, and a place is left on it. */
  OPEN,

  /** Not done, and every place is held by someone else. */
  TAKEN,

  /** Not done, and the current user holds a place on it. */
  YOURS,

  /** The task is completed. */
  DONE,
}

/**
 * What the current user can do on the Task details screen, decided by their role in the event of
 * the task. A user who is not a member of the event, e.g. one kicked out since the screen was
 * opened, may do nothing.
 *
 * Each permission only says what the role allows, not whether the action can run now: the screen
 * reads the matching property of [TaskDetailsUiState] instead (e.g. [TaskDetailsUiState.canTake]),
 * which also checks the status of the task and that nothing is loading or saving.
 *
 * @property seeTaskPermission whether the role lets the user see the task. `true` until a load
 *   proves otherwise, so that the screen does not leave before the event is loaded or after a
 *   failed load. The screen leaves when it is `false`.
 * @property takePermission whether the role lets the user take a task; read through
 *   [TaskDetailsUiState.canTake]. `false` until loaded.
 * @property markDonePermission whether the user holds a place on the task and their role lets them
 *   mark it done; read through [TaskDetailsUiState.canMarkDone]. `false` until loaded.
 * @property editPermission whether the role lets the user edit the task; read through
 *   [TaskDetailsUiState.canEdit]. `false` until loaded.
 * @property deletePermission whether the role lets the user delete the task; read through
 *   [TaskDetailsUiState.canDelete]. `false` until loaded.
 * @property manageVoiceNotePermission whether the user may record, send and delete the voice note
 *   of the task: whoever may edit it; read through [canManageVoiceNote]. `false` until loaded.
 */
data class TaskDetailsPermissions(
    val seeTaskPermission: Boolean = true,
    val takePermission: Boolean = false,
    val markDonePermission: Boolean = false,
    val editPermission: Boolean = false,
    val deletePermission: Boolean = false,
    val manageVoiceNotePermission: Boolean = false,
)

/**
 * UI state of the Task details screen.
 *
 * @property currentUserId the uid of the signed-in user, to tell if [task] is [TaskStatus.YOURS].
 * @property task the task shown, or null until it is loaded (or if it could not be loaded, or the
 *   user may not see it).
 * @property isLoading true while the task is being loaded.
 * @property isUpdating true while an action is being saved, so a second tap does nothing. Actions
 *   are also disabled while [isLoading], so a reload cannot overwrite a saved change.
 * @property errorMsg the string resource of the last failure, or null.
 * @property ownerName the name of the owner of [task], who is credited with its voice note. Blank
 *   when the current user is the owner, when the task has no voice note, or if it is unknown.
 * @property showMarkDoneConfirmation true while asking for confirmation before marking the task
 *   done.
 * @property permissions what the current user can do on [task], updated by each load and save.
 */
data class TaskDetailsUiState(
    val currentUserId: String,
    val task: Task? = null,
    val isLoading: Boolean = true,
    val isUpdating: Boolean = false,
    @StringRes val errorMsg: Int? = null,
    val ownerName: String = "",
    val showMarkDoneConfirmation: Boolean = false,
    val permissions: TaskDetailsPermissions = TaskDetailsPermissions(),
) {
  /** The badge of [task], computed from it so the two cannot differ; null while [task] is null. */
  val status: TaskStatus?
    get() = task?.let {
      when {
        it.completed -> TaskStatus.DONE
        it.assignees.any { user -> user.uid == currentUserId } -> TaskStatus.YOURS
        it.assignees.size >= it.maxAssign -> TaskStatus.TAKEN
        else -> TaskStatus.OPEN
      }
    }

  /** The "Take" button of an [TaskStatus.OPEN] task, for a user whose role lets them take it. */
  val canTake: Boolean
    get() = status == TaskStatus.OPEN && permissions.takePermission && !isUpdating && !isLoading

  /** The "Give back" button of a [TaskStatus.YOURS] task. */
  val canGiveBack: Boolean
    get() = status == TaskStatus.YOURS && !isUpdating && !isLoading

  /** The "Mark done" button of a [TaskStatus.YOURS] task, for a user whose role allows it. */
  val canMarkDone: Boolean
    get() =
        status == TaskStatus.YOURS && permissions.markDonePermission && !isUpdating && !isLoading

  /** Whether the edit button is shown, as decided by the role of the user. */
  val canEdit: Boolean
    get() = permissions.editPermission

  /** Whether the delete button is shown, as decided by the role of the user. */
  val canDelete: Boolean
    get() = permissions.deletePermission

  /**
   * Whether the actions bar is shown at all: only for an open task the user may take, or their own.
   */
  val hasActions: Boolean
    get() = (status == TaskStatus.OPEN && permissions.takePermission) || status == TaskStatus.YOURS
}

/**
 * Holds the state of the Task details screen and applies its three actions: take the task, give it
 * back and mark it done. Each action saves its change through [dataRepository] and shows the task
 * only once saved. Taking and giving back read the task again, since the stored assignee is the
 * user's stored profile; marking done shows the completed task directly.
 *
 * It also gives the voice note of the task ([voiceNote]): everybody can play it, and only a user
 * who may edit the task can record, send and delete it.
 *
 * Nothing loads until [load] is called: the screen calls it on every resume, the first one
 * included, so a load at construction would read the task twice on open.
 *
 * @param taskId the task to show.
 * @param currentUser the signed-in user. The caller must pass it: this class does not check that
 *   someone is signed in.
 * @param dataRepository where the task is read and saved, and its event read for the
 *   [TaskDetailsPermissions] of the current user. Taking and giving back the task go through it, so
 *   the user's [User.tasksAssigned] and the task in its event change too.
 * @param voiceNoteServices what records, keeps and plays the voice note. Without it the section is
 *   read-only and the note cannot be played.
 */
class TaskDetailsViewModel(
    private val taskId: String,
    private val currentUser: User,
    private val dataRepository: DataRepository,
    voiceNoteServices: VoiceNoteServices? = null,
) : ViewModel() {
  private val repository: TasksRepository = dataRepository.tasksRepository
  private val eventsRepository: EventsRepository = dataRepository.eventsRepository

  private val _uiState = MutableStateFlow(TaskDetailsUiState(currentUserId = currentUser.uid))
  val uiState: StateFlow<TaskDetailsUiState> = _uiState.asStateFlow()

  /** The voice note of the task: the state of its section and the actions behind it. */
  val voiceNote =
      VoiceNoteController(
          scope = viewModelScope,
          host = TaskHost(),
          services = voiceNoteServices,
      )

  // isLoading starts true, so it cannot tell a running load from the initial state.
  private var loadJob: Job? = null

  /**
   * Loads the task and its event, and the permissions of the current user in it; on failure the
   * error is set and the version already shown, if any, stays shown with its permissions. A user
   * who may not see the task is not given it. A successful load clears a load error but keeps a
   * save error. Does nothing while an action is saving or another load is running.
   */
  fun load() {
    if (_uiState.value.isUpdating || loadJob?.isActive == true) return
    loadJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true) }
      try {
        val task = repository.getTask(taskId)
        val event = eventsRepository.getEvent(task.eventId)
        val permissions = permissionsIn(event, task)
        val ownerName = if (permissions.seeTaskPermission) ownerNameOf(task) else ""
        // Only a load error is cleared: a save error stays until the user dismisses it, even
        // when the task reloads on resume.
        _uiState.update {
          it.copy(
              task = task.takeIf { permissions.seeTaskPermission },
              permissions = permissions,
              ownerName = ownerName,
              isLoading = false,
              errorMsg = it.errorMsg.takeUnless { e -> e == R.string.task_details_load_failed },
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error loading task $taskId", e)
        _uiState.update { it.copy(isLoading = false, errorMsg = R.string.task_details_load_failed) }
      }
    }
  }

  /**
   * The permissions of the current user on [task] in [event]. A user who is not a member of [event]
   * gets none, not even to see the task.
   */
  private fun permissionsIn(event: Event, task: Task): TaskDetailsPermissions {
    val uid = currentUser.uid
    // roleOf throws for a non-member (e.g. kicked out meanwhile): they get no permission instead
    if (uid !in event.roles) return TaskDetailsPermissions(seeTaskPermission = false)
    val editPermission = event.canEditTask(uid, task)
    return TaskDetailsPermissions(
        seeTaskPermission = event.canAct(uid, Permission.CAN_SEE_TASK),
        takePermission = event.canAct(uid, Permission.CAN_TAKE_TASK),
        markDonePermission = event.canMarkTaskDone(uid, task),
        editPermission = editPermission,
        deletePermission = event.canDeleteTask(uid, task),
        manageVoiceNotePermission = editPermission,
    )
  }

  /**
   * The name of the owner of [task], read only when somebody else has to be credited with its voice
   * note. A name that cannot be read is blank: the task is shown all the same.
   */
  private suspend fun ownerNameOf(task: Task): String {
    if (task.voiceNote == null || task.ownerId == currentUser.uid) return ""
    return try {
      val owner = dataRepository.usersRepository.getUser(task.ownerId)
      "${owner.name} ${owner.surname}".trim()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(LOG_TAG, "Error loading the owner of task $taskId", e)
      ""
    }
  }

  /**
   * Adds the current user to the task's assignees, and the task to the user's [User.tasksAssigned]
   * and to its event. Does nothing unless [TaskDetailsUiState.canTake], and nothing is saved if the
   * latest role of the user no longer lets them take it.
   */
  fun take() =
      saveIf({ it.canTake }, stillAllowed = { it.takePermission }) {
        dataRepository.joinTask(taskId, currentUser.uid)
        repository.getTask(taskId)
      }

  /**
   * Removes the current user from the assignees, in the task and in its event, and the task from
   * the user's [User.tasksAssigned]. Does nothing unless the task is yours.
   */
  fun giveBack() =
      saveIf({ it.canGiveBack }) {
        dataRepository.quitTask(taskId, currentUser.uid)
        repository.getTask(taskId)
      }

  /**
   * Shows the confirmation dialog before completing the task. Does nothing unless the task is
   * yours.
   */
  fun requestMarkDone() {
    if (_uiState.value.canMarkDone) {
      _uiState.update { it.copy(showMarkDoneConfirmation = true) }
    }
  }

  /** Dismisses the mark done confirmation dialog without completing the task. */
  fun dismissMarkDoneConfirmation() {
    _uiState.update { it.copy(showMarkDoneConfirmation = false) }
  }

  /**
   * Completes the task. Does nothing unless the task is yours, and nothing is saved if the latest
   * role of the user no longer lets them mark it done or if the task changed since it was loaded.
   */
  fun markDone() {
    _uiState.update { it.copy(showMarkDoneConfirmation = false) }
    saveIf(
        allowed = { it.canMarkDone },
        stillAllowed = { it.markDonePermission },
        checkStale = true,
    ) {
      val completedTask = it.complete()
      repository.editTask(taskId, completedTask)
      completedTask
    }
  }

  /**
   * Deletes the task. Does nothing unless [TaskDetailsUiState.canDelete]. The permissions are read
   * again before deleting, as a role may have changed while the screen is open: if the latest role
   * no longer lets the user delete the task, nothing is deleted and the new permissions are shown.
   */
  fun deleteTask(onDeleted: () -> Unit = {}) {
    val before = _uiState.getAndUpdate {
      if (it.canDelete && !it.isLoading && !it.isUpdating) {
        it.copy(isUpdating = true, errorMsg = null)
      } else {
        it
      }
    }
    if (!before.canDelete || before.isLoading || before.isUpdating) return

    viewModelScope.launch {
      try {
        val latest = latestPermissions()
        if (!latest.deletePermission) {
          Log.w(LOG_TAG, "The current user can no longer delete task $taskId")
          _uiState.update { it.copy(permissions = latest, isUpdating = false) }
          return@launch
        }
        dataRepository.deleteTask(taskId)
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isUpdating = false) }
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error deleting task $taskId", e)
        _uiState.update {
          it.copy(isUpdating = false, errorMsg = R.string.task_details_save_failed)
        }
        return@launch
      }
      _uiState.update { it.copy(isUpdating = false) }
      onDeleted()
    }
  }

  /** Clears the error message. */
  fun clearError() = _uiState.update { it.copy(errorMsg = null) }

  /** Tells whether [this] task is equivalent to [other], ignoring users' task assignments. */
  private fun Task.isEquivalentTo(other: Task): Boolean {
    val cleanUsers = { users: List<User> ->
      users.map { it.copy(tasksAssigned = emptyList(), joinedEvents = emptyList()) }
    }
    return this.copy(assignees = cleanUsers(this.assignees)) ==
        other.copy(assignees = cleanUsers(other.assignees))
  }

  // editTask overwrites the whole task, so two users acting at once can lose a change:
  // https://github.com/SwEnt-FestivAR/FestivAR/issues/186
  // save stores the change and returns the task to show. When stillAllowed is given, it is checked
  // on the latest permissions before save: if it no longer holds, nothing is saved and the latest
  // permissions are shown.
  private fun saveIf(
      allowed: (TaskDetailsUiState) -> Boolean,
      stillAllowed: ((TaskDetailsPermissions) -> Boolean)? = null,
      checkStale: Boolean = false,
      save: suspend (Task) -> Task,
  ) {
    val task = startSaving(allowed) ?: return

    viewModelScope.launch {
      try {
        if (checkStale) {
          if (!checkStaleTask(stillAllowed, task)) return@launch
        } else if (stillAllowed != null) {
          val latest = latestPermissions()
          if (!stillAllowed(latest)) {
            Log.w(LOG_TAG, "The latest role of the current user no longer allows this on $taskId")
            finishSaving(null, permissions = latest)
            return@launch
          }
        }
        val saved = save(task)
        finishSaving(saved, permissions = permissionsAfterSave(saved))
      } catch (e: CancellationException) {
        finishSaving(null)
        throw e
      } catch (e: NoSuchElementException) {
        Log.e(LOG_TAG, "Task $taskId was deleted", e)
        finishSaving(
            null,
            failed = true,
            permissions = TaskDetailsPermissions(seeTaskPermission = false),
        )
      } catch (e: Exception) {
        handleSaveError(e)
      }
    }
  }

  private suspend fun checkStaleTask(
      stillAllowed: ((TaskDetailsPermissions) -> Boolean)?,
      task: Task,
  ): Boolean {
    val currentTask = repository.getTask(taskId)
    val event = eventsRepository.getEvent(currentTask.eventId)
    val permissions = permissionsIn(event, currentTask)
    if (stillAllowed?.invoke(permissions) == false) {
      Log.w(LOG_TAG, "The latest role of the current user no longer allows this on $taskId")
      finishSaving(null, permissions = permissions)
      return false
    }
    if (!currentTask.isEquivalentTo(task)) {
      Log.w(LOG_TAG, "Task $taskId changed since load")
      finishSaving(
          updated = currentTask.takeIf { permissions.seeTaskPermission },
          errorMsg = R.string.task_details_task_changed,
          permissions = permissions,
      )
      return false
    }
    return true
  }

  private suspend fun handleSaveError(e: Exception) {
    Log.e(LOG_TAG, "Error saving task $taskId", e)
    val latest =
        try {
          val currentTask = repository.getTask(taskId)
          val event = eventsRepository.getEvent(currentTask.eventId)
          currentTask to permissionsIn(event, currentTask)
        } catch (_: Exception) {
          null to null
        }
    finishSaving(
        updated = latest.first?.takeIf { latest.second?.seeTaskPermission == true },
        failed = true,
        permissions = latest.second,
    )
  }

  /**
   * Marks the state as updating if [allowed] and a task is shown, and returns that task; null if
   * the action must not run. Checking and setting `isUpdating` is one step, so two taps cannot both
   * start a save.
   */
  private fun startSaving(allowed: (TaskDetailsUiState) -> Boolean): Task? {
    val canRun = { state: TaskDetailsUiState -> allowed(state) && state.task != null }
    val before = _uiState.getAndUpdate {
      if (canRun(it)) it.copy(isUpdating = true, errorMsg = null) else it
    }
    return before.task?.takeIf { canRun(before) }
  }

  /**
   * The permissions of the current user on the latest stored task, in its latest stored event, read
   * at the tap so that a role changed while the screen is open is applied before anything is
   * written.
   *
   * @throws Exception If the task or its event cannot be read: the action then fails as a save.
   */
  private suspend fun latestPermissions(): TaskDetailsPermissions {
    val task = repository.getTask(taskId)
    return permissionsIn(eventsRepository.getEvent(task.eventId), task)
  }

  /**
   * The permissions of the current user on the [saved] task, in the latest stored event: taking the
   * task, for one, allows marking it done. Null if the event cannot be read, so that the saved task
   * is shown all the same with the permissions already shown.
   */
  private suspend fun permissionsAfterSave(saved: Task): TaskDetailsPermissions? =
      try {
        permissionsIn(eventsRepository.getEvent(saved.eventId), saved)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "Error loading the event of task $taskId", e)
        null
      }

  private fun finishSaving(
      updated: Task?,
      failed: Boolean = false,
      @StringRes errorMsg: Int? = null,
      permissions: TaskDetailsPermissions? = null,
  ) = _uiState.update { state ->
    val newPermissions = permissions ?: state.permissions
    val newTask = (updated ?: state.task)?.takeIf { newPermissions.seeTaskPermission }
    state.copy(
        task = newTask,
        permissions = newPermissions,
        isUpdating = false,
        errorMsg = errorMsg ?: if (failed) R.string.task_details_save_failed else state.errorMsg,
    )
  }

  override fun onCleared() = voiceNote.release()

  /** Lets the voice note save the task through the guard of the other actions. */
  private inner class TaskHost : VoiceNoteHost {
    override val state: StateFlow<TaskDetailsUiState>
      get() = uiState

    override fun startSaving(allowed: (TaskDetailsUiState) -> Boolean) =
        this@TaskDetailsViewModel.startSaving(allowed)

    override suspend fun saveTask(updated: Task) = repository.editTask(taskId, updated)

    override fun finishSaving(updated: Task?, failed: Boolean) =
        this@TaskDetailsViewModel.finishSaving(updated, failed)
  }
}
