// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

/**
 * Where the full-screen map of an event can go: back to where it was opened from, and on to the
 * details of one of its tasks.
 */
class EventMapNavigator(private val navController: NavHostController) {
  val onBack: () -> Unit = { navController.popBackStack() }

  val onOpenTask: (taskId: String) -> Unit = { taskId ->
    // Single top, so that a double tap does not open the details twice
    navController.navigate(AppScreens.taskDetails(taskId)) { launchSingleTop = true }
  }
}
