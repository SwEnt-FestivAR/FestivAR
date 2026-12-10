// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

/**
 * Where the task details can go: back to whatever opened them, to the edit of the task, to the
 * full-screen map of the task, or to the screen which places it on the map.
 */
class TaskDetailsNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  /** Pops the details only while they are the current entry, so a double tap pops once. */
  val onBack: () -> Unit = {
    if (navController.currentBackStackEntry == backStackEntry) navController.popBackStack()
  }
  val onTaskDeleted: () -> Unit = { navController.popBackStack() }
  val onSignedOut: () -> Unit = {
    navController.navigate(AppScreens.Login.name) {
      popUpTo(navController.graph.id) { inclusive = true }
    }
  }

  /** Opens the edit of the task, once even if the edit button is tapped twice. */
  val onEdit: (taskId: String) -> Unit = { taskId ->
    navController.navigate(AppScreens.editTask(taskId)) { launchSingleTop = true }
  }

  /** Opens the full-screen map of the task, once even if the map card is tapped twice. */
  val onMapClicked: (taskId: String) -> Unit = { taskId ->
    navController.navigate(AppScreens.taskMap(taskId)) { launchSingleTop = true }
  }

  /** Opens the position screen of the task, once even if "Pin it" is tapped twice. */
  val onPinLocation: (taskId: String) -> Unit = { taskId ->
    navController.navigate(AppScreens.taskLocation(taskId)) { launchSingleTop = true }
  }
}
