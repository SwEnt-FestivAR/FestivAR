// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.announcement

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

/**
 * Navigation out of the announcement feed.
 *
 * @param backStackEntry The feed's own entry, the only one [onBack] may pop.
 */
class AnnouncementFeedNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  // The arrow still takes taps during the exit transition, so only this entry may pop itself, and
  // only once
  val onBack: () -> Unit = {
    if (navController.currentBackStackEntry == backStackEntry) navController.popBackStack()
  }

  /** Opens announcement creation only while this feed is the current destination. */
  val onAddAnnouncement: (String) -> Unit = { eventId ->
    if (navController.currentBackStackEntry == backStackEntry) {
      navController.navigate(AppScreens.createAnnouncement(eventId))
    }
  }

  /** Opens an announcement only while this feed is the current destination. */
  val onSelectAnnouncement: (String, String) -> Unit = { eventId, announcementId ->
    if (navController.currentBackStackEntry == backStackEntry) {
      navController.navigate(AppScreens.announcementDetails(eventId, announcementId))
    }
  }
}
