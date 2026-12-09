// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.chat

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

/**
 * Navigation out of My chats.
 *
 * @param backStackEntry The My chats entry, the only one [onSelectEvent] may navigate from.
 */
class MyChatsNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  /** Opens the chats overview of the event, only while My chats is the current destination. */
  val onSelectEvent: (eventId: String) -> Unit = { eventId ->
    if (navController.currentBackStackEntry == backStackEntry) {
      navController.navigate(AppScreens.chatsOverview(eventId))
    }
  }
}
