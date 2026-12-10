// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController

/**
 * Where the full-screen maps of an event, its map and its position screen, can go: back to where
 * they were opened from.
 */
class EventMapsNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  // The map stays on screen while it leaves: a second tap must not close the details too.
  val onBack: () -> Unit = {
    if (navController.currentBackStackEntry == backStackEntry) navController.popBackStack()
  }
}
