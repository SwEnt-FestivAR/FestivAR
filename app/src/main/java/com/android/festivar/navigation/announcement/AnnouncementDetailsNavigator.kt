// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.announcement

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

/**
 * Where the announcement details can go: back to what opened them, or to the edit.
 *
 * @param backStackEntry The details' own entry, the only one [onBack] may pop.
 */
class AnnouncementDetailsNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  // The arrow still takes taps during the exit transition, so only this entry may pop itself, and
  // only once
  val onBack: () -> Unit = {
    if (navController.currentBackStackEntry == backStackEntry) navController.popBackStack()
  }

  /** Opens the edit of the announcement, once even if the edit button is tapped twice. */
  val onEdit: (eventId: String, announcementId: String) -> Unit = { eventId, announcementId ->
    navController.navigate(AppScreens.editAnnouncement(eventId, announcementId)) {
      launchSingleTop = true
    }
  }
}
