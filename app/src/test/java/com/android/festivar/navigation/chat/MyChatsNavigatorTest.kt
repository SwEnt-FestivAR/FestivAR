// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.chat

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class MyChatsNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val navigator = MyChatsNavigator(navController, backStackEntry)

  /** Breaks if clicking an event opens nothing, another screen or the chats of another event. */
  @Test
  fun selectEventOpensTheChatsOverviewOfThatEventWhileCurrent() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onSelectEvent("event-1")

    verify { navController.navigate(AppScreens.chatsOverview("event-1")) }
  }

  /** Breaks if a second tap on an event, after the first opened its overview, opens it again. */
  @Test
  fun selectEventDoesNothingWhenMyChatsIsNotCurrent() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onSelectEvent("event-1")

    verify(exactly = 0) { navController.navigate(any<String>()) }
  }
}
