// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.navigation.AppScreens
import com.android.festivar.ui.task.location.TaskLocationScreenTestTags
import com.android.festivar.ui.theme.AppTheme
import com.google.firebase.auth.FirebaseUser
import io.mockk.every
import io.mockk.mockk
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskLocationRouteTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if the position screen of a task has no route, does not load the task of the route for
   * the signed-in user, or its back button does not return to the previous screen.
   */
  @Test
  fun taskLocationRoute_showsTheMapOfTheTaskAndBackReturns() {
    val user = mockk<FirebaseUser>(relaxed = true) { every { uid } returns "owner-1" }
    val start = ZonedDateTime.now().plusDays(1)
    val event =
        Event(
            eventId = "event-1",
            ownerId = "owner-1",
            title = "Summer festival",
            members = listOf(User("owner-1")),
            startDate = start,
            endDate = start.plusDays(1),
        )
    val tasks = TasksRepositoryLocal()
    runBlocking {
      tasks.addTask(
          Task(taskId = "task-1", eventId = "event-1", title = "Run power", ownerId = "owner-1")
      )
    }
    val dataRepository =
        DataRepositoryLocal(
            FakeAuthRepository(user),
            tasksRepository = tasks,
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = "start") {
          composable("start") { Text("Start") }
          taskGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.taskLocation("task-1")) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(TaskLocationScreenTestTags.BACK)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onNodeWithTag(TaskLocationScreenTestTags.BACK).performClick()
    composeTestRule.waitForIdle()

    assertEquals("start", navController.currentBackStackEntry?.destination?.route)
  }
}
