// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.voicenote

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.audio.RecorderState
import com.android.festivar.ui.components.layout.FixedBottomBar
import com.android.festivar.ui.theme.AppTheme
import java.time.Duration
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The record bar of the voice note, running on Robolectric. */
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
}
