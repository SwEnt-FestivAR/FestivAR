// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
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
class EventMapViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val position = GeoPosition(46.52, 6.56)

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun event(location: Location?) =
      Event(
          eventId = "event-1",
          ownerId = "owner",
          title = "Festival",
          startDate = ZonedDateTime.now().plusDays(1),
          endDate = ZonedDateTime.now().plusDays(2),
          location = location,
      )

  private fun viewModelWith(eventsRepository: EventsRepository) =
      EventMapViewModel(
          DataRepositoryLocal(
              authRepository = FakeAuthRepository(),
              eventsRepository = eventsRepository,
          ),
          "event-1",
      )

  /** Breaks if the map takes the position of anything but the event it was asked for. */
  @Test
  fun theLocationIsThatOfTheEvent() = runTest {
    val other = event(Location("Elsewhere", GeoPosition(1.0, 2.0))).copy(eventId = "event-2")
    val viewModel =
        viewModelWith(EventsRepositoryLocal(listOf(event(Location("EPFL", position)), other)))

    viewModel.fetchLocation()
    advanceUntilIdle()

    assertEquals(EventMapUIState(isLoading = false, location = position), viewModel.uiState.value)
  }

  /**
   * Breaks if the screen shows its error before the event is loaded: no location yet is not none.
   */
  @Test
  fun theStateIsLoadingUntilTheEventArrives() = runTest {
    val gate = CompletableDeferred<Unit>()
    val local = EventsRepositoryLocal(listOf(event(Location("EPFL", position))))
    val viewModel =
        viewModelWith(
            object : EventsRepository by local {
              override suspend fun getEvent(eventId: String): Event {
                gate.await()
                return local.getEvent(eventId)
              }
            }
        )

    viewModel.fetchLocation()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isLoading)

    gate.complete(Unit)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
  }

  /** Breaks if an event without a location ends up with a made-up position. */
  @Test
  fun anEventWithoutLocationHasNothingToShow() = runTest {
    val viewModel = viewModelWith(EventsRepositoryLocal(listOf(event(null))))

    viewModel.fetchLocation()
    advanceUntilIdle()

    assertEquals(EventMapUIState(isLoading = false, location = null), viewModel.uiState.value)
  }

  /** Breaks if a failing load keeps the screen loading forever, or crashes the ViewModel. */
  @Test
  fun aFailingLoadEndsWithNothingToShow() = runTest {
    val viewModel =
        viewModelWith(
            object : EventsRepository by EventsRepositoryLocal() {
              override suspend fun getEvent(eventId: String): Event {
                throw IllegalStateException("fetch failed")
              }
            }
        )

    viewModel.fetchLocation()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.location)
  }

  /** Breaks if the ViewModel loads the event by itself, before the screen asks for it. */
  @Test
  fun nothingIsLoadedBeforeTheScreenAsks() = runTest {
    val viewModel = viewModelWith(EventsRepositoryLocal(listOf(event(Location("EPFL", position)))))

    advanceUntilIdle()

    assertEquals(EventMapUIState(), viewModel.uiState.value)
  }

  /** Breaks if a reload that fails clears the location shown, e.g. when the user is offline. */
  @Test
  fun aFailedReloadKeepsTheLocation() = runTest {
    val local = EventsRepositoryLocal(listOf(event(Location("EPFL", position))))
    var failing = false
    val viewModel =
        viewModelWith(
            object : EventsRepository by local {
              override suspend fun getEvent(eventId: String): Event {
                if (failing) throw IllegalStateException("fetch failed")
                return local.getEvent(eventId)
              }
            }
        )
    viewModel.fetchLocation()
    advanceUntilIdle()
    assertEquals(position, viewModel.uiState.value.location)

    failing = true
    viewModel.fetchLocation()
    advanceUntilIdle()

    assertEquals(position, viewModel.uiState.value.location)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /** Breaks if a reload that finds the event without a location keeps the old one. */
  @Test
  fun aReloadWithoutLocationClearsTheLocation() = runTest {
    val local = EventsRepositoryLocal(listOf(event(Location("EPFL", position))))
    var gone = false
    val viewModel =
        viewModelWith(
            object : EventsRepository by local {
              override suspend fun getEvent(eventId: String): Event =
                  if (gone) event(null) else local.getEvent(eventId)
            }
        )
    viewModel.fetchLocation()
    advanceUntilIdle()

    gone = true
    viewModel.fetchLocation()
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.location)
  }

  /** Breaks if a retry after a failure keeps showing the error instead of loading again. */
  @Test
  fun aRetryWithNothingToShowIsLoadingAgain() = runTest {
    val gate = CompletableDeferred<Unit>()
    val local = EventsRepositoryLocal(listOf(event(Location("EPFL", position))))
    var failing = true
    val viewModel =
        viewModelWith(
            object : EventsRepository by local {
              override suspend fun getEvent(eventId: String): Event {
                if (failing) throw IllegalStateException("fetch failed")
                gate.await()
                return local.getEvent(eventId)
              }
            }
        )
    viewModel.fetchLocation()
    advanceUntilIdle()
    assertEquals(EventMapUIState(isLoading = false, location = null), viewModel.uiState.value)

    failing = false
    viewModel.fetchLocation()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isLoading)

    gate.complete(Unit)
    advanceUntilIdle()
    assertEquals(EventMapUIState(isLoading = false, location = position), viewModel.uiState.value)
  }

  /** Breaks if a reload replaces the map being shown with a spinner until it answers. */
  @Test
  fun aReloadNeverHidesTheLocationShown() = runTest {
    val gate = CompletableDeferred<Unit>()
    val local = EventsRepositoryLocal(listOf(event(Location("EPFL", position))))
    var calls = 0
    val viewModel =
        viewModelWith(
            object : EventsRepository by local {
              override suspend fun getEvent(eventId: String): Event {
                if (calls++ > 0) gate.await()
                return local.getEvent(eventId)
              }
            }
        )
    viewModel.fetchLocation()
    advanceUntilIdle()

    viewModel.fetchLocation()
    advanceUntilIdle()

    assertEquals(EventMapUIState(isLoading = false, location = position), viewModel.uiState.value)
  }

  /** Breaks if a slow older load, finishing last, overwrites the result of the newer one. */
  @Test
  fun anOlderLoadNeverOverwritesANewerOne() = runTest {
    val first = CompletableDeferred<Unit>()
    val local = EventsRepositoryLocal(listOf(event(Location("EPFL", position))))
    var calls = 0
    val viewModel =
        viewModelWith(
            object : EventsRepository by local {
              override suspend fun getEvent(eventId: String): Event {
                if (calls++ == 0) {
                  first.await()
                  return event(Location("Old", GeoPosition(1.0, 2.0)))
                }
                return local.getEvent(eventId)
              }
            }
        )
    viewModel.fetchLocation()
    advanceUntilIdle()
    viewModel.fetchLocation()
    advanceUntilIdle()
    first.complete(Unit)
    advanceUntilIdle()

    assertEquals(position, viewModel.uiState.value.location)
  }

  /**
   * Breaks if a load that goes on in spite of its cancellation, and answers last, overwrites the
   * result of the newer one: the check after the load is the only thing that stops it.
   */
  @Test
  fun aLoadThatIgnoresItsCancellationNeverOverwritesANewerOne() = runTest {
    val first = CompletableDeferred<Unit>()
    val local = EventsRepositoryLocal(listOf(event(Location("EPFL", position))))
    var calls = 0
    val viewModel =
        viewModelWith(
            object : EventsRepository by local {
              override suspend fun getEvent(eventId: String): Event {
                if (calls++ == 0) {
                  withContext(NonCancellable) { first.await() }
                  return event(Location("Old", GeoPosition(1.0, 2.0)))
                }
                return local.getEvent(eventId)
              }
            }
        )
    viewModel.fetchLocation()
    advanceUntilIdle()
    viewModel.fetchLocation()
    advanceUntilIdle()
    first.complete(Unit)
    advanceUntilIdle()

    assertEquals(position, viewModel.uiState.value.location)
  }
}
