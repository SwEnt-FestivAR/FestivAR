// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class ArNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val navigator = ArNavigator(navController, backStackEntry)

  /** Breaks if the back arrow of the AR view does not pop it while it is on top. */
  @Test
  fun backPopsTheArViewWhileItIsOnTop() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onBack()

    verify(exactly = 1) { navController.popBackStack() }
  }

  /**
   * Breaks if a second tap on the arrow, during the exit transition, pops the event details under
   * the AR view too.
   */
  @Test
  fun backPopsNothingOnceTheArViewIsNoLongerOnTop() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verify(exactly = 0) { navController.popBackStack() }
  }
}
