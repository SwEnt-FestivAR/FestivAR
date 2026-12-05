// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.voicenote

import org.junit.Assert.assertEquals
import org.junit.Test

/** The waveform of a voice note: how its bars are fitted to the room it has. */
class VoiceWaveformTest {

  /** Breaks if the bars of a note change when there is room for exactly all of them. */
  @Test
  fun keepsTheBarsWhenThereIsRoomForAll() {
    assertEquals(listOf(0.1f, 0.5f, 0.9f), fitBars(listOf(0.1f, 0.5f, 0.9f), 3))
  }

  /** Breaks if a narrow waveform drops the loudest bar of a group instead of keeping it. */
  @Test
  fun keepsTheLoudestBarOfEachGroupWhenThereIsLessRoom() {
    assertEquals(listOf(0.9f, 0.4f), fitBars(listOf(0.1f, 0.9f, 0.4f, 0.2f), 2))
  }

  /** Breaks if a wide waveform does not repeat the bars, in order, to fill its room. */
  @Test
  fun repeatsTheBarsWhenThereIsMoreRoom() {
    assertEquals(listOf(0.2f, 0.2f, 0.8f, 0.8f), fitBars(listOf(0.2f, 0.8f), 4))
  }

  /** Breaks if a note without bars is not drawn as a flat waveform that fills the room. */
  @Test
  fun givesAFlatWaveformWithoutBars() {
    assertEquals(List(5) { 0f }, fitBars(emptyList(), 5))
  }

  /** Breaks if a waveform with no room for a single bar crashes or still gives bars. */
  @Test
  fun givesNoBarWithoutRoom() {
    assertEquals(emptyList<Float>(), fitBars(listOf(0.5f), 0))
    assertEquals(emptyList<Float>(), fitBars(emptyList(), 0))
  }
}
