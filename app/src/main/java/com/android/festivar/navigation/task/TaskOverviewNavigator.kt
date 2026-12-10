// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

/**
 * Where the task overview can go: back to whatever opened it, to a task, to the task creation of
 * the event.
 *
 * @param backStackEntry The overview's own entry: every action acts only while it is the current
 *   one, so a double tap acts once.
 */
class TaskOverviewNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  /** Pops the overview, so back works however the overview was reached. */
  val onBack: () -> Unit = { whileCurrent { navController.popBackStack() } }

  val onOpenTask: (taskId: String) -> Unit = { taskId ->
    whileCurrent { navController.navigate(AppScreens.taskDetails(taskId)) }
  }

  val onAddTask: (eventId: String) -> Unit = { eventId ->
    whileCurrent { navController.navigate(AppScreens.createTask(eventId)) }
  }

  /** Runs [action] only while the overview is the current entry. */
  private fun whileCurrent(action: () -> Unit) {
    if (navController.currentBackStackEntry == backStackEntry) action()
  }
}
