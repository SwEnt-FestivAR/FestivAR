// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.navigation.NavHostController

/** Where the full-screen map of a task can go: back to where it was opened from. */
class TaskMapNavigator(private val navController: NavHostController) {
  val onBack: () -> Unit = { navController.popBackStack() }
}
