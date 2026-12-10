// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.chat

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.navOptions
import com.android.festivar.navigation.AppScreens
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDetailsNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val eventId = "event-1"
  private val navigator = ChatDetailsNavigator(navController, backStackEntry, eventId)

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
    val options = slot<NavOptionsBuilder.() -> Unit>()
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onEditChat("chat-1")

    verify { navController.navigate(AppScreens.editChat("chat-1"), capture(options)) }
    assertTrue(navOptions(options.captured).shouldLaunchSingleTop())
  }

  /** Breaks if a tap during exit transition opens another edit chat route. */
  @Test
  fun editChatClickDoesNotNavigateWhenNotAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onEditChat("chat-1")

    verify(exactly = 0) { navController.navigate(any<String>()) }
  }

  /**
   * Breaks if deleting a chat does not return to the event-specific chats overview while current.
   */
  @Test
  fun chatDeletedReturnsToChatsOverviewWhenAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onChatDeleted()

    verify { navController.popBackStack(AppScreens.chatsOverview(eventId), inclusive = false) }
  }

  /** Breaks if a stale deletion callback pops the back stack while another screen is current. */
  @Test
  fun chatDeletedDoesNotReturnToOverviewWhenNotAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onChatDeleted()

    verify(exactly = 0) { navController.popBackStack(any<String>(), any()) }
  }
}
