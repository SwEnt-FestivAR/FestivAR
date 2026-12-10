// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.voicenote

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.audio.PendingRecording
import com.android.festivar.ui.components.layout.FixedBottomBar
import com.android.festivar.ui.theme.AppTheme
import java.time.Duration
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The waveform of the recording that waits to be sent, in the record bar. */
@RunWith(AndroidJUnit4::class)
class VoiceNoteWaitingWaveformTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Breaks if the waiting recording is drawn flat whatever was recorded. */
  @Test
  fun waitingRecordingIsDrawnWithItsWaveform() {
    var waveform by mutableStateOf(emptyList<Float>())
    composeTestRule.setContent {
      val state =
          VoiceNoteUiState(
              canManage = true,
              pending = PendingRecording.Waiting(Duration.ofSeconds(7), waveform),
          )
      AppTheme { FixedBottomBar { VoiceNoteRecordBar(state, VoiceNoteCallbacks.NoOp) } }
    }
    val flat = composeTestRule.onRoot().captureToImage().asAndroidBitmap()

    waveform = listOf(1f)
    val loud = composeTestRule.onRoot().captureToImage().asAndroidBitmap()

    assertFalse(flat.sameAs(loud))
  }
}
