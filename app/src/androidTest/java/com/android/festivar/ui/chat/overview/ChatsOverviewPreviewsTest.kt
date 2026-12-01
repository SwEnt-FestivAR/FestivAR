// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.overview

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

/**
 * Renders the two previews of the chats overview, so that a preview that crashes when drawn is
 * caught by the tests and not only in Android Studio.
 */
class ChatsOverviewPreviewsTest {
  @get:Rule val composeTestRule = createComposeRule()

  // Breaks if the preview stops showing the overview of the Figma: the event's title, the general
  // chat and the user's own last message, with the "New chat" button.
  @Test
  fun preview_showsTheChatsOfTheFigma() {
    composeTestRule.setContent { ChatsOverviewContentPreview() }

    composeTestRule
        .onNodeWithTag(ChatsOverviewScreenTestTags.TITLE)
        .assertTextEquals("Paléo's chats")
    composeTestRule.onNodeWithText("Léa: Doors open at 18:00").assertIsDisplayed()
    composeTestRule.onNodeWithText("You: On my way").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatsOverviewScreenTestTags.CREATE_CHAT_FAB).assertIsDisplayed()
  }

  // Breaks if the volunteer preview shows the "New chat" button or loses its note without team
  // chats.
  @Test
  fun volunteerPreview_showsTheNoteWithoutTheButton() {
    composeTestRule.setContent { ChatsOverviewVolunteerPreview() }

    composeTestRule.onNodeWithTag(ChatsOverviewScreenTestTags.EMPTY_STATE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatsOverviewScreenTestTags.CREATE_CHAT_FAB).assertDoesNotExist()
  }
}
