// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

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

class EventsOverviewNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val navigator = EventsOverviewNavigator(navController)

  /** Verifies that [route] was opened once, as a single-top destination. */
  private fun verifyOpenedSingleTop(route: String) {
    val options = slot<NavOptionsBuilder.() -> Unit>()
    verify { navController.navigate(route, capture(options)) }
    assertTrue(navOptions(options.captured).shouldLaunchSingleTop())
  }

  /**
   * Breaks if selecting an event does not open its details route, or a double tap opens it twice
   * because `launchSingleTop` is dropped.
   */
  @Test
  fun selectEventNavigatesToEventDetails() {
    navigator.onSelectEvent(mockk { every { eventId } returns "e1" })

    verifyOpenedSingleTop(AppScreens.eventDetails("e1"))
  }

  /** Breaks if Create does not open the Create event route, or a double tap opens it twice. */
  @Test
  fun addEventNavigatesToCreateEvent() {
    navigator.onAddEvent()

    verifyOpenedSingleTop(AppScreens.CreateEvent.name)
  }

  /** Breaks if Join does not open the Join event route, or a double tap opens it twice. */
  @Test
  fun joinEventNavigatesToJoinEvent() {
    navigator.onJoinEvent()

    verifyOpenedSingleTop(AppScreens.JoinEvent.name)
  }
}
