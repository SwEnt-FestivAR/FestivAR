// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOG_TAG = "EventMapViewModel"

/**
 * UI state of the full-screen map of an event.
 *
 * @property isLoading true until the event is loaded or its loading failed, and again while a retry
 *   runs with nothing to show.
 * @property location where the event is, or null while loading, if the event has no location, or if
 *   it could not be loaded. Once [isLoading] is false, null means that there is nothing to show.
 * @property tasks all the tasks of the event, with or without a location.
 * @property canSeeTasks whether the current user is allowed to see the [tasks].
 */
data class EventMapUIState(
    val isLoading: Boolean = true,
    val location: GeoPosition? = null,
    val tasks: List<Task> = emptyList(),
    val canSeeTasks: Boolean = false,
)

/**
 * Loads the event shown by the full-screen map, to give its location and its tasks. Loading starts
 * when the screen calls [fetchEvent], each time it comes back to the foreground. A reload keeps
 * what is shown until its result, a reload with nothing to show is loading again, and a failed one
 * keeps what is already shown, or nothing if nothing was shown yet.
 *
 * @param dataRepository repository giving access to the events repository used to load the event.
 * @param eventId identifier of the event whose location the map shows.
 * @param currentUserId identifier of the signed-in user, whose role in the event decides whether
 *   they see its tasks.
 */
class EventMapViewModel(
    private val dataRepository: DataRepository,
    private val eventId: String,
    private val currentUserId: String,
) : ViewModel() {
  private val _uiState = MutableStateFlow(EventMapUIState())
  val uiState: StateFlow<EventMapUIState> = _uiState.asStateFlow()

  /** The load in progress, cancelled when a newer one starts so an older result never wins. */
  private var fetchJob: Job? = null

  /**
   * Loads [eventId] and updates the state with its location, or with none if the event has no
   * location, and with its tasks. If the load fails, what is already shown is kept (the user may be
   * offline), and there is nothing to show if nothing was shown yet. It cancels the previous load,
   * and a cancelled load changes nothing. While it runs, the state is loading unless a location is
   * already shown, so a reload never replaces the map with a spinner.
   */
  fun fetchEvent() {
    fetchJob?.cancel()
    _uiState.update { if (it.location == null) it.copy(isLoading = true) else it }
    fetchJob = viewModelScope.launch {
      val loaded =
          try {
            stateOf(dataRepository.eventsRepository.getEvent(eventId))
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            // A failure says nothing about the event, so the map already shown stays.
            Log.e(LOG_TAG, "Could not load the event $eventId", e)
            _uiState.value.copy(isLoading = false)
          }
      ensureActive()
      _uiState.value = loaded
    }
  }

  private fun stateOf(event: Event) =
      EventMapUIState(
          isLoading = false,
          location = event.location?.position,
          tasks = event.tasks,
          // Someone who is no longer a member has no role, so no permission either
          canSeeTasks =
              currentUserId in event.roles && event.canAct(currentUserId, Permission.CAN_SEE_TASK),
      )
}
