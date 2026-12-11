// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

/**
 * Where the full-screen maps of an event, its map and its position screen, can go: back to where
 * they were opened from, and from the map on to the details of one of its tasks.
 */
class EventMapsNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  // The map stays on screen while it leaves: a second tap must not close the details too.
  val onBack: () -> Unit = {
    if (navController.currentBackStackEntry == backStackEntry) navController.popBackStack()
  }

  val onOpenTask: (taskId: String) -> Unit = { taskId ->
    // Single top, so that a double tap does not open the details twice
    navController.navigate(AppScreens.taskDetails(taskId)) { launchSingleTop = true }
  }
}
