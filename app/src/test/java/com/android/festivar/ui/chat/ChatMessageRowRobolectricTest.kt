// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini

package com.android.festivar.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.user.User
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.voicenote.VoiceNoteTestTags
import io.mockk.mockk
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Unit tests for [ChatMessageRow] running on Robolectric to ensure code coverage. */
@RunWith(AndroidJUnit4::class)
class ChatMessageRowRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val userCamille = User("u1", name = "Camille", surname = "Durand")

  private val incomingTextMessage =
      ChatMessage(
          messageId = "m1",
          authorId = "u1",
          sentAt = ZonedDateTime.of(2026, 10, 17, 13, 58, 0, 0, ZoneOffset.UTC),
          content = MessageContent.Text("On se retrouve à 18 h pour installer les tables ?"),
      )

  private val outgoingTextMessage =
      ChatMessage(
          messageId = "m2",
          authorId = "u2",
          sentAt = ZonedDateTime.of(2026, 10, 17, 13, 59, 0, 0, ZoneOffset.UTC),
          content = MessageContent.Text("Oui, je m'occupe de la grande salle."),
      )

  private val voiceMessage =
      ChatMessage(
          messageId = "m3",
          authorId = "u1",
          sentAt = ZonedDateTime.of(2026, 10, 17, 14, 0, 0, 0, ZoneOffset.UTC),
          content = MessageContent.Voice(mockk(relaxed = true)),
      )

  private val incomingImageMessage =
      ChatMessage(
          messageId = "m4",
          authorId = "u1",
          sentAt = ZonedDateTime.of(2026, 10, 17, 13, 58, 0, 0, ZoneOffset.UTC),
          content =
              MessageContent.Text(
                  text = "Chaque table à sa place !",
                  imageUrl = "https://example.com/image.png",
              ),
      )

  /**
   * Breaks if an incoming message fails to display author name, timestamp, avatar, or text content.
   */
  @Test
  fun displaysIncomingMessageWithUserCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        ChatMessageRow(
            message = incomingTextMessage,
            authorName = "Camille",
            authorUser = userCamille,
            isCurrentUser = false,
            formattedTime = "13:58",
        )
      }
    }

    composeTestRule.onNodeWithText("CAMILLE · 13:58").assertIsDisplayed()
    composeTestRule
        .onNodeWithText("On se retrouve à 18 h pour installer les tables ?")
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.AVATAR, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /**
   * Breaks if an incoming message without its author user shows an avatar, or loses its author line
   * or its text.
   */
  @Test
  fun displaysIncomingMessageWithoutUserCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        ChatMessageRow(
            message = incomingTextMessage,
            authorName = "Camille",
            authorUser = null,
            isCurrentUser = false,
            formattedTime = "13:58",
        )
      }
    }

    composeTestRule.onNodeWithText("CAMILLE · 13:58").assertIsDisplayed()
    composeTestRule
        .onNodeWithText("On se retrouve à 18 h pour installer les tables ?")
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.AVATAR, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /**
   * Breaks if an outgoing message fails to display author name, timestamp, avatar, or text content.
   */
  @Test
  fun displaysOutgoingMessageWithUserCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        ChatMessageRow(
            message = outgoingTextMessage,
            authorName = "Vous",
            authorUser = userCamille,
            isCurrentUser = true,
            formattedTime = "13:59",
        )
      }
    }

    composeTestRule.onNodeWithText("VOUS · 13:59").assertIsDisplayed()
    composeTestRule.onNodeWithText("Oui, je m'occupe de la grande salle.").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.AVATAR, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /**
   * Breaks if an outgoing message without its author user shows an avatar, or loses its author line
   * or its text.
   */
  @Test
  fun displaysOutgoingMessageWithoutUserCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        ChatMessageRow(
            message = outgoingTextMessage,
            authorName = "Vous",
            authorUser = null,
            isCurrentUser = true,
            formattedTime = "13:59",
        )
      }
    }

    composeTestRule.onNodeWithText("VOUS · 13:59").assertIsDisplayed()
    composeTestRule.onNodeWithText("Oui, je m'occupe de la grande salle.").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ChatMessageTestTags.AVATAR, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /**
   * Breaks if an incoming image message does not show its author line, its image or its caption.
   */
  @Test
  fun displaysIncomingImageMessageCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        ChatMessageRow(
            message = incomingImageMessage,
            authorName = "Camille",
            authorUser = userCamille,
            isCurrentUser = false,
            formattedTime = "13:58",
        )
      }
    }

    composeTestRule.onNodeWithText("CAMILLE · 13:58").assertIsDisplayed()
    composeTestRule.onNodeWithText("Chaque table à sa place !").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatMessageTestTags.MESSAGE_IMAGE).assertIsDisplayed()
  }

  /** Breaks if a voice message, which the row cannot show, still draws a message row. */
  @Test
  fun voiceMessageDisplaysRowAndPlayerCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        ChatMessageRow(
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
   * Breaks if the player of a voice message does not draw the bars of its note, but a flat line.
   */
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE) // Draws the waveform, so that it can be captured.
  fun voiceMessageDrawsTheBarsOfItsNote() {
    composeTestRule.setContent {
      AppTheme {
        Column {
          listOf(List(40) { 1f }, emptyList()).forEach { bars ->
            ChatMessageRow(
                message = voiceMessageWith(bars),
                authorName = "Camille",
                authorUser = userCamille,
                isCurrentUser = false,
                formattedTime = "14:00",
            )
          }
        }
      }
    }

    val (loud, flat) =
        composeTestRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .let { listOf(it[0], it[1]) }
            .map { it.captureToImage().toPixelMap() }
    // The corner of the flat waveform shows the bubble: everything else is drawn by the bars.
    val bubble = flat[0, 0]
    assertTrue(drawnPixels(loud, bubble) > drawnPixels(flat, bubble))
  }

  /** Breaks if the player of a voice message does not show how far the message was played. */
  @Test
  fun voiceMessageShowsHowFarItWasPlayed() {
    composeTestRule.setContent {
      AppTheme {
        ChatMessageRow(
            message = voiceMessageWith(List(40) { 1f }),
            authorName = "Camille",
            authorUser = userCamille,
            isCurrentUser = false,
            formattedTime = "14:00",
            isPlaying = true,
            position = Duration.ofSeconds(7),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_DURATION, useUnmergedTree = true)
        .assertTextEquals("0:07")
    composeTestRule
        .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        .assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ProgressBarRangeInfo,
                ProgressBarRangeInfo(0.5f, 0f..1f),
            )
        )
  }

  /** Breaks if tapping the waveform of a voice message does not move it to the place tapped. */
  @Test
  fun tappingTheWaveformOfAVoiceMessageMovesItThere() {
    var seekedTo: Duration? = null
    composeTestRule.setContent {
      AppTheme {
        ChatMessageRow(
            message = voiceMessageWith(List(40) { 1f }),
            authorName = "Camille",
            authorUser = userCamille,
            isCurrentUser = false,
            formattedTime = "14:00",
            onSeek = { seekedTo = it },
        )
      }
    }

    composeTestRule
        .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        .performTouchInput { click(center) }

    assertEquals(Duration.ofSeconds(7), seekedTo)
  }

  /** A voice message whose note has the [bars] as its waveform. */
  private fun voiceMessageWith(bars: List<Float>) =
      voiceMessage.copy(
          content =
              MessageContent.Voice(
                  VoiceNote(
                      "n1",
                      "https://x/n1.m4a",
                      Duration.ofSeconds(14),
                      ZonedDateTime.of(2026, 10, 17, 14, 0, 0, 0, ZoneOffset.UTC),
                      bars,
                  )
              )
      )

  // The same check, with 40 loud bars next to a note without bars, is in VoiceNoteSectionTest
  // (androidTest): the two test source sets cannot share it.
  /** How many pixels of [pixels] are not the [background] behind the waveform. */
  private fun drawnPixels(pixels: PixelMap, background: Color) =
      (0 until pixels.width).sumOf { x ->
        (0 until pixels.height).count { pixels[x, it] != background }
      }

  /** Breaks if the incoming message preview no longer shows its author line and its text. */
  @Test
  fun incomingMessagePreviewRendersSuccessfully() {
    composeTestRule.setContent { IncomingMessagePreview() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("KIM · 13:58").assertIsDisplayed()
    composeTestRule.onNodeWithText("Every table in the right place ?").assertIsDisplayed()
  }

  /** Breaks if the outgoing message preview no longer shows its author line and its text. */
  @Test
  fun outgoingMessagePreviewRendersSuccessfully() {
    composeTestRule.setContent { OutgoingMessagePreview() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("MANON · 13:59").assertIsDisplayed()
    composeTestRule.onNodeWithText("Chaque table à sa place !").assertIsDisplayed()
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

  /** Breaks if invoking the long click accessibility action on a message does not call onHold. */
  @Test
  fun messageRowLongClickAccessibilityActionTriggersOnHold() {
    var held = false
    composeTestRule.setContent {
      AppTheme {
        ChatMessageRow(
            message = incomingTextMessage,
            authorName = "Camille",
            authorUser = userCamille,
            isCurrentUser = false,
            formattedTime = "13:58",
            onHold = { held = true },
        )
      }
    }

    composeTestRule
        .onNodeWithText("On se retrouve à 18 h pour installer les tables ?")
        .performSemanticsAction(SemanticsActions.OnLongClick)

    assertTrue(held)
  }
}
