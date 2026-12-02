// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens
import io.mockk.mockk
import io.mockk.verify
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

  /** Breaks if a created event does not pop back to the events overview. */
  @Test
  fun createdNavigatesBackToEventsOverview() {
    navigator.onCreated()

    verify { navController.popBackStack(AppScreens.EventsOverview.name, inclusive = false) }
  }
}
