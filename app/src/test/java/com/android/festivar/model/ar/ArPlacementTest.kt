// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.model.ar

import com.android.festivar.model.map.geometry.LocalPosition
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ArPlacementTest {
  private val origin = LocalPosition(0.0, 0.0)

  private fun assertPlacement(expected: ArPlacement, actual: ArPlacement) {
    assertEquals("x", expected.x, actual.x, TOLERANCE)
    assertEquals("z", expected.z, actual.z, TOLERANCE)
    assertEquals("yaw", expected.yawDegrees, actual.yawDegrees, TOLERANCE)
  }

  /** Breaks if north of an anchor that faces north is not straight in front of it. */
  @Test
  fun northOfAnAnchorFacingNorthIsInFront() {
    val placement = toArPlacement(LocalPosition(0.0, 5.0), 0.0, origin, 0.0)

    assertPlacement(ArPlacement(x = 0.0, z = -5.0, yawDegrees = 0.0), placement)
  }

  /** Breaks if east and west are swapped: east of an anchor that faces north is to its right. */
  @Test
  fun eastOfAnAnchorFacingNorthIsToTheRight() {
    val placement = toArPlacement(LocalPosition(3.0, 0.0), 0.0, origin, 0.0)

    assertPlacement(ArPlacement(x = 3.0, z = 0.0, yawDegrees = 0.0), placement)
  }

  /**
   * Breaks if the plan is turned the wrong way round by the heading: for an anchor that faces east,
   * what is to the east is in front and what is to the north is to the left.
   */
  @Test
  fun anAnchorFacingEastSeesTheEastInFrontAndTheNorthToItsLeft() {
    val east = toArPlacement(LocalPosition(4.0, 0.0), 0.0, origin, 90.0)
    val north = toArPlacement(LocalPosition(0.0, 4.0), 0.0, origin, 90.0)

    assertEquals(0.0, east.x, TOLERANCE)
    assertEquals(-4.0, east.z, TOLERANCE)
    assertEquals(-4.0, north.x, TOLERANCE)
    assertEquals(0.0, north.z, TOLERANCE)
  }

  /** Breaks if the place of the anchor on the plan is ignored, as if it stood at the origin. */
  @Test
  fun positionsAreCountedFromTheAnchorNotFromTheOrigin() {
    val placement = toArPlacement(LocalPosition(12.0, 7.0), 0.0, LocalPosition(10.0, 2.0), 0.0)

    assertPlacement(ArPlacement(x = 2.0, z = -5.0, yawDegrees = 0.0), placement)
  }

  /** Breaks if turning the plan stretches it: a thing stays as far from the anchor. */
  @Test
  fun aTurnKeepsTheDistanceToTheAnchor() {
    val placement = toArPlacement(LocalPosition(3.0, 4.0), 0.0, origin, 37.0)

    assertEquals(5.0, hypot(placement.x, placement.z), TOLERANCE)
  }

  /**
   * Breaks if the rotation of a thing keeps the compass direction: clockwise on the plan is
   * counter-clockwise for ARCore.
   */
  @Test
  fun aClockwiseRotationOnThePlanIsCounterClockwiseInAr() {
    val placement = toArPlacement(origin, 30.0, origin, 0.0)

    assertEquals(330.0, placement.yawDegrees, TOLERANCE)
  }

  /** Breaks if a thing turned the way the anchor faces is not seen straight, whatever the way. */
  @Test
  fun aThingTurnedLikeTheAnchorHasNoYaw() {
    val placement = toArPlacement(origin, 140.0, origin, 140.0)

    assertEquals(0.0, placement.yawDegrees, TOLERANCE)
  }

  /**
   * Breaks if the yaw leaves 0 to 360 when the heading and the rotation are on both sides of north.
   */
  @Test
  fun theYawWrapsAroundNorth() {
    val pastNorth = toArPlacement(origin, 350.0, origin, 10.0)
    val beforeNorth = toArPlacement(origin, 10.0, origin, 350.0)

    assertEquals(20.0, pastNorth.yawDegrees, TOLERANCE)
    assertEquals(340.0, beforeNorth.yawDegrees, TOLERANCE)
  }

  /** Breaks if a heading given beyond a full turn, or below zero, places things elsewhere. */
  @Test
  fun aHeadingBeyondAFullTurnIsTheSameHeading() {
    val position = LocalPosition(2.0, 6.0)

    val plain = toArPlacement(position, 15.0, origin, 80.0)

    assertPlacement(plain, toArPlacement(position, 15.0, origin, 440.0))
    assertPlacement(plain, toArPlacement(position, 15.0, origin, -280.0))
  }

  /** Breaks if an angle that is not a number travels on as NaN and fails far from its cause. */
  @Test
  fun anAngleThatIsNotFiniteIsRefused() {
    assertThrows(IllegalArgumentException::class.java) {
      toArPlacement(origin, 0.0, origin, Double.NaN)
    }
    assertThrows(IllegalArgumentException::class.java) {
      toArPlacement(origin, Double.POSITIVE_INFINITY, origin, 0.0)
    }
  }

  private companion object {
    const val TOLERANCE = 1e-9
  }
}
