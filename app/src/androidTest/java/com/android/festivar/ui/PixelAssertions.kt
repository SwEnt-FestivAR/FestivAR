// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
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
