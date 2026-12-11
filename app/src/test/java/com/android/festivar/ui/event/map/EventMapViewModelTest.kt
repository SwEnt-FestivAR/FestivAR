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

  /** A task of the event with a location, assigned to the [assignees]. */
  private fun placedTask(id: String, vararg assignees: String, completed: Boolean = false) =
      task.copy(
          taskId = id,
          location = Location(id, position),
          maxAssign = 2,
          assignees = assignees.map { User(it) },
          completed = completed,
      )

  /** The event whose tasks differ in what each chip keeps, one of them without a location. */
  private fun eventWithTasksToFilter() =
      eventWithATask()
          .copy(
              tasks =
                  listOf(
                      placedTask("free"),
                      placedTask("mine", "owner"),
                      placedTask("full", "visitor", "other"),
                      placedTask("done", "owner", completed = true),
                      task.copy(taskId = "unplaced", assignees = listOf(User("owner"))),
                  )
          )

  private fun EventMapViewModel.shownTaskIds() = uiState.value.taskPins().map { it.taskId }

  private fun TestScope.loadedViewModel(
      eventsRepository: EventsRepository = EventsRepositoryLocal(listOf(eventWithTasksToFilter()))
  ): EventMapViewModel {
    val viewModel = viewModelWith(eventsRepository)
    viewModel.fetchEvent()
    advanceUntilIdle()
    return viewModel
  }

  /** Breaks if the map does not open with every task that has a location, under "All". */
  @Test
  fun allIsSelectedAtFirst() = runTest {
    val viewModel = loadedViewModel()

    assertEquals(EventMapFilter.ALL, viewModel.uiState.value.filter)
    assertEquals(listOf("free", "mine", "full", "done"), viewModel.shownTaskIds())
  }

  /** Breaks if "Open" keeps a completed task, a full one or one without a location. */
  @Test
  fun openKeepsTheTasksThatCanStillBeTaken() = runTest {
    val viewModel = loadedViewModel()

    viewModel.selectFilter(EventMapFilter.OPEN)

    assertEquals(listOf("free", "mine"), viewModel.shownTaskIds())
  }

  /** Breaks if "My tasks" keeps the task of someone else, or one without a location. */
  @Test
  fun myTasksKeepsTheTasksAssignedToTheUser() = runTest {
    val viewModel = loadedViewModel()

    viewModel.selectFilter(EventMapFilter.MINE)

    assertEquals(listOf("mine", "done"), viewModel.shownTaskIds())
  }

  /** Breaks if going back to "All" leaves out a task that another chip had hidden. */
  @Test
  fun selectingAllAgainKeepsEveryTask() = runTest {
    val viewModel = loadedViewModel()
    viewModel.selectFilter(EventMapFilter.MINE)

    viewModel.selectFilter(EventMapFilter.ALL)

    assertEquals(listOf("free", "mine", "full", "done"), viewModel.shownTaskIds())
  }

  /** Breaks if a user who cannot see the tasks gets their pins. */
  @Test
  fun withoutThePermissionToSeeTasks_thereIsNoPin() = runTest {
    val viewModel =
        viewModelWith(EventsRepositoryLocal(listOf(eventWithTasksToFilter())), "visitor")

    viewModel.fetchEvent()
    advanceUntilIdle()

    assertTrue(viewModel.shownTaskIds().isEmpty())
  }

  /** Breaks if coming back to the screen resets the selected chip. */
  @Test
  fun aReloadKeepsTheSelectedChip() = runTest {
    val viewModel = loadedViewModel()
    viewModel.selectFilter(EventMapFilter.MINE)

    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(EventMapFilter.MINE, viewModel.uiState.value.filter)
  }

  /** Breaks if a load puts back the chip that was selected when it started. */
  @Test
  fun aChipSelectedDuringAReloadStaysSelected() = runTest {
    val gate = CompletableDeferred<Unit>()
    val local = EventsRepositoryLocal(listOf(eventWithTasksToFilter()))
    var calls = 0
    val viewModel =
        loadedViewModel(
            object : EventsRepository by local {
              override suspend fun getEvent(eventId: String): Event {
                if (calls++ > 0) gate.await()
                return local.getEvent(eventId)
              }
            }
        )
    viewModel.fetchEvent()
    advanceUntilIdle()

    viewModel.selectFilter(EventMapFilter.OPEN)
    gate.complete(Unit)
    advanceUntilIdle()

    assertEquals(EventMapFilter.OPEN, viewModel.uiState.value.filter)
  }

  /**
   * Breaks if an older load that fails after its cancellation ends the loading of the newer one,
   * which would show the error while the event is still loading.
   */
  @Test
  fun anOlderFailureNeverEndsANewerLoad() = runTest {
    val first = CompletableDeferred<Unit>()
    val second = CompletableDeferred<Unit>()
    var calls = 0
    val viewModel =
        viewModelWith(
            object : EventsRepository by EventsRepositoryLocal() {
              override suspend fun getEvent(eventId: String): Event {
                if (calls++ == 0) {
                  withContext(NonCancellable) { first.await() }
                  throw IllegalStateException("fetch failed")
                }
                second.await()
                return event(null)
              }
            }
        )
    viewModel.fetchEvent()
    advanceUntilIdle()
    viewModel.fetchEvent()
    advanceUntilIdle()

    first.complete(Unit)
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isLoading)
  }

  /** A task with a location, as only those have a pin. */
  private val placed = task.copy(location = Location("Bar", position))

  private fun loadedViewModel(
      repository: EventsRepository,
      userId: String = "owner",
  ): EventMapViewModel = viewModelWith(repository, userId).also { it.fetchEvent() }

  private fun repositoryWithAPlacedTask() =
      EventsRepositoryLocal(listOf(eventWithATask().copy(tasks = listOf(placed))))

  /** Breaks if tapping a pin does not give the sheet its tasks, or keeps those of the last pin. */
  @Test
  fun selectingTheTasksOfAPinReplacesTheSelection() = runTest {
    val other = placed.copy(taskId = "task-2")
    val viewModel =
        loadedViewModel(
            EventsRepositoryLocal(listOf(eventWithATask().copy(tasks = listOf(placed, other))))
        )
    advanceUntilIdle()

    viewModel.selectTasks(setOf("task-1", "task-2"))
    assertEquals(listOf(placed, other), viewModel.uiState.value.selectedTasks)

    viewModel.selectTasks(setOf("task-2"))
    assertEquals(listOf(other), viewModel.uiState.value.selectedTasks)
  }

  /** Breaks if a tap on the map does not close the sheet. */
  @Test
  fun clearingTheSelectionLeavesNoTaskToList() = runTest {
    val viewModel = loadedViewModel(repositoryWithAPlacedTask())
    advanceUntilIdle()
    viewModel.selectTasks(setOf("task-1"))

    viewModel.clearSelection()

    assertTrue(viewModel.uiState.value.selectedTasks.isEmpty())
  }

  /** Breaks if the sheet keeps the old title of a task after a reload. */
  @Test
  fun aReloadRefreshesTheSelectedTasks() = runTest {
    val local = repositoryWithAPlacedTask()
    val viewModel = loadedViewModel(local)
    advanceUntilIdle()
    viewModel.selectTasks(setOf("task-1"))

    val renamed = placed.copy(title = "Cocktail bar")
    local.editEvent("event-1", eventWithATask().copy(tasks = listOf(renamed)))
    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(listOf(renamed), viewModel.uiState.value.selectedTasks)
  }

  /** Breaks if choosing another chip leaves the sheet open on pins that are drawn anew. */
  @Test
  fun anotherChipClosesTheSheetAndTheSameOneDoesNot() = runTest {
    val viewModel = loadedViewModel(repositoryWithAPlacedTask())
    advanceUntilIdle()
    viewModel.selectTasks(setOf("task-1"))

    viewModel.selectFilter(EventMapFilter.ALL)
    assertEquals(listOf(placed), viewModel.uiState.value.selectedTasks)

    viewModel.selectFilter(EventMapFilter.OPEN)
    viewModel.selectFilter(EventMapFilter.ALL)
    assertTrue(viewModel.uiState.value.selectedTasks.isEmpty())
  }

  /** Breaks if the sheet lists tasks to a user who cannot see them. */
  @Test
  fun aUserWhoCannotSeeTheTasksHasNoSelectedTask() = runTest {
    val viewModel = loadedViewModel(repositoryWithAPlacedTask(), userId = "visitor")
    advanceUntilIdle()

    viewModel.selectTasks(setOf("task-1"))

    assertTrue(viewModel.uiState.value.selectedTasks.isEmpty())
  }
}
