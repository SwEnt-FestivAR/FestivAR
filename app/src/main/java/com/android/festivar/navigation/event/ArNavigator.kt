// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController

/**
 * Navigation out of the AR view of an event.
 *
 * @param backStackEntry The AR view's own entry, the only one [onBack] may pop.
 */
class ArNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  /**
   * Goes back to the event. The arrow still takes taps during the exit transition, so only this
   * entry may pop itself, and only once: a second tap must not close the event details too.
   */
  val onBack: () -> Unit = {
    if (navController.currentBackStackEntry == backStackEntry) navController.popBackStack()
  }
}
