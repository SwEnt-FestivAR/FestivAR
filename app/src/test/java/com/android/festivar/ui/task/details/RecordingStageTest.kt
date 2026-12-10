// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.details

import com.android.festivar.model.audio.Audio
import com.android.festivar.model.audio.PendingRecording
import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingStageTest {
  /**
   * Breaks if a waiting or sending recording is not pending with its duration, or another stage is
   * pending.
   */
  @Test
  fun pending_returnsWaitingAndSendingRecordings_onlyForHeldStages() {
    val duration = Duration.ofSeconds(7)
    val audio = Audio(File("recording.m4a"), duration)

    assertEquals(PendingRecording.Waiting(duration), RecordingStage.Waiting(audio).pending)
    assertEquals(PendingRecording.Sending(duration), RecordingStage.Sending(audio).pending)
    assertEquals(null, RecordingStage.Idle.pending)
    assertEquals(null, RecordingStage.Failed.pending)
    assertEquals(null, RecordingStage.SendFailed(audio).pending)
  }

  /** Breaks if a waiting recording loses its bars, or silence and no samples become the same. */
  @Test
  fun pending_keepsTheWaveformOfAWaitingRecording() {
    val duration = Duration.ofSeconds(7)
    for (waveform in listOf(listOf(0.25f, 1f), listOf(0f, 0f), emptyList())) {
      val audio = Audio(File("recording.m4a"), duration, waveform)

      assertEquals(
          PendingRecording.Waiting(duration, waveform),
          RecordingStage.Waiting(audio).pending,
      )
    }
  }
}
