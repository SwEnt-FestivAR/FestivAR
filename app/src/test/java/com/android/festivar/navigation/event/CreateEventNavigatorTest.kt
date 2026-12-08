// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.navOptions
import com.android.festivar.navigation.AppScreens
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CreateEventNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val navigator = CreateEventNavigator(navController)

  /** Breaks if back from Create event does not pop back to the events overview. */
  @Test
  fun backClickNavigatesToEventsOverview() {
    navigator.onBack()

    verify { navController.popBackStack(AppScreens.EventsOverview.name, inclusive = false) }
  }

  /**
   * Breaks if a created event does not open its own details, or opens them without clearing the
   * back stack down to the events overview (a form would stay under the event), or pops the
   * overview too, so back from the event would leave the app.
   */
  @Test
  fun createdOpensTheEventDetailsOnTopOfTheOverview() {
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onCreated("e1")

    verify { navController.navigate(AppScreens.eventDetails("e1"), capture(options)) }
    val navOptions = navOptions(options.captured)
    assertEquals(AppScreens.EventsOverview.name, navOptions.popUpToRoute)
    assertFalse(navOptions.isPopUpToInclusive())
  }
}
