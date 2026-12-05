// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.voicenote

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.model.audio.WAVEFORM_BAR_COUNT
import com.android.festivar.ui.theme.AppTheme

private val BAR_WIDTH = 3.dp
private val BAR_GAP = 3.dp
private val MAX_BAR_HEIGHT = 22.dp
private val THUMB_RADIUS = 6.dp
private val PRESSED_THUMB_RADIUS = 9.dp
private val THUMB_COLOR = Color(0xFF34B7F1)

/**
 * The waveform of a voice note: as many bars as the width allows, centred vertically.
 *
 * @param bars The loudness of the note as bars between 0 and 1. The waveform is flat without any.
 * @param progress How much of the note was played, between 0 and 1. The bars played are darker.
 * @param showThumb Whether a round thumb marks the [progress].
 * @param isPressed Whether the user holds the thumb, which makes it bigger.
 */
@Composable
internal fun VoiceWaveform(
    bars: List<Float>,
    modifier: Modifier = Modifier,
    progress: Float = 0f,
    showThumb: Boolean = false,
    isPressed: Boolean = false,
) {
  val played = MaterialTheme.colorScheme.onSurface
  val remaining = MaterialTheme.colorScheme.onSurfaceVariant
  val thumbRadius by
      animateDpAsState(if (isPressed) PRESSED_THUMB_RADIUS else THUMB_RADIUS, label = "thumbRadius")
  Canvas(modifier.height(MAX_BAR_HEIGHT).progressSemantics(progress)) {
    val barWidth = BAR_WIDTH.toPx()
    val gap = BAR_GAP.toPx()
    // The last bar has no gap after it.
    val count = ((size.width + gap) / (barWidth + gap)).toInt()
    fitBars(bars, count).forEachIndexed { index, level ->
      // A silent bar is still drawn, as a dot.
      val barHeight = maxOf(level * size.height, barWidth)
      drawRoundRect(
          color = if ((index + 0.5f) / count < progress) played else remaining,
          topLeft = Offset(index * (barWidth + gap), (size.height - barHeight) / 2),
          size = Size(barWidth, barHeight),
          cornerRadius = CornerRadius(barWidth / 2),
      )
    }
    if (showThumb) {
      val thumbX = progress.coerceIn(0f, 1f) * size.width
      drawCircle(THUMB_COLOR, thumbRadius.toPx(), Offset(thumbX, size.height / 2))
    }
  }
}

/**
 * Fits [bars] into exactly [count] bars. With less room, neighbours are grouped and the loudest one
 * is kept; with more room, bars are repeated. Without any bar, the result is flat.
 */
internal fun fitBars(bars: List<Float>, count: Int): List<Float> {
  if (bars.isEmpty()) return List(count) { 0f }
  return List(count) { index ->
    val from = index * bars.size / count
    val to = maxOf(from + 1, (index + 1) * bars.size / count)
    bars.subList(from, to).max()
  }
}

@Preview(showBackground = true)
@Composable
internal fun VoiceWaveformPreview() {
  AppTheme {
    VoiceWaveform(
        bars = List(WAVEFORM_BAR_COUNT) { (it * 7 % 10 + 1) / 10f },
        modifier = Modifier.padding(20.dp).width(160.dp),
        progress = 0.5f,
        showThumb = true,
    )
  }
}
