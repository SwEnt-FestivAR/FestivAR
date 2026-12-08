// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.mychats

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

/**
 * Renders the two previews of My chats, so that a preview that crashes when drawn is caught by the
 * tests and not only in Android Studio.
 */
class MyChatsPreviewsTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if the preview crashes or stops showing the five rows of the Figma, e.g. loses the voice
   * message or the event without message, or is no longer relative to Mon 19 Oct 2026.
   */
  @Test
  fun preview_showsTheEventsOfTheFigma() {
    composeTestRule.setContent { MyChatsContentPreview() }

    composeTestRule.onNodeWithTag(MyChatsScreenTestTags.TITLE).assertTextEquals("My chats")
    listOf(
            "Muriel: Gates open at 10:00, see you there",
            "Sam: Sound check moved to 16:00",
            "Lea: Voice message",
            "Fri",
            "Mon 12 Oct",
            "You: Thanks everyone!",
            "No messages yet",
        )
        .forEach { composeTestRule.onNodeWithText(it).assertIsDisplayed() }
  }

  /** Breaks if the empty preview crashes or shows the spinner instead of the empty state. */
  @Test
  fun emptyPreview_showsTheEmptyState() {
    composeTestRule.setContent { MyChatsEmptyPreview() }

    composeTestRule.onNodeWithTag(MyChatsScreenTestTags.EMPTY_STATE).assertIsDisplayed()
  }
}
