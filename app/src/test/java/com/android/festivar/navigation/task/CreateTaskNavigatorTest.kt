// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.navOptions
import com.android.festivar.navigation.AppScreens
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CreateTaskNavigatorTest {
  private val formDestinationId = 42
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry =
      mockk<NavBackStackEntry> { every { destination.id } returns formDestinationId }
  private val navigator = CreateTaskNavigator(navController, backStackEntry)

  /** Breaks if back does not pop the form while it is the current entry. */
  @Test
  fun backClickPopsWhenCreateTaskIsCurrent() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onBack()

    verify(exactly = 1) { navController.popBackStack() }
  }

  /** Breaks if a second, stale back tap pops the screen under the form. */
  @Test
  fun backClickDoesNotPopWhenCreateTaskIsNotCurrent() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verify(exactly = 0) { navController.popBackStack() }
  }

  /**
   * Breaks if a created task opens another route than its details, or leaves the form on the back
   * stack, so back from the details returns to it.
   */
  @Test
  fun taskCreatedOpensTheDetailsOfThatTaskAndDropsTheForm() {
    every { navController.currentBackStackEntry } returns backStackEntry
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onTaskCreated("t1")

    verify(exactly = 1) { navController.navigate(AppScreens.taskDetails("t1"), capture(options)) }
    val navOptions = navOptions(options.captured)
    assertEquals(formDestinationId, navOptions.popUpToId)
    assertTrue(navOptions.isPopUpToInclusive())
    verify(exactly = 0) { navController.popBackStack() }
  }

  /**
   * Breaks if a save that ends after the form was left (for example after a sign-out) still opens
   * the details on top of another screen.
   */
  @Test
  fun taskCreatedDoesNothingWhenCreateTaskIsNotCurrent() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onTaskCreated("t1")

    verify(exactly = 0) {
      navController.navigate(any<String>(), any<NavOptionsBuilder.() -> Unit>())
    }
    verify(exactly = 0) { navController.popBackStack() }
  }
}
