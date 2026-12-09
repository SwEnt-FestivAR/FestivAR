// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.audio

/** How many bars the waveform of a voice note has, whatever the length of the recording. */
const val WAVEFORM_BAR_COUNT = 40

/**
 * The loudest value [android.media.MediaRecorder.getMaxAmplitude] can return: it reads 16-bit
 * samples.
 */
internal const val MAX_AMPLITUDE = Short.MAX_VALUE.toInt()

/**
 * Reduces the [amplitudes] sampled during a recording to exactly [WAVEFORM_BAR_COUNT] bars between
 * 0 and 1. A bar is the loudest sample of its share of the recording, so a short loud sound stays
 * visible. With fewer samples than bars, neighbouring bars repeat a sample. No sample at all, as
 * when the level could never be read, gives no bars, so that it is not mistaken for silence.
 */
internal fun toWaveformBars(amplitudes: List<Int>): List<Float> {
  if (amplitudes.isEmpty()) return emptyList()

  // The clamp is needed: a device may report 32768, and a bar above 1 would make VoiceNote refuse
  // the note after its audio is uploaded, losing it.
  return amplitudes
      .map { (it.toFloat() / MAX_AMPLITUDE).coerceIn(0f, 1f) }
      .resampledTo(WAVEFORM_BAR_COUNT)
}

/**
 * Exactly [count] values: each one is the loudest of its share of the list, so a short loud sound
 * stays visible. With fewer values than [count], neighbours repeat a value. The list must not be
 * empty, unless [count] is 0.
 */
internal fun List<Float>.resampledTo(count: Int): List<Float> =
    List(count) { index ->
      val from = index * size / count
      subList(from, maxOf(from + 1, (index + 1) * size / count)).max()
    }
