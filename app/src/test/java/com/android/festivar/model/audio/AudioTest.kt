// Co-authored-by: Gemini <gemini@google.com>
package com.android.festivar.model.audio

import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AudioTest {

  private val tempFile = File.createTempFile("sample", ".m4a")

  /** Breaks if an Audio no longer keeps its file, file name or duration. */
  @Test
  fun init_withValidFileAndPositiveDuration_succeeds() {
    val audio =
        Audio(
            file = tempFile,
            duration = Duration.ofSeconds(5),
        )
    assertEquals(tempFile, audio.file)
    assertEquals(tempFile.name, audio.fileName)
    assertEquals(Duration.ofSeconds(5), audio.duration)
  }

  /** Breaks if an Audio with a zero duration is accepted or refused with another message. */
  @Test
  fun init_withZeroDuration_throwsIllegalArgumentException() {
    val exception =
        assertThrows(IllegalArgumentException::class.java) {
          Audio(file = tempFile, duration = Duration.ZERO)
        }
    assertEquals("The duration must be positive.", exception.message)
  }

  /** Breaks if an Audio with a negative duration is accepted or refused with another message. */
  @Test
  fun init_withNegativeDuration_throwsIllegalArgumentException() {
    val exception =
        assertThrows(IllegalArgumentException::class.java) {
          Audio(file = tempFile, duration = Duration.ofMillis(-1))
        }
    assertEquals("The duration must be positive.", exception.message)
  }
}
