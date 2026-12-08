// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavHostController

/** Where the full-screen map of an event can go: back to where it was opened from. */
class EventMapNavigator(private val navController: NavHostController) {
  val onBack: () -> Unit = { navController.popBackStack() }
}
