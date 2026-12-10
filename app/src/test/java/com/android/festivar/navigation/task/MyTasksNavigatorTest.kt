// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.navOptions
import com.android.festivar.navigation.AppScreens
import com.android.festivar.navigation.TaskOrigin
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertTrue
import org.junit.Test

class MyTasksNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val navigator = MyTasksNavigator(navController)

  /**
   * Breaks if a tapped row stops opening the details of that task, stops telling them they were
   * opened from My tasks, or a double tap opens them twice because `launchSingleTop` is dropped.
   */
  @Test
  fun openTaskNavigatesToTaskDetails() {
    navigator.onOpenTask("task-123")

    val options = slot<NavOptionsBuilder.() -> Unit>()
    verify {
      navController.navigate(
          AppScreens.taskDetails("task-123", TaskOrigin.MY_TASKS),
          capture(options),
      )
    }
    assertTrue(navOptions(options.captured).shouldLaunchSingleTop())
  }
}
