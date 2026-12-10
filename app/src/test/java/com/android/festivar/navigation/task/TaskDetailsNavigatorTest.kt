// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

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
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskDetailsNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val detailsEntry = mockk<NavBackStackEntry>()
  private val navigator = TaskDetailsNavigator(navController, detailsEntry)

  /** Breaks if back from the task details does not pop the back stack. */
  @Test
  fun backClickPopsBackStack() {
    every { navController.currentBackStackEntry } returns detailsEntry

    navigator.onBack()

    verify { navController.popBackStack() }
  }

  /** Breaks if back from details that are already leaving pops the screen under them. */
  @Test
  fun backClickAfterTheDetailsWereLeftPopsNothing() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verify(exactly = 0) { navController.popBackStack() }
  }

  /** Breaks if a deleted task does not pop its details from the back stack. */
  @Test
  fun successfulDeletePopsDetailsFromBackStack() {
    navigator.onTaskDeleted()

    verify { navController.popBackStack() }
  }

  /** Breaks if signing out from task details does not open login and clear the whole back stack. */
  @Test
  fun signedOutNavigatesToLoginAndClearsTheBackStack() {
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onSignedOut()

    verify { navController.navigate(AppScreens.Login.name, capture(options)) }
    val navOptions = navOptions(options.captured)
    assertEquals(navController.graph.id, navOptions.popUpToId)
    assertTrue(navOptions.isPopUpToInclusive())
  }

  /** Breaks if edit opens another route, or the navigation drops launchSingleTop. */
  @Test
  fun editOpensTheEditTaskRouteSingleTop() {
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onEdit("t1")

    verify { navController.navigate(AppScreens.editTask("t1"), capture(options)) }
    assertTrue(navOptions(options.captured).shouldLaunchSingleTop())
  }

  /**
   * Breaks if the map card opens a screen other than the map of that task, or can open it twice.
   */
  @Test
  fun mapOpensTheTaskMapRouteSingleTop() {
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onMapClicked("t1")

    verify { navController.navigate(AppScreens.taskMap("t1"), capture(options)) }
    assertTrue(navOptions(options.captured).shouldLaunchSingleTop())
  }

  /**
   * Breaks if "Pin it" opens another screen than the one placing that task, or can open it twice.
   */
  @Test
  fun pinOpensTheTaskLocationRouteSingleTop() {
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onPinLocation("t1")

    verify { navController.navigate(AppScreens.taskLocation("t1"), capture(options)) }
    assertTrue(navOptions(options.captured).shouldLaunchSingleTop())
  }
}
