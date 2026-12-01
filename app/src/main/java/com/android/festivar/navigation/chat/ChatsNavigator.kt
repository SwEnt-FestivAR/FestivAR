// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.navigation.chat

import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

/** Navigation between an event's chat overview and its chat creation form. */
class ChatsNavigator(private val navController: NavHostController) {
  /** Pops back to the screen that opened the chats. */
  val onBack: () -> Unit = { navController.popBackStack() }

  /** Opens the create-chat form for the event. */
  val onCreateChat: (eventId: String) -> Unit = { eventId ->
    navController.navigate(AppScreens.createChat(eventId))
  }
}
