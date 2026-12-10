// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.voicenote

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.audio.PendingRecording
import com.android.festivar.model.audio.RecorderState
import com.android.festivar.ui.components.layout.FixedBottomBar
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.theme.AppTheme
import java.time.Duration
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The record bar of the voice note and its send dialog, running on Robolectric. */
@RunWith(AndroidJUnit4::class)
class VoiceNoteRecordBarRobolectricTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun text(id: Int, vararg args: Any) =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  /** Breaks if the release hint shares a line with the time instead of being under it. */
  @Test
  fun releaseHintIsOnItsOwnLineUnderTheTime() {
    val state =
        VoiceNoteUiState(
            canManage = true,
            recorder = RecorderState.Recording(Duration.ofSeconds(3)),
        )
    composeTestRule.setContent {
      AppTheme { FixedBottomBar { VoiceNoteRecordBar(state, VoiceNoteCallbacks.NoOp) } }
    }

    val time = composeTestRule.onNodeWithText(text(R.string.voice_note_recording, "0:03"))
    val hint = composeTestRule.onNodeWithText(text(R.string.voice_note_release_to_stop))

    time.assertIsDisplayed()
    hint.assertIsDisplayed()
    assertTrue(hint.getUnclippedBoundsInRoot().top >= time.getUnclippedBoundsInRoot().bottom)
  }

  /** Breaks if a voice note can be recorded offline, or the button stays greyed back online. */
  @Test
  fun recordButtonIsGreyedOfflineAndEnabledBackOnline() {
    val isOnline = mutableStateOf(false)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides isOnline.value) {
        AppTheme {
          FixedBottomBar {
            VoiceNoteRecordBar(VoiceNoteUiState(canManage = true), VoiceNoteCallbacks.NoOp)
          }
        }
      }
    }
    val record = composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.VOICE_NOTE_RECORD)

    record.assertIsNotEnabled()
    isOnline.value = true
    record.assertIsEnabled()
  }

  /** Breaks if a voice note that could not be sent can be retried offline, or not back online. */
  @Test
  fun retryOfAFailedSendIsGreyedOfflineAndEnabledBackOnline() {
    val isOnline = mutableStateOf(false)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides isOnline.value) {
        AppTheme {
          FixedBottomBar {
            VoiceNoteRecordBar(
                VoiceNoteUiState(canManage = true, sendFailed = true),
                VoiceNoteCallbacks.NoOp,
            )
          }
        }
      }
    }
    val retry = composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.SEND_RETRY)

    retry.assertIsNotEnabled()
    isOnline.value = true
    retry.assertIsEnabled()
  }

  /**
   * Breaks if Send of a recording that waits can be tapped offline, or if the recording cannot be
   * cancelled offline.
   */
  @Test
  fun sendOfAWaitingRecordingIsGreyedOfflineButCancelWorks() {
    val isOnline = mutableStateOf(false)
    var cancelled = false
    val callbacks =
        VoiceNoteCallbacks(
            onTogglePlay = {},
            onSeek = {},
            onDelete = {},
            onConfirmDelete = {},
            onDismissDelete = {},
            onRecordStart = {},
            onRecordRelease = {},
            onConfirmSend = {},
            onCancelSend = { cancelled = true },
            onDismissRecordingFailed = {},
            onRetry = {},
            onOpenSettings = {},
        )
    val state =
        VoiceNoteUiState(
            canManage = true,
            pending = PendingRecording.Waiting(Duration.ofSeconds(4)),
        )
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides isOnline.value) {
        AppTheme { VoiceNoteSection(state, callbacks, ownerName = "Camille") }
      }
    }
    val send = composeTestRule.onNodeWithTag(VoiceNoteTestTags.CONFIRM_SEND_BUTTON)

    send.assertIsNotEnabled()
    isOnline.value = true
    send.assertIsEnabled()
    isOnline.value = false
    composeTestRule.onNodeWithTag(VoiceNoteTestTags.CANCEL_SEND_BUTTON).performClick()
    assertTrue(cancelled)
  }
}
