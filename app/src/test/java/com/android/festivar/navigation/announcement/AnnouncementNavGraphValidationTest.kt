// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.navigation.announcement

import android.os.Bundle
import androidx.navigation.NavBackStackEntry
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AnnouncementNavGraphValidationTest {
  /** Breaks if requireEventId does not return the event id it is given. */
  @Test
  fun requireEventId_withEventId_returnsEventId() {
    assertEquals("event-1", requireEventId("event-1"))
  }

  /** Breaks if requireEventId does not read the event id from the back stack entry's arguments. */
  @Test
  fun requireEventId_withBackStackEntryArguments_returnsEventId() {
    val arguments = mockk<Bundle> { every { getString("eventId") } returns "event-1" }
    val backStackEntry =
        mockk<NavBackStackEntry> { every { this@mockk.arguments } returns arguments }

    assertEquals("event-1", requireEventId(backStackEntry))
  }

  /**
   * Breaks if a back stack entry without arguments is accepted, or refused with another message.
   */
  @Test
  fun requireEventId_withBackStackEntryWithoutArguments_throws() {
    val backStackEntry = mockk<NavBackStackEntry> { every { arguments } returns null }

    assertThrowsWithMessage("eventId argument is required") { requireEventId(backStackEntry) }
  }

  /** Breaks if a missing event id is accepted, or refused with another message. */
  @Test
  fun requireEventId_withoutArguments_throws() {
    assertThrowsWithMessage("eventId argument is required") { requireEventId(null) }
  }

  /** Breaks if requireAnnouncementArguments does not return the two ids it is given. */
  @Test
  fun requireAnnouncementArguments_withArguments_returnsIds() {
    assertEquals(
        "event-1" to "announcement-1",
        requireAnnouncementArguments("event-1", "announcement-1"),
    )
  }

  /** Breaks if a missing announcement id is accepted, or refused with another message. */
  @Test
  fun requireAnnouncementArguments_withoutAnnouncementId_throws() {
    assertThrowsWithMessage("announcementId argument is required") {
      requireAnnouncementArguments("event-1", null)
    }
  }

  /** Breaks if a blank event id is accepted, or refused with another message. */
  @Test
  fun requireAnnouncementArguments_withBlankEventId_throws() {
    assertThrowsWithMessage("eventId must not be blank") {
      requireAnnouncementArguments(" ", "announcement-1")
    }
  }

  /** Breaks if a blank announcement id is accepted, or refused with another message. */
  @Test
  fun requireAnnouncementArguments_withBlankAnnouncementId_throws() {
    assertThrowsWithMessage("announcementId must not be blank") {
      requireAnnouncementArguments("event-1", "\t")
    }
  }

  private fun assertThrowsWithMessage(expectedMessage: String, block: () -> Unit) {
    val exception = assertThrows(IllegalArgumentException::class.java, block)
    assertEquals(expectedMessage, exception.message)
  }
}
