// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import android.util.Log
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.LocationRepositoryProvider
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the location field of a form shows below what the user typed. */
sealed interface LocationSearchState {
  /** Nothing typed: no list is shown. */
  data object Idle : LocationSearchState

  /** A search is running. */
  data object Searching : LocationSearchState

  /**
   * The places found, the most relevant first.
   *
   * @property locations The places, never empty.
   * @throws IllegalArgumentException If [locations] is empty: use [NoResult] instead.
   */
  data class Results(val locations: List<Location>) : LocationSearchState {
    init {
      require(locations.isNotEmpty()) { "Use NoResult when no place is found." }
    }
  }

  /** The search worked but no place matches the query. */
  data object NoResult : LocationSearchState

  /** The search service could not be reached. */
  data object Error : LocationSearchState
}

/**
 * Turns what the user types into a list of places. The location fields of the create and edit forms
 * of events and tasks share it; each form ViewModel owns one.
 *
 * @param scope Where the searches run, usually the `viewModelScope`.
 * @param repository Where places are searched.
 * @param debounceMillis How long the user must stop typing before a search starts, so that a
 *   request is not sent for every key.
 */
class LocationSearch(
    private val scope: CoroutineScope,
    private val repository: LocationRepository = LocationRepositoryProvider.repository,
    private val debounceMillis: Long = DEBOUNCE_MILLIS,
) {
  private val _state = MutableStateFlow<LocationSearchState>(LocationSearchState.Idle)

  /** What to show for the query typed so far. */
  val state: StateFlow<LocationSearchState> = _state.asStateFlow()

  private val _selected = MutableStateFlow<Location?>(null)

  /** The place the user chose, `null` until one is chosen or after the query is edited. */
  val selected: StateFlow<Location?> = _selected.asStateFlow()

  private var searchJob: Job? = null

  /**
   * Starts a search for [query] once the user stopped typing, and cancels the one of the previous
   * query. A blank [query] shows nothing. Editing the query forgets the chosen place, since the
   * text no longer names it.
   */
  fun onQueryChange(query: String) {
    searchJob?.cancel()
    _selected.value = null
    if (query.isBlank()) {
      _state.value = LocationSearchState.Idle
      return
    }
    _state.value = LocationSearchState.Searching
    searchJob = scope.launch {
      delay(debounceMillis.milliseconds)
      // Only IOException is caught: it is what the repository documents for an unreachable
      // service, and a cancellation must keep propagating.
      _state.value =
          try {
            val found = repository.search(query)
            if (found.isEmpty()) LocationSearchState.NoResult
            else LocationSearchState.Results(found)
          } catch (e: IOException) {
            Log.e(TAG, "The search for a place failed", e)
            LocationSearchState.Error
          }
    }
  }

  /**
   * Chooses [location] from the results: the form reads its name and position from [selected] and
   * the list closes. The form sets the text of its field to the name itself, without calling
   * [onQueryChange], which would forget the choice.
   */
  fun select(location: Location) {
    searchJob?.cancel()
    _selected.value = location
    _state.value = LocationSearchState.Idle
  }

  private companion object {
    const val TAG = "LocationSearch"
    const val DEBOUNCE_MILLIS = 400L
  }
}
