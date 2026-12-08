// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import com.android.festivar.model.map.geometry.normalizeDegrees
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The shortest horizontal forward vector [anchorHeadingDegrees] gives a heading for. For a unit
 * vector it leaves out a camera that looks within about 6 degrees of straight up or down, whose
 * direction on the ground is mostly noise.
 */
const val MIN_HORIZONTAL_FORWARD_LENGTH = 0.1

/**
 * The compass heading the forward axis of an anchor faces, in degrees within 0 (included) and 360
 * (excluded).
 *
 * The world of ARCore is level, y up, but its turn around the vertical is arbitrary, and so is the
 * turn of an anchor made by a tap. The compass tells which way the camera faces, so the heading of
 * the anchor is that of the camera plus the clockwise angle, seen from above, from the forward
 * direction of the camera to the forward direction of the anchor.
 *
 * Both directions are given by their x and z components in the axes of the ARCore world: x to the
 * right and -z forward when the turn is zero. Seen from above with -z up on paper and +x to the
 * right, clockwise goes from -z towards +x, as on a compass from north towards east.
 *
 * @param cameraHeadingDegrees The compass heading the camera faces.
 * @param cameraForwardX The x component of the direction the camera looks.
 * @param cameraForwardZ The z component of the direction the camera looks.
 * @param anchorForwardX The x component of the forward axis (-z) of the anchor.
 * @param anchorForwardZ The z component of the forward axis (-z) of the anchor.
 * @return The heading, or `null` when a direction is shorter than [MIN_HORIZONTAL_FORWARD_LENGTH]
 *   on the ground: a phone held straight down over the spot it taps faces no direction, which is a
 *   normal way to hold it and not a mistake of the caller.
 * @throws IllegalArgumentException if a value is not finite, which no pose of ARCore should give.
 */
fun anchorHeadingDegrees(
    cameraHeadingDegrees: Double,
    cameraForwardX: Double,
    cameraForwardZ: Double,
    anchorForwardX: Double,
    anchorForwardZ: Double,
): Double? {
  require(
      listOf(cameraHeadingDegrees, cameraForwardX, cameraForwardZ, anchorForwardX, anchorForwardZ)
          .all { it.isFinite() }
  ) {
    "A heading and a direction must be finite."
  }
  if (
      hypot(cameraForwardX, cameraForwardZ) < MIN_HORIZONTAL_FORWARD_LENGTH ||
          hypot(anchorForwardX, anchorForwardZ) < MIN_HORIZONTAL_FORWARD_LENGTH
  ) {
    return null
  }
  val turn =
      clockwiseFromForward(anchorForwardX, anchorForwardZ) -
          clockwiseFromForward(cameraForwardX, cameraForwardZ)
  return normalizeDegrees(cameraHeadingDegrees + turn)
}

/** The clockwise angle, seen from above, from -z to the direction ([x], [z]), in degrees. */
private fun clockwiseFromForward(x: Double, z: Double): Double = Math.toDegrees(atan2(x, -z))
