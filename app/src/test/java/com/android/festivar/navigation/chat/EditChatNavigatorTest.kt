// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.chat

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class EditChatNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val navigator = EditChatNavigator(navController, backStackEntry)

  /** Breaks if Back does not pop the edit-chat screen while it is current. */
  @Test
  fun backClickPopsWhenEditChatIsCurrent() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onBack()

    verify(exactly = 1) { navController.popBackStack() }
  }

  /** Breaks if a stale Back tap pops the screen below edit-chat. */
  @Test
  fun backClickDoesNotPopWhenEditChatIsNotCurrent() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verify(exactly = 0) { navController.popBackStack() }
  }

  /** Breaks if saving the chat does not pop the edit-chat screen while it is current. */
  @Test
  fun chatSavedPopsWhenEditChatIsCurrent() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onChatSaved()

    verify(exactly = 1) { navController.popBackStack() }
  }

  /** Breaks if stale chat saving pops a screen under another destination. */
  @Test
  fun chatSavedDoesNotPopWhenEditChatIsNotCurrent() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onChatSaved()

    verify(exactly = 0) { navController.popBackStack() }
  }
}
