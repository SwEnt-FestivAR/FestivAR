// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.theme.onPriorityHighContainer
import com.android.festivar.ui.theme.onPriorityLowContainer
import com.android.festivar.ui.theme.onPriorityMediumContainer
import com.android.festivar.ui.theme.onPriorityUrgentContainer
import com.android.festivar.ui.theme.priorityHighContainer
import com.android.festivar.ui.theme.priorityLowContainer
import com.android.festivar.ui.theme.priorityMediumContainer
import com.android.festivar.ui.theme.priorityUrgentContainer

/** The height of a pill. */
private val PillHeight = 24.dp

/** The border width of an outlined pill. */
private val PillBorderWidth = 1.dp

/** The horizontal padding of a pill. */
private val PillHorizontalPadding = 8.dp

/** Look of a [StatusPill], from the status pills of the design. */
enum class PillStyle {
  /** White with a thin border, e.g. "Closed". */
  OUTLINED,
  /** Light lime, e.g. "7 tasks open". */
  LIME,
  /** Ink with light text, e.g. "Ongoing". */
  INK,
  /** Muted grey, e.g. "Open". */
  MUTED,
  /** Amber, e.g. "Taken". */
  AMBER,
  /** Error red, e.g. "Urgent". */
  ERROR,
  /** Light blue, e.g. a low priority. */
  BLUE,
  /** Light yellow, e.g. a medium priority. */
  YELLOW,
  /** Light orange, e.g. a high priority. */
  ORANGE,
  /** Light red, e.g. an urgent priority. */
  RED,
}

/**
 * Status pill of the design, showing [label] with the given [style].
 *
 * The examples in [PillStyle] are only suggestions: each screen chooses the style that fits its own
 * statuses, e.g. the event details show "Open" as [PillStyle.LIME].
 */
@Composable
fun StatusPill(label: String, style: PillStyle, modifier: Modifier = Modifier) {
  val colors = MaterialTheme.colorScheme
  val (container, content) =
      when (style) {
        PillStyle.OUTLINED -> colors.surfaceContainerLowest to colors.onSurface
        PillStyle.LIME -> colors.primaryContainer to colors.onPrimaryContainer
        PillStyle.INK -> colors.secondaryContainer to colors.onSecondaryContainer
        PillStyle.MUTED -> colors.surfaceContainerHigh to colors.onSurface
        PillStyle.AMBER -> colors.tertiaryContainer to colors.onTertiaryContainer
        PillStyle.ERROR -> colors.errorContainer to colors.onErrorContainer
        PillStyle.BLUE -> colors.priorityLowContainer to colors.onPriorityLowContainer
        PillStyle.YELLOW -> colors.priorityMediumContainer to colors.onPriorityMediumContainer
        PillStyle.ORANGE -> colors.priorityHighContainer to colors.onPriorityHighContainer
        PillStyle.RED -> colors.priorityUrgentContainer to colors.onPriorityUrgentContainer
      }
  Box(
      contentAlignment = Alignment.Center,
      modifier =
          modifier
              .height(PillHeight)
              .background(container, CircleShape)
              .then(
                  if (style == PillStyle.OUTLINED)
                      Modifier.border(PillBorderWidth, colors.outlineVariant, CircleShape)
                  else Modifier
              )
              .padding(horizontal = PillHorizontalPadding),
  ) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = content,
        maxLines = 1,
    )
  }
}

@Preview(showBackground = true)
@Composable
private fun StatusPillPreview() {
  AppTheme {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(8.dp)) {
      StatusPill(label = "Closed", style = PillStyle.OUTLINED)
      StatusPill(label = "7 tasks open", style = PillStyle.LIME)
      StatusPill(label = "Ongoing", style = PillStyle.INK)
      StatusPill(label = "Open", style = PillStyle.MUTED)
      StatusPill(label = "Taken", style = PillStyle.AMBER)
      StatusPill(label = "Urgent", style = PillStyle.ERROR)
    }
  }
}
