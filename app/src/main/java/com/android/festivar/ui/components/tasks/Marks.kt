// Written with the help of an AI coding assistant and reviewed line by line by the author.
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.theme.onPinContainer
import com.android.festivar.ui.theme.pinDoneContainer
import com.android.festivar.ui.theme.pinTakenContainer

/** The corner radius of a pin chip as a share of its size: 7dp on a 24dp chip. */
private const val CHIP_CORNER_RATIO = 7f / 24f

/** The size of the mark on a pin chip as a share of the chip. */
private const val CHIP_MARK_RATIO = 2f / 3f

/** The default size of a task pin. */
private val DefaultTaskPinSize = 24.dp

/** The intrinsic width and height of the mark vectors. */
private val MarkVectorSize = 24.dp

/** The side of the square viewport in which the mark vectors are drawn. */
private const val MARK_VIEWPORT_SIDE = 24f

/** The stroke width of the check mark, in viewport units. */
private const val CHECK_MARK_STROKE_WIDTH = 2.6f

/** The stroke width of the pennant's pole, in viewport units. */
private const val POLE_STROKE_WIDTH = 2.4f

/** The stroke width of the outline of the pennant's flag, in viewport units. */
private const val FLAG_STROKE_WIDTH = 1.2f

/** The stroke width of the pennant's ground ring, in viewport units. */
private const val RING_STROKE_WIDTH = 2.2f

/**
 * Which pin this is, which decides its drawing and what a screen reader says for it. "Open" is the
 * bare pennant in `onSurface`. "Mine" (`onPrimary` on `primary`), "taken" (ink on amber) and "done"
 * (an ink check mark on green) sit on a chip.
 */
enum class PinKind(val description: Int) {
  STRUCTURE(R.string.pin_open),
  MINE(R.string.pin_mine),
  TAKEN(R.string.pin_taken),
  DONE(R.string.pin_done),
}

/**
 * The pin of a task: the pennant, or a check mark for a done task. Map marker, task bullet, empty
 * state.
 */
@Composable
fun TaskPin(
    modifier: Modifier = Modifier,
    kind: PinKind = PinKind.STRUCTURE,
    size: Dp = DefaultTaskPinSize,
    contentDescription: String? = null,
) {
  val scheme = MaterialTheme.colorScheme
  // The chip colour (none for the bare open pin) and the tint of the mark. The pennant is ink in
  // the light theme for an open task as well: the other pins are told apart by their chip.
  val (chip, tint) =
      when (kind) {
        PinKind.STRUCTURE -> null to scheme.onSurface
        PinKind.MINE -> scheme.primary to scheme.onPrimary
        PinKind.TAKEN -> scheme.pinTakenContainer to onPinContainer
        PinKind.DONE -> scheme.pinDoneContainer to onPinContainer
      }
  val mark = if (kind == PinKind.DONE) CheckMark else Pennant
  if (chip == null) {
    Icon(
        imageVector = mark,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
    return
  }
  Box(
      modifier = modifier.size(size).background(chip, RoundedCornerShape(size * CHIP_CORNER_RATIO)),
      contentAlignment = Alignment.Center,
  ) {
    Icon(
        imageVector = mark,
        contentDescription = contentDescription,
        tint = tint,
        modifier = Modifier.size(size * CHIP_MARK_RATIO),
    )
  }
}

// A check mark for a done task. The black is a placeholder: Icon tints the whole vector.
private val CheckMark: ImageVector =
    ImageVector.Builder(
            "CheckMark",
            MarkVectorSize,
            MarkVectorSize,
            MARK_VIEWPORT_SIDE,
            MARK_VIEWPORT_SIDE,
        )
        .apply {
          path(
              stroke = SolidColor(Color.Black),
              strokeLineWidth = CHECK_MARK_STROKE_WIDTH,
              strokeLineCap = StrokeCap.Round,
              strokeLineJoin = StrokeJoin.Round,
          ) {
            moveTo(5f, 12.6f)
            lineTo(9.6f, 17.2f)
            lineTo(19f, 7.4f)
          }
        }
        .build()

// Pole, flag and ground ring. The black is a placeholder: Icon tints the whole vector.
private val Pennant: ImageVector =
    ImageVector.Builder(
            "Pennant",
            MarkVectorSize,
            MarkVectorSize,
            MARK_VIEWPORT_SIDE,
            MARK_VIEWPORT_SIDE,
        )
        .apply {
          path(
              stroke = SolidColor(Color.Black),
              strokeLineWidth = POLE_STROKE_WIDTH,
              strokeLineCap = StrokeCap.Round,
          ) {
            moveTo(9.2f, 3.2f)
            verticalLineTo(18.8f)
          }
          path(
              fill = SolidColor(Color.Black),
              stroke = SolidColor(Color.Black),
              strokeLineWidth = FLAG_STROKE_WIDTH,
              strokeLineJoin = StrokeJoin.Round,
          ) {
            moveTo(9.2f, 3.2f)
            lineTo(19.4f, 7.9f)
            lineTo(9.2f, 12.6f)
            close()
          }
          path(stroke = SolidColor(Color.Black), strokeLineWidth = RING_STROKE_WIDTH) {
            moveTo(4.6f, 19.6f)
            arcToRelative(4.6f, 2.3f, 0f, true, false, 9.2f, 0f)
            arcToRelative(4.6f, 2.3f, 0f, true, false, -9.2f, 0f)
            close()
          }
        }
        .build()
