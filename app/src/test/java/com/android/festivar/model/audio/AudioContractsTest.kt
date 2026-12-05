// Co-authored-by: Gemini
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.audio

import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AudioContractsTest {

  /** Breaks if an Audio with a zero or negative duration is accepted instead of refused. */
  @Test
  fun audio_init_nonPositiveDuration_throwsIllegalArgumentException() {
    val tempFile = File.createTempFile("test", ".m4a")
    assertThrows(IllegalArgumentException::class.java) {
      Audio(file = tempFile, duration = Duration.ZERO)
    }
    assertThrows(IllegalArgumentException::class.java) {
      Audio(file = tempFile, duration = Duration.ofSeconds(-1))
    }
    tempFile.delete()
  }

  /** Breaks if VoiceRecorderException loses its message or its cause. */
  @Test
  fun voiceRecorderException_createsCorrectly() {
    val cause = RuntimeException("Cause")
    val exception = VoiceRecorderException("Error message", cause)
    assertEquals("Error message", exception.message)
    assertEquals(cause, exception.cause)

    val exceptionNoCause = VoiceRecorderException("Error message")
    assertEquals("Error message", exceptionNoCause.message)
  }

  /** Breaks if RecorderState.Recording no longer keeps the elapsed time it was given. */
  @Test
  fun recorderState_subtypesWork() {
    val idle = RecorderState.Idle
    val recording = RecorderState.Recording(Duration.ofSeconds(5))
    assertEquals(RecorderState.Idle, idle)
    assertEquals(5L, recording.elapsed.seconds)
    assertNotNull(recording.toString())
    assertNotNull(recording.hashCode())
  }

  /** Breaks if a PlayerState subtype no longer keeps the audio URL it was given. */
  @Test
  fun playerState_subtypesWork() {
    val idle = PlayerState.Idle
    val playing = PlayerState.Playing("url1")
    val paused = PlayerState.Paused("url3")
    val failed = PlayerState.Failed("url2")

    assertEquals(PlayerState.Idle, idle)
    assertEquals("url1", playing.audioUrl)
    assertEquals("url3", paused.audioUrl)
    assertNotNull(paused.toString())
    assertNotNull(paused.hashCode())
    assertEquals("url2", failed.audioUrl)
    assertNotNull(playing.toString())
    assertNotNull(playing.hashCode())
    assertNotNull(failed.toString())
    assertNotNull(failed.hashCode())
  }
}
