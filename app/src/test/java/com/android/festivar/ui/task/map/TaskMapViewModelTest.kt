// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.map

import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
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
class TaskMapViewModelTest {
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

  private fun task(location: Location?) =
      Task(
          taskId = "task-1",
          eventId = "event-1",
          title = "Set up the stage",
          ownerId = "owner",
          location = location,
      )

  private fun repositoryWith(vararg tasks: Task) =
      TasksRepositoryLocal().also { repository ->
        runBlocking { tasks.forEach { repository.addTask(it) } }
      }

  private fun viewModelWith(tasksRepository: TasksRepository) =
      TaskMapViewModel(
          DataRepositoryLocal(
              authRepository = FakeAuthRepository(),
              tasksRepository = tasksRepository,
          ),
          "task-1",
      )

  /** Breaks if the map takes the position of anything but the task it was asked for. */
  @Test
  fun theLocationIsThatOfTheTask() = runTest {
    val other = task(Location("Elsewhere", GeoPosition(1.0, 2.0))).copy(taskId = "task-2")
    val viewModel = viewModelWith(repositoryWith(task(Location("EPFL", position)), other))

    viewModel.fetchLocation()
    advanceUntilIdle()

    assertEquals(TaskMapUIState(isLoading = false, location = position), viewModel.uiState.value)
  }

  /**
   * Breaks if the screen shows its error before the task is loaded: no location yet is not none.
   */
  @Test
  fun theStateIsLoadingUntilTheTaskArrives() = runTest {
    val gate = CompletableDeferred<Unit>()
    val local = repositoryWith(task(Location("EPFL", position)))
    val viewModel =
        viewModelWith(
            object : TasksRepository by local {
              override suspend fun getTask(taskId: String): Task {
                gate.await()
                return local.getTask(taskId)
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

  /** Breaks if a task without a location ends up with a made-up position. */
  @Test
  fun aTaskWithoutLocationHasNothingToShow() = runTest {
    val viewModel = viewModelWith(repositoryWith(task(null)))

    viewModel.fetchLocation()
    advanceUntilIdle()

    assertEquals(TaskMapUIState(isLoading = false, location = null), viewModel.uiState.value)
  }

  /** Breaks if a failing load keeps the screen loading forever, or crashes the ViewModel. */
  @Test
  fun aFailingLoadEndsWithNothingToShow() = runTest {
    val viewModel =
        viewModelWith(
            object : TasksRepository by TasksRepositoryLocal() {
              override suspend fun getTask(taskId: String): Task {
                throw IllegalStateException("fetch failed")
              }
            }
        )

    viewModel.fetchLocation()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.location)
  }

  /** Breaks if the ViewModel loads the task by itself, before the screen asks for it. */
  @Test
  fun nothingIsLoadedBeforeTheScreenAsks() = runTest {
    val viewModel = viewModelWith(repositoryWith(task(Location("EPFL", position))))

    advanceUntilIdle()

    assertEquals(TaskMapUIState(), viewModel.uiState.value)
  }

  /** Breaks if a reload that fails clears the location shown, e.g. when the user is offline. */
  @Test
  fun aFailedReloadKeepsTheLocation() = runTest {
    val local = repositoryWith(task(Location("EPFL", position)))
    var failing = false
    val viewModel =
        viewModelWith(
            object : TasksRepository by local {
              override suspend fun getTask(taskId: String): Task {
                if (failing) throw IllegalStateException("fetch failed")
                return local.getTask(taskId)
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

  /** Breaks if a reload that finds the task without a location keeps the old one. */
  @Test
  fun aReloadWithoutLocationClearsTheLocation() = runTest {
    val local = repositoryWith(task(Location("EPFL", position)))
    var gone = false
    val viewModel =
        viewModelWith(
            object : TasksRepository by local {
              override suspend fun getTask(taskId: String): Task =
                  if (gone) task(null) else local.getTask(taskId)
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
    val local = repositoryWith(task(Location("EPFL", position)))
    var failing = true
    val viewModel =
        viewModelWith(
            object : TasksRepository by local {
              override suspend fun getTask(taskId: String): Task {
                if (failing) throw IllegalStateException("fetch failed")
                gate.await()
                return local.getTask(taskId)
              }
            }
        )
    viewModel.fetchLocation()
    advanceUntilIdle()
    assertEquals(TaskMapUIState(isLoading = false, location = null), viewModel.uiState.value)

    failing = false
    viewModel.fetchLocation()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isLoading)

    gate.complete(Unit)
    advanceUntilIdle()
    assertEquals(TaskMapUIState(isLoading = false, location = position), viewModel.uiState.value)
  }

  /** Breaks if a reload replaces the map being shown with a spinner until it answers. */
  @Test
  fun aReloadNeverHidesTheLocationShown() = runTest {
    val gate = CompletableDeferred<Unit>()
    val local = repositoryWith(task(Location("EPFL", position)))
    var calls = 0
    val viewModel =
        viewModelWith(
            object : TasksRepository by local {
              override suspend fun getTask(taskId: String): Task {
                if (calls++ > 0) gate.await()
                return local.getTask(taskId)
              }
            }
        )
    viewModel.fetchLocation()
    advanceUntilIdle()

    viewModel.fetchLocation()
    advanceUntilIdle()

    assertEquals(TaskMapUIState(isLoading = false, location = position), viewModel.uiState.value)
  }

  /** Breaks if a slow older load, finishing last, overwrites the result of the newer one. */
  @Test
  fun anOlderLoadNeverOverwritesANewerOne() = runTest {
    val first = CompletableDeferred<Unit>()
    val local = repositoryWith(task(Location("EPFL", position)))
    var calls = 0
    val viewModel =
        viewModelWith(
            object : TasksRepository by local {
              override suspend fun getTask(taskId: String): Task {
                if (calls++ == 0) {
                  first.await()
                  return task(Location("Old", GeoPosition(1.0, 2.0)))
                }
                return local.getTask(taskId)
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
    val local = repositoryWith(task(Location("EPFL", position)))
    var calls = 0
    val viewModel =
        viewModelWith(
            object : TasksRepository by local {
              override suspend fun getTask(taskId: String): Task {
                if (calls++ == 0) {
                  withContext(NonCancellable) { first.await() }
                  return task(Location("Old", GeoPosition(1.0, 2.0)))
                }
                return local.getTask(taskId)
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
