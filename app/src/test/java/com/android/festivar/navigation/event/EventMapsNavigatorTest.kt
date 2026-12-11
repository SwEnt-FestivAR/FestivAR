// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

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

class EventMapsNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val mapEntry = mockk<NavBackStackEntry>()
  private val navigator = EventMapsNavigator(navController, mapEntry)

  /** Breaks if back from a map of the event does not pop the back stack. */
  @Test
  fun backClickPopsBackStack() {
    every { navController.currentBackStackEntry } returns mapEntry

    navigator.onBack()

    verify { navController.popBackStack() }
  }

  /** Breaks if back from a map that is already leaving pops the screen under it. */
  @Test
  fun backClickAfterTheMapWasLeftPopsNothing() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verify(exactly = 0) { navController.popBackStack() }
  }

  /**
   * Breaks if "Open" does not go to the details of its task, or a double tap stacks the details
   * twice.
   */
  @Test
  fun openTaskNavigatesToItsDetailsOnce() {
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onOpenTask("task-1")

    verify { navController.navigate(AppScreens.taskDetails("task-1"), capture(options)) }
    assertTrue(navOptions(options.captured).shouldLaunchSingleTop())
  }
}
