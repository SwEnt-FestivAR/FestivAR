// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

/**
 * Where the create event screen can go: back to the overview, or to the event once it is saved.
 *
 * @param backStackEntry The form's own entry: both ways out run only while it is the current one.
 */
class CreateEventNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  /**
   * Pops back to the overview only while the form is the current entry, so a late back request does
   * not close the screen that is now on top of the form.
   */
  val onBack: () -> Unit = {
    whileCurrent { navController.popBackStack(AppScreens.EventsOverview.name, inclusive = false) }
  }

  /**
   * Opens the new event on top of the overview, so back from the event skips every form. Does
   * nothing when the form is no longer the current entry.
   */
  val onCreated: (eventId: String) -> Unit = { eventId ->
    whileCurrent {
      navController.navigate(AppScreens.eventDetails(eventId)) {
        popUpTo(AppScreens.EventsOverview.name)
      }
    }
  }

  /** Runs [action] only while the form is the current entry. */
  private fun whileCurrent(action: () -> Unit) {
    if (navController.currentBackStackEntry == backStackEntry) action()
  }
}
