// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.navigation.NavHostController
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class TaskMapNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val navigator = TaskMapNavigator(navController)

  /** Breaks if back from the task map does not pop the back stack. */
  @Test
  fun backClickPopsBackStack() {
    navigator.onBack()

    verify { navController.popBackStack() }
  }
}
