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
 * @property errorMsg the string resource of the last failed save or deletion, or null.
 * @property hasLoadError true when the latest load failed. It stays until a load succeeds, and the
 *   [task] already loaded is kept.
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
    val eventTitle: String = "",
    val showMarkDoneConfirmation: Boolean = false,
    val permissions: TaskDetailsPermissions = TaskDetailsPermissions(),
    val hasLoadError: Boolean = false,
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
 * only once saved. Each action first reads the latest stored task, and the screen leaves if it was
 * deleted. Taking and giving back also check it: if it changed so that the action no longer
 * applies, nothing is saved and its latest version is shown. They read the task again after saving,
 * since the stored assignee is the user's stored profile; marking done shows the completed task
 * directly.
 *
 * It also gives the voice note of the task ([voiceNote]): everybody can play it, and only a user
 * who may edit the task can record, send and delete it.
 *
 * Nothing loads until [load] is called: the screen calls it on every resume, the first one
 * included, and when the user reloads, so a load at construction would read the task twice on open.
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
   * Loads the task and its event, and the permissions of the current user in it; on failure
   * [TaskDetailsUiState.hasLoadError] is set and the version already shown, if any, stays shown
   * with its permissions. A user who may not see the task is not given it. A successful load clears
   * a load error but keeps a save error. Does nothing while an action is saving or another load is
   * running.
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
        // Only the load error is cleared: a save error stays until the user dismisses it, even
        // when the task reloads on resume.
        _uiState.update {
          it.copy(
              task = task.takeIf { permissions.seeTaskPermission },
              permissions = permissions,
              ownerName = ownerName,
              eventTitle = event.title,
              isLoading = false,
              hasLoadError = false,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error loading task $taskId", e)
        _uiState.update { it.copy(isLoading = false, hasLoadError = true) }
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
   * latest stored task is no longer open or the latest role of the user no longer lets them take
   * it.
   */
  fun take() =
      saveIf({ it.canTake }, stillAllowed = { it.takePermission }, stillStatus = TaskStatus.OPEN) {
        dataRepository.joinTask(taskId, currentUser.uid)
        repository.getTask(taskId)
      }

  /**
   * Removes the current user from the assignees, in the task and in its event, and the task from
   * the user's [User.tasksAssigned]. Does nothing unless the task is yours, and nothing is saved if
   * it is no longer yours in the latest stored task.
   */
  fun giveBack() =
      saveIf({ it.canGiveBack }, stillStatus = TaskStatus.YOURS) {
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
   * Completes the latest stored task, so that what others changed in the meantime is kept. Does
   * nothing unless the task is yours, nothing is saved if the latest role of the user no longer
   * lets them mark it done, and the screen leaves if the task was deleted. Offline, it is kept and
   * done again on reconnect, and shown at once.
   */
  fun markDone(stillAllowed: ((TaskDetailsPermissions) -> Boolean)? = { it.markDonePermission }) {
    _uiState.update { it.copy(showMarkDoneConfirmation = false) }
    saveIf(
        allowed = { it.canMarkDone },
        stillAllowed = stillAllowed,
        checkStale = true,
    ) {
      dataRepository.markTaskDone(taskId, currentUser.uid)
      repository.getTask(taskId)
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
        val latest = latestPermissions(repository.getTask(taskId))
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

  /** Clears the save error message. */
  fun clearError() = _uiState.update { it.copy(errorMsg = null) }

  /** Tells whether [this] task is equivalent to [other], ignoring assignee profile details. */
  private fun Task.isEquivalentTo(other: Task): Boolean {
    val clean = { t: Task -> t.copy(assignees = t.assignees.map { User(it.uid) }) }
    return clean(this) == clean(other)
  }

  // editTask overwrites the whole task, so two users acting at once can lose a change:
  // https://github.com/SwEnt-FestivAR/FestivAR/issues/186
  // save stores the change and returns the task to show. When checkStale is true, checkStaleTask
  // compares the latest stored task to what was loaded and checks permissions first. Otherwise,
  // when stillStatus or stillAllowed is given, latestTaskAllows checks them on the latest stored
  // task first: if the action no longer applies, nothing is saved.
  private fun saveIf(
      allowed: (TaskDetailsUiState) -> Boolean,
      stillAllowed: ((TaskDetailsPermissions) -> Boolean)? = null,
      checkStale: Boolean = false,
      stillStatus: TaskStatus? = null,
      save: suspend (Task) -> Task,
  ) {
    val task = startSaving(allowed) ?: return

    viewModelScope.launch {
      try {
        if (checkStale) {
          if (!checkStaleTask(stillAllowed, task)) return@launch
        } else if (!latestTaskAllows(stillStatus, stillAllowed)) return@launch

        // Every check passed: save the change, then show the saved task with its permissions.
        val saved = save(task)
        finishSaving(saved, permissions = latestPermissionsOrNull(saved))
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
    if (!currentTask.isEquivalentTo(task)) {
      Log.w(LOG_TAG, "Task $taskId changed since load")
      finishSaving(
          updated = currentTask.takeIf { permissions.seeTaskPermission },
          errorMsg = R.string.task_details_task_changed,
          permissions = permissions,
      )
      return false
    }
    if (stillAllowed?.invoke(permissions) == false) {
      Log.w(LOG_TAG, "The latest role of the current user no longer allows this on $taskId")
      finishSaving(null, permissions = permissions)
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
        } catch (e: CancellationException) {
          finishSaving(null)
          throw e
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
   * Reads the latest stored task once and checks that the action still applies on it. If the task
   * was deleted, the screen leaves. If [stillStatus] is given and the task no longer has that
   * badge, it is shown with a message saying that it changed. If [stillAllowed] is given and the
   * latest role of the user no longer allows the action, the latest task is shown with the latest
   * permissions, unless the user may no longer see it.
   *
   * @param stillStatus the badge the action needs, or null to not check it.
   * @param stillAllowed what the latest permissions must allow, or null to not check them.
   * @return true if the action may be saved; false if it was refused, the state already showing
   *   why.
   * @throws Exception If the task or its event cannot be read: the action then fails as a save.
   */
  private suspend fun latestTaskAllows(
      stillStatus: TaskStatus?,
      stillAllowed: ((TaskDetailsPermissions) -> Boolean)?,
  ): Boolean {
    if (stillStatus == null && stillAllowed == null) return true
    val latestTask = readLatestTaskOrLeave() ?: return false
    if (stillStatus != null && _uiState.value.copy(task = latestTask).status != stillStatus) {
      showChangedTask(latestTask)
      return false
    }
    if (stillAllowed == null) return true
    val latestPermissions = latestPermissions(latestTask)
    if (stillAllowed(latestPermissions)) return true
    Log.w(LOG_TAG, "The latest role of the current user no longer allows this on $taskId")
    _uiState.update {
      it.copy(
          task = latestTask.takeIf { latestPermissions.seeTaskPermission },
          permissions = latestPermissions,
          isUpdating = false,
      )
    }
    return false
  }

  /**
   * The task as it is stored now, or null if it was deleted meanwhile: it is then dropped and the
   * right to see it taken away, so that the screen leaves.
   *
   * @throws Exception If the task cannot be read for another reason: the action then fails as a
   *   save.
   */
  private suspend fun readLatestTaskOrLeave(): Task? =
      try {
        repository.getTask(taskId)
      } catch (e: NoSuchElementException) {
        Log.w(LOG_TAG, "Task $taskId was deleted meanwhile", e)
        _uiState.update {
          it.copy(
              task = null,
              permissions = TaskDetailsPermissions(seeTaskPermission = false),
              isUpdating = false,
          )
        }
        null
      }

  /**
   * Shows [latest], which changed so that the action no longer applies (e.g. done or full), with
   * the permissions of the user on it, and says that it changed, unless the user may no longer see
   * it. Nothing is saved.
   */
  private suspend fun showChangedTask(latest: Task) {
    Log.w(LOG_TAG, "Task $taskId changed meanwhile")
    val permissions = latestPermissionsOrNull(latest)
    _uiState.update {
      val shownPermissions = permissions ?: it.permissions
      it.copy(
          task = latest.takeIf { shownPermissions.seeTaskPermission },
          permissions = shownPermissions,
          isUpdating = false,
          errorMsg = R.string.task_details_task_changed,
      )
    }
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
   * The permissions of the current user on [task], in its latest stored event, read at the tap so
   * that a role changed while the screen is open is applied before anything is written.
   *
   * @param task the latest stored task, already read again by the caller.
   * @return the permissions of the current user on [task] in its latest event.
   * @throws Exception If the event cannot be read: the action then fails as a save, since the role
   *   cannot be checked.
   */
  private suspend fun latestPermissions(task: Task): TaskDetailsPermissions =
      permissionsIn(eventsRepository.getEvent(task.eventId), task)

  /**
   * The [latestPermissions] on [task], or null if its event cannot be read. Used to show a task
   * that is not written, or already written, so that a failed event read does not hide it: the
   * permissions already shown are kept instead. Taking the task, for one, allows marking it done.
   *
   * @param task the task to show: just saved, or read again because it changed meanwhile.
   * @return the permissions of the current user on [task] in its latest event, or null if that
   *   event cannot be read.
   */
  private suspend fun latestPermissionsOrNull(task: Task): TaskDetailsPermissions? =
      try {
        latestPermissions(task)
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
