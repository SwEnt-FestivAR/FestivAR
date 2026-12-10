// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformTest {

  /** Breaks if the number of bars depends on how many samples were taken. */
  @Test
  fun toWaveformBars_alwaysGivesTheFixedNumberOfBars() {
    listOf(1, 5, WAVEFORM_BAR_COUNT, 41, 1_000).forEach { count ->
      assertEquals(WAVEFORM_BAR_COUNT, toWaveformBars(List(count) { 100 }).size)
    }
  }

  /** Breaks if a bar leaves the range 0 to 1, for the quietest and the loudest amplitude. */
  @Test
  fun toWaveformBars_keepsEveryBarBetweenZeroAndOne() {
    val bars = toWaveformBars(List(100) { if (it % 2 == 0) 0 else MAX_AMPLITUDE })

    assertTrue(bars.all { it in 0f..1f })
    assertEquals(1f, bars.max(), 0f)
  }

  /** Breaks if a silent recording gives a bar above zero or fewer bars than the others. */
  @Test
  fun toWaveformBars_givesSilentBarsForSilence() {
    assertEquals(List(WAVEFORM_BAR_COUNT) { 0f }, toWaveformBars(List(80) { 0 }))
  }

  /** Breaks if a recording without any sample looks like silence instead of an unknown level. */
  @Test
  fun toWaveformBars_givesNoBarForNoSample() {
    assertEquals(emptyList<Float>(), toWaveformBars(emptyList()))
  }

  /** Breaks if a short loud sound is averaged away instead of staying visible in its bar. */
  @Test
  fun toWaveformBars_keepsTheLoudestSampleOfEachBar() {
    val samples = MutableList(WAVEFORM_BAR_COUNT * 2) { 0 }
    samples[3] = MAX_AMPLITUDE

    val bars = toWaveformBars(samples)

    assertEquals(0f, bars[0], 0f)
    assertEquals(1f, bars[1], 0f)
    assertEquals(0f, bars[2], 0f)
  }

  /** Breaks if an amplitude above the maximum gives a bar above 1, which would lose the note. */
  @Test
  fun toWaveformBars_clampsAnAmplitudeAboveTheMaximum() {
    val bars = toWaveformBars(List(WAVEFORM_BAR_COUNT) { MAX_AMPLITUDE + 1 })

    assertEquals(List(WAVEFORM_BAR_COUNT) { 1f }, bars)
  }

  /** Breaks if the bars no longer follow the recording in time order. */
  @Test
  fun toWaveformBars_keepsTheOrderOfTheRecording() {
    val bars = toWaveformBars(List(WAVEFORM_BAR_COUNT) { it * 100 })

    assertEquals(bars.sorted(), bars)
    assertEquals(0f, bars.first(), 0f)
  }

  /** Breaks if fewer samples than bars leave a bar out instead of repeating a sample. */
  @Test
  fun toWaveformBars_withFewSamples_repeatsThemInOrder() {
    val bars = toWaveformBars(listOf(0, MAX_AMPLITUDE))

    assertEquals(0f, bars.first(), 0f)
    assertEquals(1f, bars.last(), 0f)
  }

  /** Breaks if the values change when there are exactly as many as asked. */
  @Test
  fun resampledTo_keepsTheValuesWhenThereAreAsManyAsAsked() {
    assertEquals(listOf(0.1f, 0.5f, 0.9f), listOf(0.1f, 0.5f, 0.9f).resampledTo(3))
  }

  /** Breaks if fewer values drop the loudest one of a group instead of keeping it. */
  @Test
  fun resampledTo_keepsTheLoudestValueOfEachGroupWhenFewerAreAsked() {
    assertEquals(listOf(0.9f, 0.4f), listOf(0.1f, 0.9f, 0.4f, 0.2f).resampledTo(2))
  }

  /** Breaks if more values do not repeat the values, in order. */
  @Test
  fun resampledTo_repeatsTheValuesWhenMoreAreAsked() {
    assertEquals(listOf(0.2f, 0.2f, 0.8f, 0.8f), listOf(0.2f, 0.8f).resampledTo(4))
  }

  /** Breaks if asking for no value crashes or still gives values. */
  @Test
  fun resampledTo_givesNoValueWhenNoneIsAsked() {
    assertEquals(emptyList<Float>(), listOf(0.5f).resampledTo(0))
    assertEquals(emptyList<Float>(), emptyList<Float>().resampledTo(0))
  }
}
