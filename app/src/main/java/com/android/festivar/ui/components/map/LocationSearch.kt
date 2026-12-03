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

  private val _query = MutableStateFlow("")

  /** The text of the field: what the user typed, or the name of the place chosen. */
  val query: StateFlow<String> = _query.asStateFlow()

  private var searchJob: Job? = null

  /**
   * Starts a search for [query] once the user stopped typing, and cancels the one of the previous
   * query. A blank [query] shows nothing. Editing the query forgets the chosen place, since the
   * text no longer names it.
   *
   * A [query] that differs from the current text only by spaces at its start or end starts no new
   * search: the chosen place, the results and the search in progress stay as they are, and
   * [LocationSearch.query] follows the new text. This covers a space added or removed at an end,
   * and a field that reports the same text twice (for instance when a character is refused because
   * of a length limit).
   *
   * The exception is a failed search: while the state is [LocationSearchState.Error], such a text
   * searches again. A field without a "Try again" button relies on it, since the user can then
   * retry by adding a space; a screen with the button calls [retry].
   */
  fun onQueryChange(query: String) {
    if (query.trim() == _query.value.trim() && _state.value !is LocationSearchState.Error) {
      // Update _query.value if the added/removed characters were leading or trailing whitespaces
      if (query != _query.value) _query.value = query
      return
    }
    _query.value = query
    searchJob?.cancel()
    _selected.value = null
    if (query.isBlank()) {
      _state.value = LocationSearchState.Idle
      return
    }
    startSearch(query, waitMillis = debounceMillis)
  }

  /**
   * Searches again for the text of the field, for the "Try again" button that goes with the
   * [LocationSearchState.Error] message. It does nothing in any other state, so a second tap while
   * the new search runs sends no second request. Unlike typing, it does not wait before starting
   * the search.
   */
  fun retry() {
    if (_state.value !is LocationSearchState.Error) return
    startSearch(_query.value, waitMillis = 0)
  }

  /** Searches for [query] after [waitMillis]: the pause for typing, none for a tap on a button. */
  private fun startSearch(query: String, waitMillis: Long) {
    _state.value = LocationSearchState.Searching
    searchJob = scope.launch {
      delay(waitMillis.milliseconds)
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
   * Chooses [location] from the results: the form reads its name and position from [selected], the
   * text of the field becomes the name of the place and the list closes.
   */
  fun select(location: Location) {
    searchJob?.cancel()
    _query.value = location.name
    _selected.value = location
    _state.value = LocationSearchState.Idle
  }

  /**
   * Called when the field loses the focus. A text that names no chosen place is not kept: the field
   * goes blank, the search in progress is cancelled and the list closes, so that what the form
   * holds is always a chosen place or nothing. A chosen place stays.
   */
  fun onFocusLost() {
    if (_selected.value != null) return
    searchJob?.cancel()
    _query.value = ""
    _state.value = LocationSearchState.Idle
  }

  private companion object {
    const val TAG = "LocationSearch"
    const val DEBOUNCE_MILLIS = 400L
  }
}
