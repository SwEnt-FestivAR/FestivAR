// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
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

  /**
   * Breaks if a save no longer pops the form, or no longer marks the entry behind it as saved, so
   * the task details would not say the task was saved.
   */
  @Test
  fun savedWhileTheFormIsShownPopsItAndMarksTheEntryBehind() {
    val savedState = SavedStateHandle()
    val details = mockk<NavBackStackEntry> { every { savedStateHandle } returns savedState }
    every { navController.currentBackStackEntry } returnsMany listOf(formEntry, details)
    every { navController.popBackStack() } returns true

    navigator.onSaved()

    verify(exactly = 1) { navController.popBackStack() }
    assertEquals(true, savedState.get<Boolean>(TASK_SAVED_KEY))
  }

  /**
   * Breaks if a save whose pop fails marks the form itself, still current, as saved instead of
   * leaving every entry as it was.
   */
  @Test
  fun savedWhenThePopFailsMarksNothing() {
    every { navController.currentBackStackEntry } returns formEntry
    every { navController.popBackStack() } returns false

    navigator.onSaved()

    verify(exactly = 0) { formEntry.savedStateHandle }
  }

  /** Breaks if a save from a form with nothing behind it crashes once the form is popped. */
  @Test
  fun savedWithNothingBehindTheFormOnlyPopsIt() {
    every { navController.currentBackStackEntry } returnsMany listOf(formEntry, null)
    every { navController.popBackStack() } returns true

    navigator.onSaved()

    verify(exactly = 1) { navController.popBackStack() }
  }
}
