// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.announcement.edit

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.ui.announcement.edit.EditAnnouncementScreenTestTags as Tags
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.theme.AppTheme
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val UI_WAIT_TIMEOUT = 5_000L

/**
 * The Edit announcement screen when the announcement no longer exists: the message with Close
 * instead of the form, and the way out with no discard dialog. The ViewModel rules are tested in
 * `EditAnnouncementViewModelTest`.
 */
@RunWith(AndroidJUnit4::class)
class EditAnnouncementScreenGoneTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val zone = ZoneId.of("Europe/Zurich")
  private val announcement =
      Announcement(
          announcementId = "ann-1",
          title = "Gates open",
          authorId = "owner-1",
          content = "The north gate opens at 16:00.",
          updatedAt = ZonedDateTime.of(2026, 10, 30, 10, 0, 0, 0, zone),
      )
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
  private val local = EventsRepositoryLocal(listOf(event))
  private var backCount = 0
  private var savedCount = 0

  private fun showScreen() {
    val viewModel =
        EditAnnouncementViewModel(
            "event-1",
            "ann-1",
            "owner-1",
            DataRepositoryLocal(FakeAuthRepository(), eventsRepository = local),
        )
    composeTestRule.setContent {
      AppTheme {
        EditAnnouncementScreen(viewModel, onBack = { backCount++ }, onSaved = { savedCount++ })
      }
    }
  }

  private fun string(id: Int): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun exists(tag: String) =
      composeTestRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

  private fun waitFor(tag: String) = composeTestRule.waitUntil(UI_WAIT_TIMEOUT) { exists(tag) }

  /**
   * Breaks if an announcement that no longer exists shows the load error, a retry or an endless
   * spinner instead of saying so, if the screen leaves by itself, or if "Close" does not leave
   * exactly once.
   */
  @Test
  fun aMissingAnnouncementSaysSoWithNoRetryAndCloseLeavesOnce() {
    showScreen()
    waitFor(Tags.GONE)
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(Tags.GONE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.edit_announcement_gone))
    composeTestRule
        .onNodeWithTag(Tags.GONE_CLOSE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.action_close))
    composeTestRule.onNodeWithTag(Tags.TITLE).assertIsDisplayed()
    listOf(
            Tags.TITLE_FIELD,
            Tags.SAVE_BUTTON,
            Tags.LOADING,
            Tags.LOAD_ERROR,
            RetryButtonTestTags.BUTTON,
        )
        .forEach { assertFalse(it, exists(it)) }
    assertEquals(0, backCount)

    composeTestRule.onNodeWithTag(Tags.GONE_CLOSE).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, backCount)
  }

  /**
   * Breaks if saving an announcement deleted meanwhile keeps the form or a save error, leaves by
   * itself or reports a save, or if system Back or the top-bar arrow then asks to discard edits
   * that can no longer be saved, or does nothing.
   */
  @Test
  fun anAnnouncementDeletedWhileEditingSaysSoAndBackLeavesWithoutAsking() {
    runBlocking { local.editEvent("event-1", event.copy(announcements = listOf(announcement))) }
    showScreen()
    waitFor(Tags.TITLE_FIELD)
    composeTestRule.onNodeWithTag(Tags.TITLE_FIELD).performTextReplacement("Gates closed")
    runBlocking { local.deleteAnnouncement("event-1", "ann-1") }

    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).performClick()
    waitFor(Tags.GONE)

    assertFalse(exists(Tags.TITLE_FIELD))
    assertFalse(exists(Tags.SAVE_ERROR))
    assertEquals(0, backCount)
    assertEquals(0, savedCount)

    Espresso.pressBack()
    composeTestRule.waitForIdle()

    assertFalse(exists(Tags.DISCARD_DIALOG))
    assertEquals(1, backCount)

    composeTestRule.onNodeWithTag(Tags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertFalse(exists(Tags.DISCARD_DIALOG))
    assertEquals(2, backCount)
    assertEquals(0, savedCount)
  }
}
