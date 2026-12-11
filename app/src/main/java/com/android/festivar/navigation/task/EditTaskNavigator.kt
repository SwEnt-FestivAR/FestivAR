// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController

/** Key, in the saved state of the entry under the edit task form, set once the edit was saved. */
const val TASK_SAVED_KEY = "taskSaved"

/**
 * Where the edit task screen can go: back to the task details that opened it, whether the edit was
 * saved or not.
 *
 * @param backStackEntry The form's own entry, the only one [onBack] and [onSaved] may pop.
 */
class EditTaskNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  /**
   * Pops the form, only while it is the current entry: a second tap on the back arrow during the
   * exit transition, or a save that ends once the user has left, must not close the task details
   * under it too.
   */
  val onBack: () -> Unit = {
    if (navController.currentBackStackEntry == backStackEntry) navController.popBackStack()
  }

  /** Pops the form like [onBack], then tells the screen behind it that the task was saved. */
  val onSaved: () -> Unit = {
    if (navController.currentBackStackEntry == backStackEntry && navController.popBackStack()) {
      navController.currentBackStackEntry?.savedStateHandle?.set(TASK_SAVED_KEY, true)
    }
  }
}
