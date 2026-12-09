// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CreateEventNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val navigator = CreateEventNavigator(navController, backStackEntry)

  /**
   * Breaks if back from the form does not pop back to the events overview while the form is the
   * current entry.
   */
  @Test
  fun backClickPopsToTheOverviewWhenTheFormIsCurrent() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onBack()

    verify(exactly = 1) {
      navController.popBackStack(AppScreens.EventsOverview.name, inclusive = false)
    }
  }

  /**
   * Breaks if a back request that arrives once the form is no longer the current entry still pops
   * the back stack, closing the screen that is now on top of the form.
   */
  @Test
  fun backClickDoesNothingWhenTheFormIsNotCurrent() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verify(exactly = 0) { navController.popBackStack(any<String>(), any()) }
    verify(exactly = 0) { navController.popBackStack() }
  }

  /**
   * Breaks if a created event does not open its own details, or opens them without clearing the
   * back stack down to the events overview (a form would stay under the event), or pops the
   * overview too, so back from the event would leave the app.
   */
  @Test
  fun createdOpensTheEventDetailsOnTopOfTheOverview() {
    every { navController.currentBackStackEntry } returns backStackEntry
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onCreated("e1")

    verify(exactly = 1) { navController.navigate(AppScreens.eventDetails("e1"), capture(options)) }
    val navOptions = navOptions(options.captured)
    assertEquals(AppScreens.EventsOverview.name, navOptions.popUpToRoute)
    assertFalse(navOptions.isPopUpToInclusive())
  }

  /**
   * Breaks if a save that ends after the form was left still opens the event details on top of
   * another screen.
   */
  @Test
  fun createdDoesNothingWhenTheFormIsNotCurrent() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onCreated("e1")

    verify(exactly = 0) {
      navController.navigate(any<String>(), any<NavOptionsBuilder.() -> Unit>())
    }
  }
}
