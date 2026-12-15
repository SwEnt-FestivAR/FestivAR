// Co-authored-by: Gemini
package com.android.festivar.ui.chat

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.user.User
import com.android.festivar.ui.theme.AppTheme
import io.mockk.mockk
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Unit tests for [ImageChatMessageRow] running on Robolectric to ensure code coverage. */
@RunWith(AndroidJUnit4::class)
class ImageChatMessageRowRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val userCamille = User("u1", name = "Camille", surname = "Durand")

  private val incomingImageMessage =
      ChatMessage(
          messageId = "m1",
          authorId = "u1",
          sentAt = ZonedDateTime.of(2026, 10, 17, 13, 58, 0, 0, ZoneOffset.UTC),
          content =
              MessageContent.Text(
                  text = "Voici la photo du matériel.",
                  imageUrl = "https://example.com/image.png",
              ),
      )

  private val outgoingImageMessage =
      ChatMessage(
          messageId = "m2",
          authorId = "u2",
          sentAt = ZonedDateTime.of(2026, 10, 17, 13, 59, 0, 0, ZoneOffset.UTC),
          content =
              MessageContent.Text(
                  text = "Super reçu !",
                  imageUrl = "https://example.com/image2.png",
              ),
      )

  /**
   * Breaks if an incoming image message does not show its author line, its caption, its image or
   * the avatar of its author.
   */
  @Test
  fun displaysIncomingImageMessageCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        ImageChatMessageRow(
            message = incomingImageMessage,
            authorName = "Camille",
            authorUser = userCamille,
            isCurrentUser = false,
            formattedTime = "13:58",
        )
      }
    }

    composeTestRule.onNodeWithText("CAMILLE · 13:58").assertIsDisplayed()
    composeTestRule.onNodeWithText("Voici la photo du matériel.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_IMAGE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.AVATAR, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /**
   * Breaks if an incoming image message without its author user shows an avatar, or loses its
   * author line or its image.
   */
  @Test
  fun displaysIncomingImageMessageWithoutUserCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        ImageChatMessageRow(
            message = incomingImageMessage,
            authorName = "Camille",
            authorUser = null,
            isCurrentUser = false,
            formattedTime = "13:58",
        )
      }
    }

    composeTestRule.onNodeWithText("CAMILLE · 13:58").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_IMAGE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.AVATAR, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /**
   * Breaks if an outgoing image message does not show its author line, its caption, its image or
   * the avatar of its author.
   */
  @Test
  fun displaysOutgoingImageMessageCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        ImageChatMessageRow(
            message = outgoingImageMessage,
            authorName = "Vous",
            authorUser = userCamille,
            isCurrentUser = true,
            formattedTime = "13:59",
        )
      }
    }

    composeTestRule.onNodeWithText("VOUS · 13:59").assertIsDisplayed()
    composeTestRule.onNodeWithText("Super reçu !").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_IMAGE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.AVATAR, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /**
   * Breaks if an outgoing image message without its author user shows an avatar, or loses its
   * author line or its image.
   */
  @Test
  fun displaysOutgoingImageMessageWithoutUserCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        ImageChatMessageRow(
            message = outgoingImageMessage,
            authorName = "Vous",
            authorUser = null,
            isCurrentUser = true,
            formattedTime = "13:59",
        )
      }
    }

    composeTestRule.onNodeWithText("VOUS · 13:59").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_IMAGE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.AVATAR, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /** Breaks if a voice message fails to display the chat message row and voice player. */
  @Test
  fun voiceMessageDisplaysRowAndPlayerCorrectly() {
    val voiceMessage =
        ChatMessage(
            messageId = "m5",
            authorId = "u1",
            sentAt = ZonedDateTime.of(2026, 10, 17, 14, 0, 0, 0, ZoneOffset.UTC),
            content = MessageContent.Voice(mockk(relaxed = true)),
        )
    composeTestRule.setContent {
      AppTheme {
        ImageChatMessageRow(
            message = voiceMessage,
            authorName = "Camille",
            authorUser = userCamille,
            isCurrentUser = false,
            formattedTime = "14:00",
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_ROW).assertIsDisplayed()
    composeTestRule.onNodeWithTag("chatMessageVoicePlayer").assertIsDisplayed()
  }

  /**
   * Breaks if an image message with a failing image URL does not display the image failure
   * placeholder.
   */
  @Test
  fun displaysImageFailurePlaceholderWhenImageLoadFails() {
    val failingImageMessage =
        ChatMessage(
            messageId = "m_fail",
            authorId = "u1",
            sentAt = ZonedDateTime.of(2026, 10, 17, 14, 10, 0, 0, ZoneOffset.UTC),
            content =
                MessageContent.Text(
                    text = "Image loading failed",
                    imageUrl = "invalid://failing-url",
                ),
        )

    composeTestRule.setContent {
      AppTheme {
        ImageChatMessageRow(
            message = failingImageMessage,
            authorName = "Camille",
            authorUser = userCamille,
            isCurrentUser = false,
            formattedTime = "14:10",
        )
      }
    }

    shadowOf(Looper.getMainLooper()).idle()
    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(ChatMessageTestTags.MESSAGE_IMAGE_FAILURE, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.MESSAGE_IMAGE_FAILURE, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /**
   * Breaks if the incoming image message preview no longer shows its author line, its caption and
   * its image.
   */
  @Test
  fun incomingImageMessagePreviewRendersSuccessfully() {
    composeTestRule.setContent { IncomingImageMessagePreview() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("KIM · 06:07").assertIsDisplayed()
    composeTestRule.onNodeWithText("Chaque table à sa place !").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_IMAGE).assertIsDisplayed()
  }

  /**
   * Breaks if the outgoing image message preview no longer shows its author line, its caption and
   * its image.
   */
  @Test
  fun outgoingImageMessagePreviewRendersSuccessfully() {
    composeTestRule.setContent { OutgoingImageMessagePreview() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("MANON · 06:07").assertIsDisplayed()
    composeTestRule.onNodeWithText("Chaque table à sa place !").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_IMAGE).assertIsDisplayed()
  }

  /**
   * Breaks if an image message without a caption does not show its author line and its image, or
   * shows an empty text.
   */
  @Test
  fun displaysImageOnlyMessageWithoutCaptionCorrectly() {
    val imageOnlyMessage =
        ChatMessage(
            messageId = "m_image_only",
            authorId = "u1",
            sentAt = ZonedDateTime.of(2026, 10, 17, 14, 20, 0, 0, ZoneOffset.UTC),
            content =
                MessageContent.Text(
                    text = "",
                    imageUrl = "https://example.com/image_only.png",
                ),
        )

    composeTestRule.setContent {
      AppTheme {
        ImageChatMessageRow(
            message = imageOnlyMessage,
            authorName = "Camille",
            authorUser = userCamille,
            isCurrentUser = false,
            formattedTime = "14:20",
        )
      }
    }

    composeTestRule.onNodeWithText("CAMILLE · 14:20").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_IMAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_TEXT).assertDoesNotExist()
  }

  /**
   * Breaks if tapping the image in a chat message does not open it full screen, or if the close
   * button does not close it.
   */
  @Test
  fun tappingChatImageOpensItFullScreenUntilClosed() {
    composeTestRule.setContent {
      AppTheme {
        ImageChatMessageRow(
            message = incomingImageMessage,
            authorName = "Camille",
            authorUser = userCamille,
            isCurrentUser = false,
            formattedTime = "13:58",
        )
      }
    }

    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.FULL_SCREEN_IMAGE, useUnmergedTree = true)
        .assertDoesNotExist()

    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_IMAGE).performClick()

    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.FULL_SCREEN_IMAGE, useUnmergedTree = true)
        .assertIsDisplayed()

    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.CLOSE_IMAGE_BUTTON, useUnmergedTree = true)
        .performClick()

    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.FULL_SCREEN_IMAGE, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /**
   * Breaks if opening full screen for an image message with a failing image URL does not display
   * the image failure placeholder in full screen.
   */
  @Test
  fun displaysFullScreenImageFailurePlaceholderWhenImageLoadFails() {
    val failingImageMessage =
        ChatMessage(
            messageId = "m_fail_fullscreen",
            authorId = "u1",
            sentAt = ZonedDateTime.of(2026, 10, 17, 14, 10, 0, 0, ZoneOffset.UTC),
            content =
                MessageContent.Text(
                    text = "Image loading failed",
                    imageUrl = "invalid://failing-url-fullscreen",
                ),
        )

    composeTestRule.setContent {
      AppTheme {
        ImageChatMessageRow(
            message = failingImageMessage,
            authorName = "Camille",
            authorUser = userCamille,
            isCurrentUser = false,
            formattedTime = "14:10",
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_IMAGE).performClick()

    shadowOf(Looper.getMainLooper()).idle()
    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(ChatMessageTestTags.MESSAGE_IMAGE_FAILURE, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .size >= 2
    }

    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.FULL_SCREEN_IMAGE, useUnmergedTree = true)
        .assertIsDisplayed()
  }
}
