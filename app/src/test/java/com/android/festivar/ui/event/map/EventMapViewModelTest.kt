// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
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
  private val task = Task(taskId = "task-1", eventId = "event-1", title = "Bar", ownerId = "owner")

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

  /** The event with one task, and a visitor beside its owner. */
  private fun eventWithATask() =
      event(Location("EPFL", position))
          .copy(
              members = listOf(User("owner"), User("visitor")),
              roles = mapOf("owner" to Role.OWNER, "visitor" to Role.VISITOR),
              tasks = listOf(task),
          )

  private fun viewModelWith(eventsRepository: EventsRepository, userId: String = "owner") =
      EventMapViewModel(
          DataRepositoryLocal(
              authRepository = FakeAuthRepository(),
              eventsRepository = eventsRepository,
          ),
          "event-1",
          userId,
      )

  /** The state of a loaded event without any task, as seen by its owner. */
  private fun shown() = EventMapUIState(isLoading = false, location = position, canSeeTasks = true)

  /** Breaks if the map takes the position of anything but the event it was asked for. */
  @Test
  fun theLocationIsThatOfTheEvent() = runTest {
    val other = event(Location("Elsewhere", GeoPosition(1.0, 2.0))).copy(eventId = "event-2")
    val viewModel =
        viewModelWith(EventsRepositoryLocal(listOf(event(Location("EPFL", position)), other)))

    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(shown(), viewModel.uiState.value)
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

    viewModel.fetchEvent()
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

    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(EventMapUIState(isLoading = false, canSeeTasks = true), viewModel.uiState.value)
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

    viewModel.fetchEvent()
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
    viewModel.fetchEvent()
    advanceUntilIdle()
    assertEquals(position, viewModel.uiState.value.location)

    failing = true
    viewModel.fetchEvent()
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
    viewModel.fetchEvent()
    advanceUntilIdle()

    gone = true
    viewModel.fetchEvent()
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
    viewModel.fetchEvent()
    advanceUntilIdle()
    assertEquals(EventMapUIState(isLoading = false, location = null), viewModel.uiState.value)

    failing = false
    viewModel.fetchEvent()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isLoading)

    gate.complete(Unit)
    advanceUntilIdle()
    assertEquals(shown(), viewModel.uiState.value)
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
    viewModel.fetchEvent()
    advanceUntilIdle()

    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(shown(), viewModel.uiState.value)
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
    viewModel.fetchEvent()
    advanceUntilIdle()
    viewModel.fetchEvent()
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
    viewModel.fetchEvent()
    advanceUntilIdle()
    viewModel.fetchEvent()
    advanceUntilIdle()
    first.complete(Unit)
    advanceUntilIdle()

    assertEquals(position, viewModel.uiState.value.location)
  }

  /** Breaks if the tasks of the event are not given to a user who can see them. */
  @Test
  fun theTasksOfTheEventAreGivenToAUserWhoCanSeeThem() = runTest {
    val viewModel = viewModelWith(EventsRepositoryLocal(listOf(eventWithATask())))

    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(listOf(task), viewModel.uiState.value.tasks)
    assertTrue(viewModel.uiState.value.canSeeTasks)
  }

  /** Breaks if a visitor, whose role has no such permission, is said to see the tasks. */
  @Test
  fun aVisitorCannotSeeTheTasks() = runTest {
    val viewModel = viewModelWith(EventsRepositoryLocal(listOf(eventWithATask())), "visitor")

    viewModel.fetchEvent()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.canSeeTasks)
    assertEquals(position, viewModel.uiState.value.location)
  }

  /**
   * Breaks if a user who is not a member of the event sees its tasks, or loses the map: they have
   * no role to read.
   */
  @Test
  fun someoneWhoIsNotAMemberCannotSeeTheTasks() = runTest {
    val viewModel = viewModelWith(EventsRepositoryLocal(listOf(eventWithATask())), "stranger")

    viewModel.fetchEvent()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.canSeeTasks)
    assertEquals(position, viewModel.uiState.value.location)
  }

  /** Breaks if a failed reload removes the tasks already on the map. */
  @Test
  fun aFailedReloadKeepsTheTasks() = runTest {
    val local = EventsRepositoryLocal(listOf(eventWithATask()))
    var failing = false
    val viewModel =
        viewModelWith(
            object : EventsRepository by local {
              override suspend fun getEvent(eventId: String): Event {
                if (failing) throw IllegalStateException("offline")
                return local.getEvent(eventId)
              }
            }
        )
    viewModel.fetchEvent()
    advanceUntilIdle()

    failing = true
    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(listOf(task), viewModel.uiState.value.tasks)
    assertTrue(viewModel.uiState.value.canSeeTasks)
  }
}
