// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class EditTaskNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val formEntry = mockk<NavBackStackEntry>()
  private val navigator = EditTaskNavigator(navController, formEntry)

  /** Breaks if back from the edit task form, or the end of its save, does not pop the form. */
  @Test
  fun backWhileTheFormIsShownPopsIt() {
    every { navController.currentBackStackEntry } returns formEntry

    navigator.onBack()

    verify(exactly = 1) { navController.popBackStack() }
  }

  /**
   * Breaks if back from a form that is already leaving, for instance the second tap of a double tap
   * or a save that ends after the user left, pops the screen now on top, the task details.
   */
  @Test
  fun backAfterTheFormWasLeftPopsNothing() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verify(exactly = 0) { navController.popBackStack() }
  }

  /**
   * Breaks if a save that ends after the user left the form pops the task details now on top, or
   * marks them as saved.
   */
  @Test
  fun savedAfterTheFormWasLeftPopsNothing() {
    val details = mockk<NavBackStackEntry>(relaxed = true)
    every { navController.currentBackStackEntry } returns details

    navigator.onSaved()

    verify(exactly = 0) { navController.popBackStack() }
    verify(exactly = 0) { details.savedStateHandle }
  }
}
