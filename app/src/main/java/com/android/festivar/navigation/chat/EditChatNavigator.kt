// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.chat

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController

/** Navigation out of an edit-chat screen. */
class EditChatNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  private val leave: () -> Unit = {
    if (navController.currentBackStackEntry == backStackEntry) navController.popBackStack()
  }

  /** Pops this screen only while it is the current destination. */
  val onBack: () -> Unit = leave

  /** Returns to the previous screen after chat editing. */
  val onChatSaved: () -> Unit = leave
}
