// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.map

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.ui.components.map.FestivarMapTestTags
import com.android.festivar.ui.components.map.FullScreenMapTestTags
import com.android.festivar.ui.components.map.MapStateScreenTestTags
import com.android.festivar.ui.theme.AppTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The stateful screen, with its ViewModel and a local repository. */
@RunWith(AndroidJUnit4::class)
class TaskMapScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var backCalls = 0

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

  private fun show(tasksRepository: TasksRepository) {
    val viewModel =
        TaskMapViewModel(
            DataRepositoryLocal(
                authRepository = FakeAuthRepository(),
                tasksRepository = tasksRepository,
            ),
            "task-1",
        )
    composeTestRule.setContent { AppTheme { TaskMapScreen(viewModel, onBack = { backCalls++ }) } }
  }

  private fun waitUntil(condition: () -> Boolean) =
      composeTestRule.waitUntil(timeoutMillis = 5_000, condition)

  private fun isOnScreen(tag: String) =
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

  /** Breaks if the screen does not load the task or does not show the map for its location. */
  @Test
  fun withALocation_showsTheMapAndTheBackButton() {
    show(repositoryWith(task(Location("EPFL", GeoPosition(46.52, 6.56)))))

    waitUntil { isOnScreen(FestivarMapTestTags.MAP) }

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertExists()
    assertEquals(0, backCalls)
  }

  /** Breaks if the back button of the screen does not call the back callback, once. */
  @Test
  fun backButton_callsOnBackOnce() {
    show(repositoryWith(task(Location("EPFL", GeoPosition(46.52, 6.56)))))
    waitUntil { isOnScreen(FullScreenMapTestTags.BACK_BUTTON) }

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /**
   * Breaks if the screen leaves by itself, or shows no explanation, for a task without a location.
   */
  @Test
  fun withoutALocation_explainsAndStays() {
    show(repositoryWith(task(null)))

    waitUntil { isOnScreen(MapStateScreenTestTags.ERROR) }

    assertEquals(0, backCalls)
    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertDoesNotExist()
  }

  /** Breaks if a failing load leaves the user on an empty screen, or leaves it without a word. */
  @Test
  fun whenTheTaskCannotBeLoaded_explainsAndStays() {
    show(
        object : TasksRepository by TasksRepositoryLocal() {
          override suspend fun getTask(taskId: String): Task {
            throw IllegalStateException("fetch failed")
          }
        }
    )

    waitUntil { isOnScreen(MapStateScreenTestTags.ERROR) }

    assertEquals(0, backCalls)
    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertDoesNotExist()
  }

  /** Breaks if the retry button does not load the task again, and show its map once it works. */
  @Test
  fun retry_loadsTheTaskAgain() {
    val local = repositoryWith(task(Location("EPFL", GeoPosition(46.52, 6.56))))
    var failing = true
    show(
        object : TasksRepository by local {
          override suspend fun getTask(taskId: String): Task {
            if (failing) throw IllegalStateException("fetch failed")
            return local.getTask(taskId)
          }
        }
    )
    waitUntil { isOnScreen(MapStateScreenTestTags.RETRY) }

    failing = false
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.RETRY).performClick()

    waitUntil { isOnScreen(FestivarMapTestTags.MAP) }
    assertEquals(0, backCalls)
  }

  /**
   * Breaks if the screen shows an error, or a map, before the task is loaded: there is no location
   * yet, which is not the same as having none.
   */
  @Test
  fun whileTheTaskLoads_showsTheSpinnerAndStays() {
    val gate = CompletableDeferred<Unit>()
    val local = repositoryWith(task(Location("EPFL", GeoPosition(46.52, 6.56))))
    show(
        object : TasksRepository by local {
          override suspend fun getTask(taskId: String): Task {
            gate.await()
            return local.getTask(taskId)
          }
        }
    )
    waitUntil { isOnScreen(MapStateScreenTestTags.LOADING) }

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertDoesNotExist()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.ERROR).assertDoesNotExist()
    assertEquals(0, backCalls)

    gate.complete(Unit)
    waitUntil { isOnScreen(FestivarMapTestTags.MAP) }
    assertEquals(0, backCalls)
  }
}
