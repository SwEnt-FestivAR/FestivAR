// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.overview

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOG_TAG = "EventsOverviewViewModel"

/** Which [Event] items the overview shows, selected with the chips at the top of the screen. */
enum class EventsFilter {
  ONGOING,
  UPCOMING,
  PAST,
}

/**
 * Represents the UI state of the Events Overview screen.
 *
 * @property ongoingEvents The [Event] items taking place right now, the earliest started first.
 * @property upcomingEvents The [Event] items that have not started yet, the soonest first.
 * @property pastEvents The [Event] items that are closed or ended, the most recently ended first.
 * @property selectedFilter Which [Event] items are shown: [ongoingEvents], [upcomingEvents] or
 *   [pastEvents].
 * @property canCreateEvent Whether the user can create an [Event], so whether the screen shows the
 *   "Create" buttons. `false` for an anonymous account, which can only join an [Event].
 * @property isLoading Whether the [Event] items are currently being fetched.
 * @property errorMsg The string resource of the failed fetch, or `null` if there is no error. It
 *   stays until a fetch succeeds, so the screen can keep showing the error with a retry.
 */
data class EventsOverviewUIState(
    val ongoingEvents: List<Event> = emptyList(),
    val upcomingEvents: List<Event> = emptyList(),
    val pastEvents: List<Event> = emptyList(),
    val selectedFilter: EventsFilter = EventsFilter.ONGOING,
    val canCreateEvent: Boolean = true,
    val isLoading: Boolean = false,
    @StringRes val errorMsg: Int? = null,
) {
  /** The [Event] items selected by [selectedFilter]. */
  val shownEvents: List<Event>
    get() =
        when (selectedFilter) {
          EventsFilter.ONGOING -> ongoingEvents
          EventsFilter.UPCOMING -> upcomingEvents
          EventsFilter.PAST -> pastEvents
        }

  /**
   * Whether there is no [Event] at all, neither ongoing, upcoming nor past. Also `true` during the
   * first load, so the screen checks [isLoading] first to not flash its empty state.
   */
  val hasNoEvents: Boolean
    get() = ongoingEvents.isEmpty() && upcomingEvents.isEmpty() && pastEvents.isEmpty()
}

/**
 * ViewModel of the Events Overview screen.
 *
 * Manages the UI state by fetching the [Event] items of the signed-in user through the
 * [EventsRepository] of [dataRepository]. Nothing is fetched until [refreshUIState] is called: the
 * screen calls it each time it is shown. Until the first fetch, the UI state is already loading.
 *
 * @property dataRepository Gives the [EventsRepository] used to fetch the [Event] items.
 * @property uId The signed-in user unique identifier.
 * @property now Gives the current time, used to split ongoing, upcoming and past [Event] items.
 * @property isAnonymous Tells whether the signed-in user has an anonymous account, which cannot
 *   create an [Event]. Read again at each [refreshUIState], so that an account upgraded in the
 *   meantime gets back the "Create" buttons.
 */
class EventsOverviewViewModel(
    private val dataRepository: DataRepository,
    private val uId: String,
    private val now: () -> ZonedDateTime = ZonedDateTime::now,
    private val isAnonymous: () -> Boolean = { false },
) : ViewModel() {

  private val eventsRepository: EventsRepository = dataRepository.eventsRepository

  // Loading from the start: nothing is fetched until the screen calls refreshUIState on resume,
  // and until then the screen must show its progress indicator, not its empty state. Whether the
  // user can create an event is known right away, so it is already set.
  private val _uiState =
      MutableStateFlow(EventsOverviewUIState(isLoading = true, canCreateEvent = !isAnonymous()))
  val uiState: StateFlow<EventsOverviewUIState> = _uiState.asStateFlow()

  /** The fetch of the [Event] items in progress, cancelled when a newer one starts. */
  private var getEventsJob: Job? = null

  /**
   * Whether the filter is already chosen, by the user or by the first successful fetch of the
   * [Event] items. Until then, a successful fetch picks the default filter; afterwards a refresh
   * never overrides it.
   */
  private var isFilterChosen = false

  /** Selects which [Event] items are shown. */
  fun selectFilter(filter: EventsFilter) {
    isFilterChosen = true
    _uiState.update { it.copy(selectedFilter = filter) }
  }

  /**
   * Refreshes the UI state by fetching the [Event] items from the repository, e.g. when the screen
   * is shown again after an event was created or joined, or when the user retries. Also checks
   * again whether the user can create an [Event], e.g. after upgrading an anonymous account.
   */
  fun refreshUIState() {
    getEvents()
  }

  /**
   * Fetches the [Event] items of the signed-in user from the repository and updates the UI state.
   * Cancels the previous fetch, so that an older result never overwrites a newer one. A failure
   * keeps the [Event] items already shown and is logged, and the screen shows its own message,
   * never the text of the exception. The error stays until a fetch succeeds. Whether the user can
   * create an [Event] is updated before the fetch, so even when it fails.
   */
  private fun getEvents() {
    getEventsJob?.cancel()
    _uiState.update { it.copy(isLoading = true, canCreateEvent = !isAnonymous()) }
    getEventsJob = viewModelScope.launch {
      try {
        val events = eventsRepository.getEventsForUser(uId)
        // A newer fetch may have cancelled this one while the repository was fetching. A
        // repository that ignores cancellation still returns its events, so stop here before
        // these stale events reach the UI state.
        ensureActive()
        val currentTime = now()
        val (past, notPast) = events.partition { it.isPast(currentTime) }
        val (upcoming, ongoing) = notPast.partition { it.startDate.isAfter(currentTime) }
        val choosesFilter = !isFilterChosen
        isFilterChosen = true
        _uiState.update {
          it.copy(
              ongoingEvents = ongoing.sortedBy { event -> event.startDate },
              upcomingEvents = upcoming.sortedBy { event -> event.startDate },
              pastEvents = past.sortedByDescending { event -> event.endDate },
              selectedFilter =
                  if (choosesFilter) defaultFilter(ongoing, upcoming, past) else it.selectedFilter,
              isLoading = false,
              errorMsg = null,
          )
        }
      } catch (e: CancellationException) {
        // Cancelled by a newer fetch or because the ViewModel is cleared: not an error
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error loading the events of $uId", e)
        _uiState.update {
          it.copy(isLoading = false, errorMsg = R.string.events_overview_load_failed)
        }
      }
    }
  }

  /**
   * The filter shown after the first load: the first one with [Event] items among ongoing, upcoming
   * and past, or [EventsFilter.ONGOING] if there is none.
   */
  private fun defaultFilter(
      ongoing: List<Event>,
      upcoming: List<Event>,
      past: List<Event>,
  ): EventsFilter =
      when {
        ongoing.isNotEmpty() -> EventsFilter.ONGOING
        upcoming.isNotEmpty() -> EventsFilter.UPCOMING
        past.isNotEmpty() -> EventsFilter.PAST
        else -> EventsFilter.ONGOING
      }
}
