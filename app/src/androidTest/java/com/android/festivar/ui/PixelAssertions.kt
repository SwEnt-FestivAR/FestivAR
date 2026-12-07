// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import kotlin.math.abs

/** Two channels closer than 2/255: the dark surface and the ink are 5/255 apart, so no wider. */
private const val TOLERANCE = 2f / 255f

/** Whether [this] and [other] differ by at most two 8-bit steps on every channel. */
internal fun Color.isNear(other: Color): Boolean =
    abs(red - other.red) <= TOLERANCE &&
        abs(green - other.green) <= TOLERANCE &&
        abs(blue - other.blue) <= TOLERANCE

/** Whether some pixel of the [rows] of the map (all by default) is [isNear] to [color]. */
internal fun PixelMap.hasPixelNear(color: Color, rows: IntRange = 0 until height): Boolean =
    rows.any { y ->
      (0 until width).any { x -> this[x, y].isNear(color) }
    }

/** The style this text node is laid out with. Call it on the Text node, in the unmerged tree. */
private fun SemanticsNodeInteraction.textStyle(): TextStyle {
  val layouts = mutableListOf<TextLayoutResult>()
  fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
  return layouts.single().layoutInput.style
}

/**
 * The colour this text node is laid out with: its own, its style's, or the content colour it
 * inherited. Call it on the Text node itself, found in the unmerged tree.
 */
internal fun SemanticsNodeInteraction.textColor(): Color = textStyle().color

/** The decoration this text node is laid out with, or null when it has none. */
internal fun SemanticsNodeInteraction.textDecoration(): TextDecoration? = textStyle().textDecoration
