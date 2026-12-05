// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.navigation.announcement

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class AnnouncementFeedNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val backStackEntry = mockk<NavBackStackEntry>()
  private val navigator = AnnouncementFeedNavigator(navController, backStackEntry)

  /** Breaks if back from the feed does not pop the back stack while the feed is on top. */
  @Test
  fun backClickPopsBackStackWhenAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns backStackEntry

    navigator.onBack()

    verify { navController.popBackStack() }
  }

  /**
   * Breaks if back pops the back stack once the feed is no longer on top, leaving another screen
   * too.
   */
  @Test
  fun backClickDoesNotPopBackStackWhenNotAtCurrentEntry() {
    every { navController.currentBackStackEntry } returns mockk()

    navigator.onBack()

    verify(exactly = 0) { navController.popBackStack() }
  }

  /** Breaks if Add announcement does not open the Create announcement route of the event. */
  @Test
  fun addAnnouncementNavigatesToCreateAnnouncement() {
    navigator.onAddAnnouncement("e1")

    verify { navController.navigate(AppScreens.createAnnouncement("e1")) }
  }

  /** Breaks if selecting an announcement does not open its details route. */
  @Test
  fun selectAnnouncementNavigatesToAnnouncementDetails() {
    navigator.onSelectAnnouncement("e1", "a1")

    verify { navController.navigate(AppScreens.announcementDetails("e1", "a1")) }
  }
}
