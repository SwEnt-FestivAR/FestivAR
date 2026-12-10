// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.location

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.canEditTask
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.ui.components.map.LocationChoice
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val LOG_TAG = "TaskLocationViewModel"

private const val SAVE_TIMEOUT_MS = 15_000L

/**
 * UI state of the position screen of a task.
 *
 * @property choice The tapped position and the typed name.
 * @property cameraCenter Where the map starts, or null until the task is loaded.
 * @property isLoading True until the load ends, and again while a retry runs.
 * @property isSaving True while a save runs.
 * @property isSaved True once the place is stored; the screen then leaves.
 * @property canEdit False when the current user cannot edit the task, so the screen must leave.
 * @property errorMsg The string resource of the last failed save, or null.
 */
data class TaskLocationUiState(
    val choice: LocationChoice = LocationChoice(),
    val cameraCenter: GeoPosition? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val canEdit: Boolean = true,
    @StringRes val errorMsg: Int? = null,
) {
  /** Whether "Place here" can be pressed. */
  val canSave: Boolean
    get() = canEdit && choice.location != null && !isSaving && !isSaved
}

/**
 * Holds the state of the position screen of a task, where a member who can edit it (see
 * [Event.canEditTask]) chooses its place. The role is checked when loading and again when saving.
 *
 * @param taskId The task to place.
 * @param userId The uid of the signed-in user.
 * @param dataRepository Gives the tasks and events repositories.
 * @param saveTimeoutMs How long each step of a save may last before it is reported as failed.
 */
class TaskLocationViewModel(
    private val taskId: String,
    private val userId: String,
    dataRepository: DataRepository,
    private val saveTimeoutMs: Long = SAVE_TIMEOUT_MS,
) : ViewModel() {
  private val tasksRepository = dataRepository.tasksRepository
  private val eventsRepository = dataRepository.eventsRepository

  private val _uiState = MutableStateFlow(TaskLocationUiState())

  /** The state of the screen. */
  val uiState: StateFlow<TaskLocationUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  /**
   * Loads where the map starts: the location of the event of the task, or EPFL when it has none.
   * Does nothing once loaded or while a load runs, so a resume never moves the map. After a failure
   * it can be called again.
   */
  fun load() {
    if (loadJob?.isActive == true || _uiState.value.cameraCenter != null) return
    _uiState.update { it.copy(isLoading = true) }
    loadJob = viewModelScope.launch {
      try {
        val task = tasksRepository.getTask(taskId)
        val event = eventsRepository.getEvent(task.eventId)
        _uiState.update {
          if (event.allowsEditing(task)) {
            it.copy(cameraCenter = event.location?.position ?: EPFL_LOCATION, isLoading = false)
          } else {
            it.copy(canEdit = false, isLoading = false)
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Could not load the task $taskId or its event", e)
        _uiState.update { it.copy(isLoading = false) }
      }
    }
  }

  /** Puts the pin on [position]. Ignored while a save runs and once it has succeeded. */
  fun placeAt(position: GeoPosition) = edit { it.placeAt(position) }

  /** Names the place [name]. Ignored while a save runs and once it has succeeded. */
  fun rename(name: String) = edit { it.rename(name) }

  private fun edit(change: (LocationChoice) -> LocationChoice) = _uiState.update {
    if (it.isSaving || it.isSaved) it else it.copy(choice = change(it.choice))
  }

  /**
   * Stores the chosen place as the location of the task. Does nothing unless
   * [TaskLocationUiState.canSave]. Only the location of the latest stored task changes. A user who
   * can no longer edit the task writes nothing and [TaskLocationUiState.canEdit] becomes false.
   */
  fun save() {
    val state = _uiState.value
    val location = state.choice.location
    if (!state.canSave || location == null) return
    _uiState.update { it.copy(isSaving = true, errorMsg = null) }
    viewModelScope.launch {
      try {
        val task = withTimeout(saveTimeoutMs.milliseconds) { tasksRepository.getTask(taskId) }
        val event =
            withTimeout(saveTimeoutMs.milliseconds) { eventsRepository.getEvent(task.eventId) }
        // editTask overwrites the whole task, so a take or a completion saved by someone else
        // between the read above and the write can be lost:
        // https://github.com/SwEnt-FestivAR/FestivAR/issues/186
        if (!event.allowsEditing(task)) {
          Log.w(LOG_TAG, "The current user can no longer edit task $taskId")
          _uiState.update { it.copy(isSaving = false, canEdit = false) }
        } else if (store(task.copy(location = location))) {
          _uiState.update { it.copy(isSaving = false, isSaved = true) }
        } else {
          showSaveError()
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(LOG_TAG, "The task $taskId could not be read in time before saving", e)
        showSaveError()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "The task $taskId could not be read before saving", e)
        showSaveError()
      }
    }
  }

  /**
   * Writes [newTask]. A write that fails or gives no answer in time may still have reached the
   * server, so the task is then read back.
   *
   * @return Whether the repository holds [newTask].
   */
  private suspend fun store(newTask: Task): Boolean =
      try {
        withTimeout(saveTimeoutMs.milliseconds) { tasksRepository.editTask(taskId, newTask) }
        true
      } catch (e: TimeoutCancellationException) {
        isStored(newTask, e)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        isStored(newTask, e)
      }

  private suspend fun isStored(newTask: Task, failure: Exception): Boolean {
    Log.w(LOG_TAG, "Placing the task failed, checking whether it was stored", failure)
    return try {
      withTimeout(saveTimeoutMs.milliseconds) { tasksRepository.getTask(taskId) } == newTask
    } catch (e: TimeoutCancellationException) {
      Log.e(LOG_TAG, "The task could not be checked in time", e)
      false
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(LOG_TAG, "The task could not be checked", e)
      false
    }
  }

  private fun showSaveError() = _uiState.update {
    it.copy(isSaving = false, errorMsg = R.string.task_location_save_failed)
  }

  // A non-member (kicked out) is checked first, since canEditTask throws for them.
  private fun Event.allowsEditing(task: Task): Boolean =
      userId in roles && canEditTask(userId, task)
}
