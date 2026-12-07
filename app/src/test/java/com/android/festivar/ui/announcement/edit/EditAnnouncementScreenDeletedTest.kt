// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.announcement.edit

import android.content.Context
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.ui.theme.AppTheme
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowToast

private const val UI_WAIT_TIMEOUT = 5_000L

/**
 * The wiring of the Edit announcement screen for an announcement that no longer exists: the Toast
 * and the single call of `onBack`. The Toast cannot be read in the instrumented screen test.
 */
@RunWith(AndroidJUnit4::class)
class EditAnnouncementScreenDeletedTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val zone = ZoneId.of("Europe/Zurich")
  private val event =
      Event(
          eventId = "event-1",
          ownerId = "owner-1",
          title = "Balelec",
          members = listOf(User("owner-1")),
          roles = mapOf("owner-1" to Role.OWNER),
          startDate = ZonedDateTime.of(2026, 11, 6, 16, 0, 0, 0, zone),
          endDate = ZonedDateTime.of(2026, 11, 7, 4, 0, 0, 0, zone),
          announcements = emptyList(),
      )
  private var backCount = 0

  private fun assertLeftOnceWithOneToast() {
    assertEquals(1, ShadowToast.shownToastCount())
    assertEquals(
        ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.edit_announcement_deleted),
        ShadowToast.getTextOfLatestToast(),
    )
    assertEquals(1, backCount)
  }

  /**
   * Breaks if the screen leaves an announcement that no longer exists without saying so, or says so
   * and leaves a second time after a rotation.
   */
  @Test
  fun anAnnouncementThatNoLongerExistsShowsTheToastAndLeavesOnce() {
    val viewModel =
        EditAnnouncementViewModel(
            "event-1",
            "ann-1",
            "owner-1",
            DataRepositoryLocal(
                FakeAuthRepository(),
                eventsRepository = EventsRepositoryLocal(listOf(event)),
            ),
        )
    val restoration = StateRestorationTester(composeTestRule)
    restoration.setContent {
      AppTheme { EditAnnouncementScreen(viewModel, onBack = { backCount++ }, onSaved = {}) }
    }
    composeTestRule.waitUntil(UI_WAIT_TIMEOUT) { backCount > 0 }
    composeTestRule.waitForIdle()

    assertLeftOnceWithOneToast()

    restoration.emulateSavedInstanceStateRestore()
    composeTestRule.waitForIdle()

    assertLeftOnceWithOneToast()
  }
}
