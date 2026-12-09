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
import org.junit.Assert.assertFalse
import org.junit.Test

class CreateTaskNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val navigator = CreateTaskNavigator(navController, backStackEntry, "event-1")

  private fun verifyNothingPopped() {
    verify(exactly = 0) { navController.popBackStack() }
    verify(exactly = 0) { navController.popBackStack(any<String>(), any(), any()) }
  }

  /**
   * Breaks if back from the form does not pop back to the task overview of its event: a bare pop
   * would show the other copy of a form opened twice, an inclusive one would drop the overview.
   */
  @Test
  fun backClickPopsToTheTaskOverviewWhenCreateTaskIsCurrent() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onBack()

    verify(exactly = 1) {
      navController.popBackStack(AppScreens.taskOverview("event-1"), inclusive = false)
    }
    verify(exactly = 0) { navController.popBackStack() }
  }

  /**
   * Breaks if a stale back tap, after the form was left, pops the screen now on top (for example
   * the details of the task just created).
   */
  @Test
  fun backClickDoesNotPopWhenCreateTaskIsNotCurrent() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verifyNothingPopped()
  }

  /**
   * Breaks if a created task opens another route than its details, or does not pop up to the task
   * overview of its event (or pops the overview too), so back from the details would not land on
   * the overview.
   */
  @Test
  fun taskCreatedOpensTheDetailsOnTopOfTheTaskOverview() {
    every { navController.currentBackStackEntry } returns backStackEntry
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onTaskCreated("t1")

    verify(exactly = 1) { navController.navigate(AppScreens.taskDetails("t1"), capture(options)) }
    val navOptions = navOptions(options.captured)
    assertEquals(AppScreens.taskOverview("event-1"), navOptions.popUpToRoute)
    assertFalse(navOptions.isPopUpToInclusive())
    verifyNothingPopped()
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
    verifyNothingPopped()
  }
}
