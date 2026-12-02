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
import org.junit.Assert.assertTrue
import org.junit.Test

class JoinEventNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val navigator = JoinEventNavigator(navController)

  /** Breaks if back from Join event does not pop the back stack. */
  @Test
  fun backClickPopsBackStack() {
    navigator.onBack()

    verify { navController.popBackStack() }
  }

  /**
   * Breaks if opening the joined event does not open its details with the Join screen popped, so
   * back would return to it.
   */
  @Test
  fun openEventNavigatesToEventDetailsAndDropsTheJoinScreen() {
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onOpenEvent("e1")

    verify { navController.navigate(AppScreens.eventDetails("e1"), capture(options)) }
    val navOptions = navOptions(options.captured)
    assertEquals(AppScreens.JoinEvent.name, navOptions.popUpToRoute)
    assertTrue(navOptions.isPopUpToInclusive())
  }
}
