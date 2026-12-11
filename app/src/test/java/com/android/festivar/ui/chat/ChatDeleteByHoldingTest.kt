// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OfflineTestTags
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.voicenote.VoiceNoteTestTags
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests of deleting a chat message by holding it. */
@RunWith(AndroidJUnit4::class)
class ChatDeleteByHoldingTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val deleted = mutableListOf<String>()
  private val played = mutableListOf<String>()
  private val seeked = mutableListOf<String>()

  private val sentAt = ZonedDateTime.of(2026, 10, 17, 13, 58, 0, 0, ZoneOffset.UTC)

  private fun text(id: String, authorId: String, body: String) =
      ChatMessage(id, authorId, sentAt, MessageContent.Text(body))

  private val voice =
      ChatMessage(
          "voice",
          ME,
          sentAt,
          MessageContent.Voice(VoiceNote("n", VOICE_URL, VOICE_LENGTH, sentAt, WAVEFORM)),
      )

  private var shown by mutableStateOf(emptyList<ChatMessage>())
  private val isOnline = mutableStateOf(true)
  private val errorMsg = mutableStateOf<Int?>(null)
  private var retries = 0

  private fun show(vararg messages: ChatMessage) {
    shown = messages.toList()
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides isOnline.value) {
        AppTheme {
          ChatContent(
              state =
                  ChatUiState(
                      chat = Chat("c1", "e1", messages = shown, members = listOf(ME)),
                      isLoading = false,
                      isMember = true,
                      errorMsg = errorMsg.value,
                  ),
              currentUserId = ME,
              onDeleteMessage = deleted::add,
              onTogglePlay = played::add,
              onRetry = { retries++ },
              onSeek = { url, _ -> seeked.add(url) },
          )
        }
      }
    }
  }

  private fun hold(body: String) =
      composeTestRule.onNodeWithText(body).performTouchInput { longClick() }

  private fun sheetButton(tag: String) = composeTestRule.onNodeWithTag(tag)

  private fun assertNoSheet() = sheetButton(ChatDeleteSheetTestTags.CONFIRM).assertDoesNotExist()

  private fun waveform() =
      composeTestRule.onNode(
          SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
      )

  private fun rows() = composeTestRule.onAllNodesWithTag(ChatMessageTestTags.MESSAGE_ROW)

  /** Breaks if holding one of my messages does not delete that message once confirmed. */
  @Test
  fun holdingMyMessageAndConfirmingDeletesIt() {
    show(text("first", ME, "First"), text("second", ME, "Second"))
    assertNoSheet()

    hold("First")
    sheetButton(ChatDeleteSheetTestTags.CONFIRM).performClick()

    assertEquals(listOf("first"), deleted)
    assertNoSheet()
  }

  /** Breaks if the held message cannot be told apart from the others while the sheet is open. */
  @Test
  fun onlyTheHeldMessageIsSelected() {
    show(text("first", ME, "First"), text("second", ME, "Second"))

    hold("Second")

    rows()[1].assertIsSelected()
    rows()[0].assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
  }

  /** Breaks if keeping the message deletes it or leaves the sheet open. */
  @Test
  fun keepingTheMessageDeletesNothing() {
    show(text("mine", ME, "Mine"))

    hold("Mine")
    sheetButton(ChatDeleteSheetTestTags.KEEP).performClick()

    assertNoSheet()
    assertEquals(emptyList<String>(), deleted)
  }

  /** Breaks if Back leaves the chat or deletes instead of closing the sheet. */
  @Test
  fun backClosesTheSheet() {
    show(text("mine", ME, "Mine"))

    hold("Mine")
    Espresso.pressBack()

    assertNoSheet()
    assertEquals(emptyList<String>(), deleted)
  }

  /** Breaks if a tap outside the sheet does not keep the message. */
  @Test
  fun tappingAnotherMessageClosesTheSheet() {
    show(text("theirs", OTHER, "Theirs"), text("mine", ME, "Mine"))

    hold("Mine")
    composeTestRule.onNodeWithText("Theirs").performClick()

    assertNoSheet()
    assertEquals(emptyList<String>(), deleted)
  }

  /** Breaks if a tap on another of my messages does not keep the held one. */
  @Test
  fun tappingAnotherOfMyMessagesClosesTheSheet() {
    show(text("first", ME, "First"), text("second", ME, "Second"))

    hold("First")
    composeTestRule.onNodeWithText("Second").performClick()

    assertNoSheet()
    assertEquals(emptyList<String>(), deleted)
  }

  /** Breaks if the message of someone else can be held or offers to delete it. */
  @Test
  fun someoneElsesMessageCannotBeDeleted() {
    show(text("theirs", OTHER, "Theirs"))

    hold("Theirs")

    assertNoSheet()
    composeTestRule
        .onNodeWithText("Theirs")
        .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CustomActions))
  }

  /** Breaks if a screen reader has no way to delete a message but a long press. */
  @Test
  fun screenReadersGetADeleteAction() {
    show(text("mine", ME, "Mine"))

    val actions =
        composeTestRule
            .onNodeWithText("Mine")
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
    composeTestRule.runOnIdle { actions.single { it.label == "Delete message" }.action() }
    sheetButton(ChatDeleteSheetTestTags.CONFIRM).performClick()

    assertEquals(listOf("mine"), deleted)
  }

  /** Breaks if a tap on a voice message no longer plays it, or selects it for deletion. */
  @Test
  fun tappingAVoiceMessagePlaysIt() {
    show(voice)

    sheetButton(VoiceNoteTestTags.VOICE_NOTE_PLAY).performClick()

    assertEquals(listOf(VOICE_URL), played)
    assertNoSheet()
  }

  /** Breaks if a play button still plays while the sheet is open. */
  @Test
  fun tappingPlayWhileHoldingOnlyClosesTheSheet() {
    show(text("mine", ME, "Mine"), voice)

    hold("Mine")
    sheetButton(VoiceNoteTestTags.VOICE_NOTE_PLAY).performClick()

    assertNoSheet()
    assertEquals(emptyList<String>(), played)
  }

  /** Breaks if a voice message cannot be deleted by holding it. */
  @Test
  fun holdingAVoiceMessageOffersToDeleteIt() {
    show(voice)

    sheetButton("chatMessageVoicePlayer").performTouchInput { longClick(centerRight) }
    sheetButton(ChatDeleteSheetTestTags.CONFIRM).performClick()

    assertEquals(listOf("voice"), deleted)
    assertEquals(emptyList<String>(), played)
  }

  /**
   * Breaks if holding a voice message by its waveform does not offer to delete it, or moves the
   * note when the finger is lifted.
   */
  @Test
  fun holdingAVoiceMessageByItsWaveformOffersToDeleteItWithoutMovingIt() {
    show(voice)

    waveform().performTouchInput { longClick(center) }

    sheetButton(ChatDeleteSheetTestTags.CONFIRM).assertIsDisplayed()
    assertEquals(emptyList<String>(), seeked)
  }

  /** Breaks if a tap on a waveform still moves the note while the sheet is open. */
  @Test
  fun tappingAWaveformWhileHoldingOnlyClosesTheSheet() {
    show(text("mine", ME, "Mine"), voice)

    hold("Mine")
    waveform().performTouchInput { click(center) }

    assertNoSheet()
    assertEquals(emptyList<String>(), seeked)
  }

  /** Breaks if the sheet leaves the held message hidden under it. */
  @Test
  fun heldMessageStaysVisibleAboveTheSheet() {
    show(*Array(MORE_THAN_A_SCREEN) { text("m$it", ME, "Message $it") })

    hold(LAST_MESSAGE)

    composeTestRule.onNodeWithText(LAST_MESSAGE).assertIsDisplayed()
  }

  /** Breaks if a message that arrives scrolls the held one out of sight. */
  @Test
  fun anArrivingMessageDoesNotScrollTheHeldOneAway() {
    show(*Array(MORE_THAN_A_SCREEN) { text("m$it", ME, "Message $it") })

    hold(LAST_MESSAGE)
    composeTestRule.runOnIdle {
      shown += List(MORE_THAN_A_SCREEN) { text("new$it", OTHER, "New $it") }
    }

    composeTestRule.onNodeWithText(LAST_MESSAGE).assertIsDisplayed()
  }

  /**
   * Breaks if a message can be deleted offline, or the delete sheet cannot be opened or kept
   * offline.
   */
  @Test
  fun offlineTheSheetOpensAndKeepsButCannotDelete() {
    isOnline.value = false
    show(text("mine", ME, "Mine"))

    hold("Mine")
    sheetButton(ChatDeleteSheetTestTags.CONFIRM).assertIsNotEnabled().performClick()

    sheetButton(OfflineTestTags.reason(OfflineReason.NEEDS_SERVER)).assertIsDisplayed()
    assertEquals(emptyList<String>(), deleted)
    sheetButton(ChatDeleteSheetTestTags.KEEP).assertIsEnabled().performClick()
    assertNoSheet()
    assertEquals(emptyList<String>(), deleted)
  }

  /** Breaks if Delete stays greyed out once back online. */
  @Test
  fun deleteComesBackOnceOnline() {
    isOnline.value = false
    show(text("mine", ME, "Mine"))
    hold("Mine")
    sheetButton(ChatDeleteSheetTestTags.CONFIRM).assertIsNotEnabled()

    isOnline.value = true

    sheetButton(OfflineTestTags.reason(OfflineReason.NEEDS_SERVER)).assertDoesNotExist()
    sheetButton(ChatDeleteSheetTestTags.CONFIRM).assertIsEnabled().performClick()
    assertEquals(listOf("mine"), deleted)
  }

  /**
   * Breaks if Retry of a failed deletion can be tapped offline, or greying it also greys the load
   * Retry or keeps it greyed once back online.
   */
  @Test
  fun retryOfAFailedDeletionWaitsForTheConnection() {
    isOnline.value = false
    errorMsg.value = R.string.chat_delete_message_failed
    show(text("mine", ME, "Mine"))
    sheetButton(RetryButtonTestTags.BUTTON).assertIsNotEnabled()

    errorMsg.value = R.string.chat_load_failed
    sheetButton(RetryButtonTestTags.BUTTON).assertIsEnabled().performClick()
    assertEquals(1, retries)

    errorMsg.value = R.string.chat_delete_message_failed
    isOnline.value = true
    sheetButton(RetryButtonTestTags.BUTTON).assertIsEnabled()
  }

  private companion object {
    const val ME = "me"
    const val OTHER = "other"
    const val VOICE_URL = "https://x/note.m4a"
    const val MORE_THAN_A_SCREEN = 30
    const val LAST_MESSAGE = "Message ${MORE_THAN_A_SCREEN - 1}"
    val VOICE_LENGTH: Duration = Duration.ofSeconds(8)
    val WAVEFORM = List(40) { 0.5f }
  }
}
