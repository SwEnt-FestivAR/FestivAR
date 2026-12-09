// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavHostController
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class EventMapNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val navigator = EventMapNavigator(navController)

  /** Breaks if back from the event map does not pop the back stack. */
  @Test
  fun backClickPopsBackStack() {
    navigator.onBack()

    verify { navController.popBackStack() }
  }
}
