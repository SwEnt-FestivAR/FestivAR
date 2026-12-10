// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.details

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.components.states.RefreshableListTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Renders the previews of the chat details, so that one that crashes when drawn is caught. */
@RunWith(AndroidJUnit4::class)
class ChatDetailsPreviewsTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val tags = ChatDetailsScreenTestTags

  /** Breaks if the organizer preview crashes or loses its menu. */
  @Test
  fun organizerPreview_showsTheChatWithItsMenu() {
    composeTestRule.setContent { ChatDetailsOrganizerPreview() }

    composeTestRule.onNodeWithTag(tags.MORE_BUTTON).assertIsDisplayed()
  }

  /** Breaks if the volunteer preview is drawn with the organizer's rights or without the chat. */
  @Test
  fun volunteerPreview_showsTheChatWithoutMenu() {
    composeTestRule.setContent { ChatDetailsVolunteerPreview() }

    composeTestRule.onNodeWithTag(tags.CHAT_NAME).assertTextEquals("Bar crew")
    composeTestRule.onNodeWithTag(tags.MORE_BUTTON).assertDoesNotExist()
  }

  /** Breaks if hasLoadError stops rendering the load-failure message or the Retry button. */
  @Test
  fun loadErrorPreview_showsTheErrorWithRetry() {
    composeTestRule.setContent { ChatDetailsLoadErrorPreview() }

    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE)
        .assertTextEquals("Failed to load chat.")
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).assertIsDisplayed()
  }
}
