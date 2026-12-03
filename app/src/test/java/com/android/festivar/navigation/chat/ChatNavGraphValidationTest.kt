// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.navigation.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ChatNavGraphValidationTest {
  /** Breaks if a valid chat route changes its event id. */
  @Test
  fun requireNonBlankChatEventId_returnsEventId() {
    assertEquals("event-1", requireNonBlankChatEventId("event-1"))
  }

  /** Breaks if a chat route accepts a blank event id. */
  @Test
  fun requireNonBlankChatEventId_rejectsBlankEventId() {
    val exception =
        assertThrows(IllegalArgumentException::class.java) { requireNonBlankChatEventId(" \t ") }

    assertEquals("eventId must not be blank", exception.message)
  }
}
