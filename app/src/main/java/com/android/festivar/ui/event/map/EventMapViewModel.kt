// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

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

private const val LOG_TAG = "EventMapViewModel"

/**
 * UI state of the full-screen map of an event.
 *
 * @property isLoading true until the event is loaded or its loading failed, and again while a retry
 *   runs with nothing to show.
 * @property location where the event is, or null while loading, if the event has no location, or if
 *   it could not be loaded. Once [isLoading] is false, null means that there is nothing to show.
 */
data class EventMapUIState(val isLoading: Boolean = true, val location: GeoPosition? = null)

/**
 * Loads the event shown by the full-screen map, to give its location. Loading starts when the
 * screen calls [fetchLocation], each time it comes back to the foreground. A reload keeps the
 * location shown until its result, a reload with nothing to show is loading again, and a failed one
 * keeps the location already shown, or none if nothing was shown yet.
 *
 * @param dataRepository repository giving access to the events repository used to load the event.
 * @param eventId identifier of the event whose location the map shows.
 */
class EventMapViewModel(private val dataRepository: DataRepository, private val eventId: String) :
    ViewModel() {
  private val _uiState = MutableStateFlow(EventMapUIState())
  val uiState: StateFlow<EventMapUIState> = _uiState.asStateFlow()

  /** The load in progress, cancelled when a newer one starts so an older result never wins. */
  private var fetchJob: Job? = null

  /**
   * Loads [eventId] and updates the state with its location, or with none if the event has no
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
            dataRepository.eventsRepository.getEvent(eventId).location?.position
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            // A failure says nothing about the event, so the map already shown stays.
            Log.e(LOG_TAG, "Could not load the event $eventId", e)
            _uiState.value.location
          }
      ensureActive()
      _uiState.update { EventMapUIState(isLoading = false, location = location) }
    }
  }
}
