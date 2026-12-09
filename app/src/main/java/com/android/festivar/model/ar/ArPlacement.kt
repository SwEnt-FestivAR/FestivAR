// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.model.ar

import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.geometry.normalizeDegrees
import com.android.festivar.model.map.geometry.rotateClockwise

/*
 * From the plan of a site to AR, in plain Kotlin: no ARCore type appears here, so that it runs in a
 * unit test.
 *
 * On the plan a position is in metres east (x) and north (y) of the origin of the site, and a
 * rotation is in degrees clockwise from north, as on a compass. In AR everything hangs from an
 * anchor, whose axes are those of ARCore: x to its right, y up, and z towards its back, so that
 * what is in front of it has a negative z.
 */

/**
 * Where something of the site sits in AR, on the ground around the anchor.
 *
 * @property x Metres to the right of the anchor, negative to its left.
 * @property z Metres behind the anchor, negative in front of it, as ARCore counts.
 * @property yawDegrees The turn around the vertical axis, within 0 (included) and 360 (excluded),
 *   counter-clockwise seen from above, as ARCore turns. At 0 the thing faces the way the anchor
 *   does.
 */
data class ArPlacement(val x: Double, val z: Double, val yawDegrees: Double)

/**
 * Where [position], turned by [rotationDegrees] on the plan, sits around an anchor that stands at
 * [anchorPosition] on the plan and faces [anchorHeadingDegrees].
 *
 * The plan is turned by the heading of the anchor: what lies the way the anchor faces ends up in
 * front of it. Distances are kept, a turn does not stretch anything.
 *
 * @param position Where the thing is on the plan.
 * @param rotationDegrees How the thing is turned on the plan, clockwise from north.
 * @param anchorPosition Where the anchor is on the plan.
 * @param anchorHeadingDegrees The compass heading the anchor faces: 0 is north, 90 is east.
 * @throws IllegalArgumentException if an angle is not finite.
 */
fun toArPlacement(
    position: LocalPosition,
    rotationDegrees: Double,
    anchorPosition: LocalPosition,
    anchorHeadingDegrees: Double,
): ArPlacement {
  val fromAnchor = LocalPosition(position.x - anchorPosition.x, position.y - anchorPosition.y)
  // Turned against the heading: x is then to the right of the anchor and y in front of it.
  val turned = rotateClockwise(fromAnchor, -normalizeDegrees(anchorHeadingDegrees))
  return ArPlacement(
      x = turned.x,
      z = -turned.y,
      // Clockwise on the plan is counter-clockwise for ARCore, hence the heading minus the
      // rotation.
      yawDegrees = normalizeDegrees(anchorHeadingDegrees - rotationDegrees),
  )
}

/**
 * The position on the plan of what sits [x] metres to the right of the anchor and [z] metres behind
 * it, for an anchor that stands at [anchorPosition] on the plan and faces [anchorHeadingDegrees].
 * The exact inverse of the place given by [toArPlacement]: it is how a tap on the ground in AR
 * becomes a position that can be stored.
 *
 * @param x Metres to the right of the anchor, negative to its left.
 * @param z Metres behind the anchor, negative in front of it, as ARCore counts.
 * @param anchorPosition Where the anchor is on the plan.
 * @param anchorHeadingDegrees The compass heading the anchor faces: 0 is north, 90 is east.
 * @throws IllegalArgumentException if the heading is not finite, or if [x] or [z] is not.
 */
fun toPlanPosition(
    x: Double,
    z: Double,
    anchorPosition: LocalPosition,
    anchorHeadingDegrees: Double,
): LocalPosition {
  // ARCore counts z towards the back of the anchor, so what is in front of it is at minus z.
  val forward = -z
  val turned = rotateClockwise(LocalPosition(x, forward), normalizeDegrees(anchorHeadingDegrees))
  return LocalPosition(anchorPosition.x + turned.x, anchorPosition.y + turned.y)
}
