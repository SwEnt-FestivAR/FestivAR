// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.chat

import android.os.Bundle
import androidx.navigation.NavBackStackEntry
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ChatNavGraphValidationTest {
  /** Breaks if requireChatId with a valid chat id does not return that chat id. */
  @Test
  fun requireChatId_withChatId_returnsChatId() {
    assertEquals("chat-1", requireChatId("chat-1"))
  }

  /**
   * Breaks if requireChatId with a back stack entry containing a chat id argument does not return
   * it.
   */
  @Test
  fun requireChatId_withBackStackEntryArguments_returnsChatId() {
    val arguments = mockk<Bundle> { every { getString("chatId") } returns "chat-1" }
    val backStackEntry =
        mockk<NavBackStackEntry> { every { this@mockk.arguments } returns arguments }

    assertEquals("chat-1", requireChatId(backStackEntry))
  }

  /**
   * Breaks if requireChatId with a back stack entry lacking arguments does not throw an exception.
   */
  @Test
  fun requireChatId_withBackStackEntryWithoutArguments_throws() {
    val backStackEntry = mockk<NavBackStackEntry> { every { arguments } returns null }

    assertThrowsWithMessage("chatId argument is required") { requireChatId(backStackEntry) }
  }

  /** Breaks if requireChatId with null does not throw an exception. */
  @Test
  fun requireChatId_withoutArguments_throws() {
    assertThrowsWithMessage("chatId argument is required") { requireChatId(null as String?) }
  }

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

  private fun assertThrowsWithMessage(expectedMessage: String, block: () -> Unit) {
    val exception = assertThrows(IllegalArgumentException::class.java, block)
    assertEquals(expectedMessage, exception.message)
  }
}
