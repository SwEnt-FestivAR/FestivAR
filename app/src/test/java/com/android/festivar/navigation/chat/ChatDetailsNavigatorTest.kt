// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.navigation.chat

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class ChatDetailsNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val navigator = ChatDetailsNavigator(navController, backStackEntry)

  /** Breaks if the back arrow of chat details does not pop it while it is on top. */
  @Test
  fun backClickPopsBackStackWhenAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onBack()

    verify { navController.popBackStack() }
  }

  /** Breaks if a tap on the arrow during exit transition pops the screen under chat details. */
  @Test
  fun backClickDoesNotPopBackStackWhenNotAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verify(exactly = 0) { navController.popBackStack() }
  }

  /** Breaks if picking edit chat does not navigate to the edit chat route while current. */
  @Test
  fun editChatClickNavigatesWhenAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onEditChat("chat-1")

    verify { navController.navigate(AppScreens.editChat("chat-1")) { launchSingleTop = true } }
  }

  /** Breaks if a tap during exit transition opens another edit chat route. */
  @Test
  fun editChatClickDoesNotNavigateWhenNotAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onEditChat("chat-1")

    verify(exactly = 0) { navController.navigate(any<String>()) }
  }

  /** Breaks if deleting a chat does not return to the chats overview while current. */
  @Test
  fun chatDeletedReturnsToChatsOverviewWhenAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onChatDeleted()

    verify { navController.popBackStack(AppScreens.ChatsOverview.name, inclusive = false) }
  }

  /** Breaks if a stale deletion callback pops the back stack while another screen is current. */
  @Test
  fun chatDeletedDoesNotReturnToOverviewWhenNotAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onChatDeleted()

    verify(exactly = 0) { navController.popBackStack(any<String>(), any()) }
  }
}
