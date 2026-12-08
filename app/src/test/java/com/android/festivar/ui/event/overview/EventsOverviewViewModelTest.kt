// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.overview

import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.user.User
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EventsOverviewViewModelTest {

  /**
   * An [EventsRepositoryLocal] serving [events]. It throws [error] on every fetch of the events of
   * a user while it is set, and records for which users they are fetched.
   */
  private class RecordingEventsRepository(
      events: List<Event> = listOf(),
      var error: Exception? = null,
      private val local: EventsRepository = EventsRepositoryLocal(events),
  ) : EventsRepository by local {
    val requestedUserIds = mutableListOf<String>()

    override suspend fun getEventsForUser(userId: String): List<Event> {
      requestedUserIds.add(userId)
      error?.let { throw it }
      return local.getEventsForUser(userId)
    }
  }

  /**
   * A repository whose fetches of the [Event] items of a user wait until the test completes them
   * with the [Event] items to return, so that the tests control the order in which concurrent
   * fetches end. If [ignoresCancellation], a fetch still returns its [Event] items once cancelled,
   * as a repository that does not check for cancellation would.
   */
  private class GatedEventsRepository(
      private val ignoresCancellation: Boolean = false,
      private val local: EventsRepository = EventsRepositoryLocal(),
  ) : EventsRepository by local {
    /** Every fetch started so far, the oldest first. */
    val fetches = mutableListOf<CompletableDeferred<List<Event>>>()

    override suspend fun getEventsForUser(userId: String): List<Event> {
      val fetch = CompletableDeferred<List<Event>>()
      fetches.add(fetch)
      return if (ignoresCancellation) withContext(NonCancellable) { fetch.await() }
      else fetch.await()
    }
  }

  private fun getDate(year: Int, month: Int, day: Int, hour: Int = 0): ZonedDateTime {
    return ZonedDateTime.of(year, month, day, hour, 0, 0, 0, ZoneId.of("Europe/Zurich"))
  }

  private val testDispatcher = StandardTestDispatcher()

  /** The fixed current time of every test: 17/10/2026 at 18:00. */
  private val now = getDate(2026, 10, 17, hour = 18)

  /** The signed-in user, member of every event but [eventWithoutSara]. */
  private val sara = User(uid = "u1", name = "Sara", surname = "Keller")

  private val ongoingEvent =
      Event(
          eventId = "0",
          ownerId = sara.uid,
          title = "Fête de l'Asso",
          description = "The yearly party of the association",
          members = listOf(sara),
          startDate = getDate(2026, 10, 17, hour = 16),
          endDate = getDate(2026, 10, 17, hour = 23),
          location = Location("Esplanade EPFL", GeoPosition(46.5191, 6.5668)),
      )

  private val upcomingEvent =
      Event(
          eventId = "1",
          ownerId = sara.uid,
          title = "Soirée Jazz",
          description = "A jazz concert at Satellite",
          members = listOf(sara),
          startDate = getDate(2026, 10, 19, hour = 20),
          endDate = getDate(2026, 10, 20, hour = 1),
          location = Location("Satellite", GeoPosition(46.5191, 6.5668)),
      )

  private val pastEvent =
      Event(
          eventId = "2",
          ownerId = sara.uid,
          title = "Balélec",
          description = "The EPFL music festival",
          members = listOf(sara),
          startDate = getDate(2026, 5, 8, hour = 17),
          endDate = getDate(2026, 5, 9, hour = 5),
          location = Location("EPFL", GeoPosition(46.5191, 6.5668)),
      )

  /** An event Sara is not a member of, so it is never shown to her. */
  private val eventWithoutSara =
      pastEvent.copy(
          eventId = "6",
          ownerId = "other-owner",
          title = "Satellite Quiz",
          members = listOf(User("other-owner")),
          roles = mapOf("other-owner" to Role.OWNER),
      )

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /**
   * Creates the ViewModel and, unless [shown] is `false`, refreshes it once, as the screen does
   * when it is shown. [isAnonymous] tells whether the user has an anonymous account.
   */
  private fun createViewModel(
      withRepository: EventsRepository,
      shown: Boolean = true,
      isAnonymous: () -> Boolean = { false },
  ): EventsOverviewViewModel {
    val viewModel =
        EventsOverviewViewModel(
            dataRepository =
                DataRepositoryLocal(FakeAuthRepository(), eventsRepository = withRepository),
            uId = sara.uid,
            now = { now },
            isAnonymous = isAnonymous,
        )
    if (shown) viewModel.refreshUIState()
    return viewModel
  }

  /**
   * Creates a ViewModel on [repository] and refreshes it while its first fetch is still pending.
   */
  private fun TestScope.refreshDuringTheFirstFetch(
      repository: GatedEventsRepository
  ): EventsOverviewViewModel {
    val viewModel = createViewModel(withRepository = repository)
    advanceUntilIdle()
    viewModel.refreshUIState()
    advanceUntilIdle()
    assertEquals(2, repository.fetches.size)
    return viewModel
  }

  /**
   * Breaks if events are fetched before the screen refreshes, or the state is not loading until
   * then.
   */
  @Test
  fun nothingIsFetchedUntilRefreshed() = runTest {
    val repository = RecordingEventsRepository(listOf(ongoingEvent))
    val viewModel = createViewModel(withRepository = repository, shown = false)
    advanceUntilIdle()

    assertTrue(repository.requestedUserIds.isEmpty())
    val state = viewModel.uiState.value
    assertTrue(state.isLoading)
    assertTrue(state.hasNoEvents)
    assertFalse(state.hasError)

    viewModel.refreshUIState()
    advanceUntilIdle()

    assertEquals(listOf(sara.uid), repository.requestedUserIds)
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(listOf(ongoingEvent), viewModel.uiState.value.ongoingEvents)
  }

  /** Breaks if the state stops loading before the events are fetched, or shows an error. */
  @Test
  fun isLoadingUntilEventsAreFetched() = runTest {
    val viewModel = createViewModel(RecordingEventsRepository(listOf(ongoingEvent)))
    assertTrue(viewModel.uiState.value.isLoading)

    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertFalse(viewModel.uiState.value.hasError)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if an event is not in the category of its dates: ongoing, upcoming or past. */
  @Test
  fun eventsAreSplitIntoOngoingUpcomingAndPast() = runTest {
    val repository = RecordingEventsRepository(listOf(pastEvent, upcomingEvent, ongoingEvent))
    val viewModel = createViewModel(withRepository = repository)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(listOf(ongoingEvent), state.ongoingEvents)
    assertEquals(listOf(upcomingEvent), state.upcomingEvents)
    assertEquals(listOf(pastEvent), state.pastEvents)
  }

  /**
   * Breaks if ongoing and upcoming events are not sorted by soonest start, or past ones by latest
   * end.
   */
  @Test
  fun eventsAreSortedInEachCategory() = runTest {
    val earlierOngoing = ongoingEvent.copy(eventId = "3", startDate = getDate(2026, 10, 16))
    val laterUpcoming =
        upcomingEvent.copy(
            eventId = "4",
            startDate = getDate(2026, 12, 1),
            endDate = getDate(2026, 12, 2),
        )
    val olderPast =
        pastEvent.copy(
            eventId = "5",
            startDate = getDate(2025, 5, 8),
            endDate = getDate(2025, 5, 9),
        )
    val repository =
        RecordingEventsRepository(
            listOf(
                ongoingEvent,
                earlierOngoing,
                laterUpcoming,
                upcomingEvent,
                olderPast,
                pastEvent,
            )
        )
    val viewModel = createViewModel(withRepository = repository)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(listOf(earlierOngoing, ongoingEvent), state.ongoingEvents)
    assertEquals(listOf(upcomingEvent, laterUpcoming), state.upcomingEvents)
    assertEquals(listOf(pastEvent, olderPast), state.pastEvents)
  }

  /** Breaks if past events are sorted by their start instead of their end. */
  @Test
  fun pastEventsAreSortedByTheirEnd() = runTest {
    val longPast =
        pastEvent.copy(
            eventId = "7",
            startDate = getDate(2026, 1, 1),
            endDate = getDate(2026, 9, 1),
        )
    val shortPast =
        pastEvent.copy(
            eventId = "8",
            startDate = getDate(2026, 5, 1),
            endDate = getDate(2026, 5, 2),
        )
    val viewModel = createViewModel(RecordingEventsRepository(listOf(shortPast, longPast)))
    advanceUntilIdle()

    assertEquals(listOf(longPast, shortPast), viewModel.uiState.value.pastEvents)
  }

  /** Breaks if a closed event that has not ended is not past, or not sorted by its end. */
  @Test
  fun closedEventIsPastEvenIfNotEnded() = runTest {
    val closedOngoing = ongoingEvent.copy(closed = true)
    val closedUpcoming = upcomingEvent.copy(closed = true)
    val viewModel =
        createViewModel(RecordingEventsRepository(listOf(closedOngoing, closedUpcoming)))
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertTrue(state.ongoingEvents.isEmpty())
    assertTrue(state.upcomingEvents.isEmpty())
    assertEquals(listOf(closedUpcoming, closedOngoing), state.pastEvents)
  }

  /** Breaks if an event ending right now is not past, or one starting right now is not ongoing. */
  @Test
  fun eventsAtTheCurrentTimeAreSplitCorrectly() = runTest {
    val endingNow = pastEvent.copy(startDate = getDate(2026, 10, 17, hour = 12), endDate = now)
    val startingNow =
        upcomingEvent.copy(startDate = now, endDate = getDate(2026, 10, 17, hour = 22))
    val viewModel = createViewModel(RecordingEventsRepository(listOf(endingNow, startingNow)))
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(listOf(startingNow), state.ongoingEvents)
    assertTrue(state.upcomingEvents.isEmpty())
    assertEquals(listOf(endingNow), state.pastEvents)
  }

  /** Breaks if the events are not fetched for the user's uid, or an event of others is shown. */
  @Test
  fun onlyTheEventsOfTheUserAreFetched() = runTest {
    val repository =
        RecordingEventsRepository(
            listOf(
                ongoingEvent,
                upcomingEvent,
                pastEvent,
                eventWithoutSara,
            )
        )
    val viewModel = createViewModel(withRepository = repository)
    advanceUntilIdle()

    assertEquals(listOf(sara.uid), repository.requestedUserIds)
    val state = viewModel.uiState.value
    assertEquals(listOf(ongoingEvent), state.ongoingEvents)
    assertEquals(listOf(upcomingEvent), state.upcomingEvents)
    assertEquals(listOf(pastEvent), state.pastEvents)
  }

  /**
   * Breaks if a failed fetch keeps loading, shows no error, or does not give the repository's
   * message as is.
   */
  @Test
  fun repositoryFailureSetsTheErrorAndItsCause() = runTest {
    mapOf(RuntimeException("Network down") to "Network down", NoSuchElementException() to null)
        .forEach { (error, cause) ->
          val viewModel = createViewModel(RecordingEventsRepository(error = error))
          advanceUntilIdle()

          val state = viewModel.uiState.value
          assertFalse(state.isLoading)
          assertTrue(state.hasError)
          assertEquals(cause, state.errorMsg)
          assertTrue(state.hasNoEvents)
        }
  }

  /** Breaks if a failed refresh loses the events shown or their filter. */
  @Test
  fun failedRefreshKeepsTheEventsShown() = runTest {
    val repository = RecordingEventsRepository(listOf(ongoingEvent, upcomingEvent))
    val viewModel = createViewModel(withRepository = repository)
    advanceUntilIdle()
    viewModel.selectFilter(EventsFilter.UPCOMING)

    repository.error = RuntimeException("Network down")
    viewModel.refreshUIState()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertTrue(state.hasError)
    assertEquals("Network down", state.errorMsg)
    assertEquals(listOf(ongoingEvent), state.ongoingEvents)
    assertEquals(EventsFilter.UPCOMING, state.selectedFilter)
    assertEquals(listOf(upcomingEvent), state.shownEvents)
  }

  /** Breaks if a retry clears the error while it loads, or after it fails too. */
  @Test
  fun errorStaysWhileRetrying() = runTest {
    val repository = RecordingEventsRepository(error = RuntimeException("Network down"))
    val viewModel = createViewModel(withRepository = repository)
    advanceUntilIdle()

    viewModel.refreshUIState()
    assertTrue(viewModel.uiState.value.isLoading)
    assertTrue(viewModel.uiState.value.hasError)
    assertEquals("Network down", viewModel.uiState.value.errorMsg)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertTrue(state.hasError)
    assertEquals("Network down", state.errorMsg)
    assertEquals(listOf(sara.uid, sara.uid), repository.requestedUserIds)
  }

  /** Breaks if ongoing is not the default filter, or a filter does not show its events. */
  @Test
  fun selectFilterChangesTheShownEvents() = runTest {
    val repository = RecordingEventsRepository(listOf(ongoingEvent, upcomingEvent, pastEvent))
    val viewModel = createViewModel(withRepository = repository)
    advanceUntilIdle()

    assertEquals(EventsFilter.ONGOING, viewModel.uiState.value.selectedFilter)
    assertEquals(listOf(ongoingEvent), viewModel.uiState.value.shownEvents)

    viewModel.selectFilter(EventsFilter.UPCOMING)
    assertEquals(EventsFilter.UPCOMING, viewModel.uiState.value.selectedFilter)
    assertEquals(listOf(upcomingEvent), viewModel.uiState.value.shownEvents)

    viewModel.selectFilter(EventsFilter.PAST)
    assertEquals(EventsFilter.PAST, viewModel.uiState.value.selectedFilter)
    assertEquals(listOf(pastEvent), viewModel.uiState.value.shownEvents)
  }

  /**
   * Breaks if a refresh does not fetch the user's new events, shows others' events, or resets the
   * filter.
   */
  @Test
  fun refreshFetchesNewEventsAndKeepsTheFilter() = runTest {
    val repository = RecordingEventsRepository(listOf(ongoingEvent))
    val viewModel = createViewModel(withRepository = repository)
    advanceUntilIdle()
    viewModel.selectFilter(EventsFilter.UPCOMING)
    assertTrue(viewModel.uiState.value.shownEvents.isEmpty())

    repository.addEvent(upcomingEvent)
    repository.addEvent(eventWithoutSara)
    viewModel.refreshUIState()
    assertTrue(viewModel.uiState.value.isLoading)
    advanceUntilIdle()

    assertEquals(listOf(sara.uid, sara.uid), repository.requestedUserIds)
    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertEquals(EventsFilter.UPCOMING, state.selectedFilter)
    assertEquals(listOf(upcomingEvent), state.shownEvents)
    assertTrue(state.pastEvents.isEmpty())
  }

  /**
   * Breaks if a successful refresh after a failure keeps the error, or does not select the filter.
   */
  @Test
  fun refreshAfterFailureShowsTheEventsWithoutErrorAndSelectsTheFilter() = runTest {
    val repository =
        RecordingEventsRepository(listOf(upcomingEvent), error = RuntimeException("Network down"))
    val viewModel = createViewModel(withRepository = repository)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.hasError)
    assertEquals(EventsFilter.ONGOING, viewModel.uiState.value.selectedFilter)

    repository.error = null
    viewModel.refreshUIState()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertFalse(state.hasError)
    assertNull(state.errorMsg)
    assertEquals(listOf(upcomingEvent), state.upcomingEvents)
    assertEquals(EventsFilter.UPCOMING, state.selectedFilter)
  }

  /**
   * Breaks if the first load does not select the first category with events, or ongoing when there
   * is none.
   */
  @Test
  fun firstLoadSelectsTheFirstCategoryWithEvents() = runTest {
    mapOf(
            listOf(ongoingEvent, upcomingEvent, pastEvent) to EventsFilter.ONGOING,
            listOf(upcomingEvent, pastEvent) to EventsFilter.UPCOMING,
            listOf(pastEvent) to EventsFilter.PAST,
            listOf<Event>() to EventsFilter.ONGOING,
        )
        .forEach { (events, filter) ->
          val viewModel = createViewModel(RecordingEventsRepository(events))
          advanceUntilIdle()
          assertEquals(filter, viewModel.uiState.value.selectedFilter)
        }
  }

  /** Breaks if a refresh changes the filter the first load selected. */
  @Test
  fun refreshKeepsTheFilterOfTheFirstLoad() = runTest {
    val repository = RecordingEventsRepository(listOf(pastEvent))
    val viewModel = createViewModel(withRepository = repository)
    advanceUntilIdle()
    assertEquals(EventsFilter.PAST, viewModel.uiState.value.selectedFilter)

    repository.addEvent(ongoingEvent)
    viewModel.refreshUIState()
    advanceUntilIdle()

    assertEquals(listOf(ongoingEvent), viewModel.uiState.value.ongoingEvents)
    assertEquals(EventsFilter.PAST, viewModel.uiState.value.selectedFilter)
  }

  /** Breaks if the first load overrides a filter the user selected before it ended. */
  @Test
  fun filterSelectedBeforeTheFirstLoadIsKept() = runTest {
    val repository = GatedEventsRepository()
    val viewModel = createViewModel(withRepository = repository)
    advanceUntilIdle()

    viewModel.selectFilter(EventsFilter.PAST)
    repository.fetches.single().complete(listOf(ongoingEvent))
    advanceUntilIdle()

    assertEquals(listOf(ongoingEvent), viewModel.uiState.value.ongoingEvents)
    assertEquals(EventsFilter.PAST, viewModel.uiState.value.selectedFilter)
  }

  /** Breaks if an older fetch ending after a newer one overwrites its events. */
  @Test
  fun olderFetchDoesNotOverwriteANewerOne() = runTest {
    val repository = GatedEventsRepository()
    val viewModel = refreshDuringTheFirstFetch(repository)
    val (olderFetch, newerFetch) = repository.fetches

    newerFetch.complete(listOf(upcomingEvent))
    advanceUntilIdle()
    olderFetch.complete(listOf(pastEvent))
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertEquals(listOf(upcomingEvent), state.upcomingEvents)
    assertTrue(state.pastEvents.isEmpty())
  }

  /** Breaks if the state stops loading when an older fetch ends before the latest one. */
  @Test
  fun isLoadingUntilTheLatestFetchEnds() = runTest {
    val repository = GatedEventsRepository()
    val viewModel = refreshDuringTheFirstFetch(repository)
    val (olderFetch, newerFetch) = repository.fetches

    olderFetch.complete(listOf(pastEvent))
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isLoading)
    assertTrue(viewModel.uiState.value.hasNoEvents)

    newerFetch.complete(listOf(upcomingEvent))
    advanceUntilIdle()
    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertEquals(listOf(upcomingEvent), state.upcomingEvents)
    assertTrue(state.pastEvents.isEmpty())
  }

  /** Breaks if a fetch cancelled by a newer refresh shows an error. */
  @Test
  fun cancelledFetchDoesNotShowAnError() = runTest {
    val repository = GatedEventsRepository()
    val viewModel = refreshDuringTheFirstFetch(repository)
    assertFalse(viewModel.uiState.value.hasError)
    assertTrue(viewModel.uiState.value.isLoading)

    repository.fetches.last().complete(listOf(ongoingEvent))
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.hasError)
    assertEquals(listOf(ongoingEvent), viewModel.uiState.value.ongoingEvents)
  }

  /**
   * Breaks if a cancelled fetch that still returns shows its events or an error, or ends the
   * loading.
   */
  @Test
  fun staleResultOfACancelledFetchIsDropped() = runTest {
    val repository = GatedEventsRepository(ignoresCancellation = true)
    val viewModel = refreshDuringTheFirstFetch(repository)
    val (olderFetch, newerFetch) = repository.fetches

    olderFetch.complete(listOf(pastEvent))
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isLoading)
    assertTrue(viewModel.uiState.value.hasNoEvents)
    assertFalse(viewModel.uiState.value.hasError)

    newerFetch.complete(listOf(upcomingEvent))
    advanceUntilIdle()
    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertFalse(state.hasError)
    assertEquals(listOf(upcomingEvent), state.upcomingEvents)
    assertTrue(state.pastEvents.isEmpty())
  }

  /**
   * Breaks if the state has no events while one category has an event, or has some when all are
   * empty.
   */
  @Test
  fun hasNoEventsOnlyWhenEveryCategoryIsEmpty() = runTest {
    val emptyViewModel = createViewModel(RecordingEventsRepository())
    advanceUntilIdle()
    assertTrue(emptyViewModel.uiState.value.hasNoEvents)

    // One event in a single category is enough, whichever the category
    listOf(ongoingEvent, upcomingEvent, pastEvent).forEach { event ->
      val viewModel = createViewModel(RecordingEventsRepository(listOf(event)))
      advanceUntilIdle()
      assertFalse(viewModel.uiState.value.hasNoEvents)
    }
  }

  /** Breaks if an anonymous account can create an event, before or after the first fetch. */
  @Test
  fun anonymousAccountCannotCreateAnEvent() = runTest {
    val viewModel =
        createViewModel(
            withRepository = RecordingEventsRepository(listOf(ongoingEvent)),
            shown = false,
            isAnonymous = { true },
        )
    assertFalse(viewModel.uiState.value.canCreateEvent)

    viewModel.refreshUIState()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.canCreateEvent)
  }

  /**
   * Breaks if an anonymous account upgraded in the meantime does not get back the creation of an
   * event at the next refresh, even when its fetch fails.
   */
  @Test
  fun upgradedAccountCanCreateAnEventAfterARefresh() = runTest {
    var isAnonymous = true
    val repository = RecordingEventsRepository(error = RuntimeException("Network error"))
    val viewModel = createViewModel(withRepository = repository, isAnonymous = { isAnonymous })
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.canCreateEvent)

    isAnonymous = false
    viewModel.refreshUIState()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.hasError)
    assertTrue(viewModel.uiState.value.canCreateEvent)
  }

  /** Breaks if the default clock does not split the events with the real time. */
  @Test
  fun defaultClockSplitsEventsWithTheRealTime() = runTest {
    val realNow = ZonedDateTime.now()
    val lastYear =
        pastEvent.copy(
            startDate = realNow.minusYears(1),
            endDate = realNow.minusYears(1).plusHours(5),
        )
    val nextYear =
        upcomingEvent.copy(
            startDate = realNow.plusYears(1),
            endDate = realNow.plusYears(1).plusHours(5),
        )
    val repository = RecordingEventsRepository(listOf(lastYear, nextYear))
    val viewModel =
        EventsOverviewViewModel(
            dataRepository =
                DataRepositoryLocal(FakeAuthRepository(), eventsRepository = repository),
            uId = sara.uid,
        )
    viewModel.refreshUIState()
    advanceUntilIdle()

    assertEquals(listOf(sara.uid), repository.requestedUserIds)
    val state = viewModel.uiState.value
    assertTrue(state.ongoingEvents.isEmpty())
    assertEquals(listOf(nextYear), state.upcomingEvents)
    assertEquals(listOf(lastYear), state.pastEvents)
  }
}
