// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

/**
 * Where the create task screen can go: back to the task overview that opened it, or to the details
 * of the task it created.
 *
 * @param backStackEntry The form's own entry: [onBack] and [onTaskCreated] act only while it is the
 *   current one.
 * @param eventId The event of the new task, whose task overview opened the form.
 */
class CreateTaskNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
    private val eventId: String,
) {
  /**
   * Pops back to the task overview of the event, only while the form is the current entry: a double
   * tap pops once, and a form opened twice leaves no copy on screen.
   */
  val onBack: () -> Unit = {
    if (navController.currentBackStackEntry == backStackEntry) {
      navController.popBackStack(AppScreens.taskOverview(eventId), inclusive = false)
    }
  }

  /**
   * Opens the details of the created task on top of the task overview of the event, so back from
   * the details skips every form. Does nothing when the form is no longer the current entry.
   */
  val onTaskCreated: (taskId: String) -> Unit = { taskId ->
    if (navController.currentBackStackEntry == backStackEntry) {
      navController.navigate(AppScreens.taskDetails(taskId)) {
        popUpTo(AppScreens.taskOverview(eventId))
      }
    }
  }
}
