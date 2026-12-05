// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.navigation.chat

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class CreateChatNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val navigator = CreateChatNavigator(navController, backStackEntry)

  /** Breaks if Back does not pop the create-chat screen while it is current. */
  @Test
  fun backClickPopsWhenCreateChatIsCurrent() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onBack()

    verify(exactly = 1) { navController.popBackStack() }
  }

  /** Breaks if a stale Back tap pops the screen below create-chat. */
  @Test
  fun backClickDoesNotPopWhenCreateChatIsNotCurrent() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verify(exactly = 0) { navController.popBackStack() }
  }

  /** Breaks if successful chat creation does not return to the previous screen. */
  @Test
  fun chatCreatedPopsWhenCreateChatIsCurrent() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onChatCreated()

    verify(exactly = 1) { navController.popBackStack() }
  }

  /** Breaks if stale creation completion pops a screen under another destination. */
  @Test
  fun chatCreatedDoesNotPopWhenCreateChatIsNotCurrent() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onChatCreated()

    verify(exactly = 0) { navController.popBackStack() }
  }
}
