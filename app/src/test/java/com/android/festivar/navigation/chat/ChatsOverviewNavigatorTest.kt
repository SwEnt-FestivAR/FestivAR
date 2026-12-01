// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.chat

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class ChatsOverviewNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val navigator = ChatsOverviewNavigator(navController, backStackEntry)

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
}
