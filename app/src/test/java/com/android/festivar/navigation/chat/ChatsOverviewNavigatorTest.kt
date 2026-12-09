// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.navigation.chat

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class ChatsOverviewNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val navigator = ChatsOverviewNavigator(navController, backStackEntry, "event-1")

  /** Breaks if the back arrow of the overview does not pop it while it is on top. */
  @Test
  fun backClickPopsBackStackWhenAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onBack()

    verify { navController.popBackStack() }
  }

  /** Breaks if a tap on the arrow during the exit transition pops the screen under the overview. */
  @Test
  fun backClickDoesNotPopBackStackWhenNotAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verify(exactly = 0) { navController.popBackStack() }
  }

  /** Breaks if the overview cannot open the create-chat route while it is current. */
  @Test
  fun createChatClickNavigatesWhenAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onCreateChat("event-1")

    verify { navController.navigate(AppScreens.createChat("event-1")) }
  }

  /** Breaks if a tap during the overview exit transition opens another create-chat route. */
  @Test
  fun createChatClickDoesNotNavigateWhenNotAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onCreateChat("event-1")

    verify(exactly = 0) { navController.navigate(AppScreens.createChat("event-1")) }
  }

  /** Breaks if selecting a chat on the overview does not navigate to that chat while current. */
  @Test
  fun selectChatClickNavigatesWhenAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns backStackEntry
    navigator.onSelectChat("chat-1")

    verify { navController.navigate(AppScreens.chat("event-1", "chat-1")) }
  }

  /** Breaks if a tap on a chat during the overview exit transition opens another chat route. */
  @Test
  fun selectChatClickDoesNotNavigateWhenNotAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onSelectChat("chat-1")

    verify(exactly = 0) { navController.navigate(AppScreens.chat("event-1", "chat-1")) }
  }
}
