// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.navigation.chat

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController

/** Navigation out of a create-chat screen. */
class CreateChatNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  private val leave: () -> Unit = {
    if (navController.currentBackStackEntry == backStackEntry) navController.popBackStack()
  }

  /** Pops this screen only while it is the current destination. */
  val onBack: () -> Unit = leave

  /** Returns to the previous screen after chat creation. */
  val onChatCreated: () -> Unit = leave
}
