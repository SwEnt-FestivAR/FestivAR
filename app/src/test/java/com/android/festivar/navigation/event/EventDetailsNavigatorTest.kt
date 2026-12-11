// Co-authored-by: Copilot App <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import com.android.festivar.navigation.AppScreens
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertTrue
import org.junit.Test

class EventDetailsNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val navigator = EventDetailsNavigator(navController, backStackEntry)

  init {
    every { navController.currentBackStackEntry } returns backStackEntry
  }

  /** Breaks if back from the event details does not pop the back stack. */
  @Test
  fun backClickPopsBackStack() {
    navigator.onBack()

    verify(exactly = 1) { navController.popBackStack() }
  }

  /** Breaks if See tasks does not open the task overview of that event. */
  @Test
  fun tasksButtonNavigatesToTaskOverviewOfThatEvent() {
    navigator.onTasksButtonClicked("event-123")

    verify { navController.navigate(AppScreens.taskOverview("event-123")) }
  }

  /** Breaks if the map card opens a screen other than the full-screen map of that event. */
  @Test
  fun mapNavigatesToTheEventMapOfThatEvent() {
    navigator.onMapClicked("event-123")

    verify { navController.navigate(AppScreens.eventMap("event-123")) }
  }

  /** Breaks if Set position does not open the position screen of that event, only once. */
  @Test
  fun setPositionOpensThePositionScreenOfThatEventOnce() {
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onSetPositionClicked("event-123")

    verify { navController.navigate(AppScreens.eventLocation("event-123"), capture(options)) }
    assertTrue(NavOptionsBuilder().apply(options.captured).launchSingleTop)
  }

  /** Breaks if Edit event opens a screen other than the Edit Event screen of that event. */
  @Test
  fun editNavigatesToEditEventOfThatEvent() {
    navigator.onEdit("event-123")

    verify { navController.navigate(AppScreens.editEvent("event-123")) }
  }

  /** Breaks if the Chats row opens a screen other than the chats overview of that event. */
  @Test
  fun chatsNavigatesToChatsOverviewOfThatEvent() {
    navigator.onChatsClicked("event-123")

    verify { navController.navigate(AppScreens.chatsOverview("event-123")) }
  }

  /**
   * Breaks if a kicked or departed user, or one whose event cannot be found, is not sent back to
   * the overview, e.g. only popped to a screen of the event they left.
   */
  @Test
  fun kickedGoneOrLeftGoesBackToTheEventsOverview() {
    navigator.onKicked()
    navigator.onEventGone()
    navigator.onEventLeft()

    verify(exactly = 3) {
      navController.popBackStack(AppScreens.EventsOverview.name, inclusive = false)
    }
  }

  /**
   * Breaks if a second tap during the exit transition pops the overview under the details, or
   * stacks a screen twice.
   */
  @Test
  fun nothingPopsOrOpensOnceTheDetailsAreNoLongerOnTop() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()
    navigator.onTasksButtonClicked("e")
    navigator.onAnnouncementsClicked("e")
    navigator.onChatsClicked("e")
    navigator.onMapClicked("e")
    navigator.onEdit("e")
    navigator.onArClicked("e", "t")

    verify(exactly = 0) { navController.popBackStack() }
    verify(exactly = 0) { navController.navigate(any<String>()) }
  }

  /** Breaks if the AR row opens another screen, or the AR view of another event or title. */
  @Test
  fun arNavigatesToTheArViewOfThatEvent() {
    navigator.onArClicked("event-123", "Balelec")

    verify { navController.navigate(AppScreens.ar("event-123", "Balelec")) }
  }
}
