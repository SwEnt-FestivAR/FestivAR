// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class TaskOverviewNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val navigator = TaskOverviewNavigator(navController)

  /** Breaks if back pops to a fixed route, which strands a user who came another way. */
  @Test
  fun backClickPopsBackStack() {
    navigator.onBack()

    verify { navController.popBackStack() }
  }

  /** Breaks if tapping a task does not open its details route. */
  @Test
  fun openTaskNavigatesToTaskDetails() {
    navigator.onOpenTask("task-123")

    verify { navController.navigate(AppScreens.taskDetails("task-123")) }
  }

  /** Breaks if Add task does not open the Create task route of that event. */
  @Test
  fun addTaskNavigatesToCreateTaskOfThatEvent() {
    navigator.onAddTask("e1")

    verify { navController.navigate(AppScreens.createTask("e1")) }
  }
}
