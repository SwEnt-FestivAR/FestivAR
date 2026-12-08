// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.map

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.map.geometry.GeoPosition
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOG_TAG = "TaskMapViewModel"

/**
 * UI state of the full-screen map of a task.
 *
 * @property isLoading true until the task is loaded or its loading failed, and again while a retry
 *   runs with nothing to show.
 * @property location where the task is, or null while loading, if the task has no location, or if
 *   it could not be loaded. Once [isLoading] is false, null means that there is nothing to show.
 */
data class TaskMapUIState(val isLoading: Boolean = true, val location: GeoPosition? = null)

/**
 * Loads the task shown by the full-screen map, to give its location. Loading starts when the screen
 * calls [fetchLocation], each time it comes back to the foreground. A reload keeps the location
 * shown until its result, a reload with nothing to show is loading again, and a failed one keeps
 * the location shown.
 *
 * @param dataRepository repository giving access to the tasks repository used to load the task.
 * @param taskId identifier of the task whose location the map shows.
 */
class TaskMapViewModel(private val dataRepository: DataRepository, private val taskId: String) :
    ViewModel() {
  private val _uiState = MutableStateFlow(TaskMapUIState())
  val uiState: StateFlow<TaskMapUIState> = _uiState.asStateFlow()

  /** The load in progress, cancelled when a newer one starts so an older result never wins. */
  private var fetchJob: Job? = null

  /**
   * Loads [taskId] and updates the state with its location, or with none if the task has no
   * location. If the load fails, the location already shown is kept (the user may be offline), and
   * there is none to show if nothing was shown yet. It cancels the previous load, and a cancelled
   * load changes nothing. While it runs, the state is loading unless a location is already shown,
   * so a reload never replaces the map with a spinner.
   */
  fun fetchLocation() {
    fetchJob?.cancel()
    _uiState.update { if (it.location == null) it.copy(isLoading = true) else it }
    fetchJob = viewModelScope.launch {
      val location =
          try {
            dataRepository.tasksRepository.getTask(taskId).location?.position
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            // A failure says nothing about the task, so the map already shown stays.
            Log.e(LOG_TAG, "Could not load the task $taskId", e)
            _uiState.value.location
          }
      ensureActive()
      _uiState.update { TaskMapUIState(isLoading = false, location = location) }
    }
  }
}
