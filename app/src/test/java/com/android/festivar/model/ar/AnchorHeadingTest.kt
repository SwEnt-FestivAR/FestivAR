// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

private const val DELTA = 1e-9

class AnchorHeadingTest {

  /** The heading of a call that must give one. */
  private fun heading(
      cameraHeading: Double,
      cameraX: Double,
      cameraZ: Double,
      anchorX: Double,
      anchorZ: Double,
  ): Double = checkNotNull(anchorHeadingDegrees(cameraHeading, cameraX, cameraZ, anchorX, anchorZ))

  /** Breaks if an anchor that faces the way the camera looks does not get the camera heading. */
  @Test
  fun anAnchorFacingLikeTheCameraHasTheCameraHeading() {
    assertEquals(30.0, heading(30.0, 0.0, -1.0, 0.0, -1.0), DELTA)
  }

  /**
   * Breaks if the turn is counted the wrong way: an anchor facing 90 degrees to the right of the
   * camera, seen from above, faces 90 degrees more on the compass.
   */
  @Test
  fun anAnchorFacingRightOfTheCameraIsClockwiseFromIt() {
    assertEquals(120.0, heading(30.0, 0.0, -1.0, 1.0, 0.0), DELTA)
  }

  /** Breaks if an anchor facing left of the camera is not counted counter-clockwise. */
  @Test
  fun anAnchorFacingLeftOfTheCameraIsCounterClockwiseFromIt() {
    assertEquals(300.0, heading(30.0, 0.0, -1.0, -1.0, 0.0), DELTA)
  }

  /** Breaks if a heading past north is not brought back within 0 and 360. */
  @Test
  fun theHeadingWrapsAcrossNorth() {
    assertEquals(80.0, heading(350.0, 0.0, -1.0, 1.0, 0.0), DELTA)
  }

  /**
   * Breaks if only the anchor's direction is read: the camera itself may face any way in the world
   * of ARCore, here +x, and the anchor +z, a quarter turn clockwise from it.
   */
  @Test
  fun theTurnIsMeasuredFromTheCameraDirection() {
    assertEquals(90.0, heading(0.0, 1.0, 0.0, 0.0, 1.0), DELTA)
  }

  /**
   * Breaks if a direction longer than the minimum gives another heading than a unit vector of the
   * same direction.
   */
  @Test
  fun theLengthOfADirectionAboveTheMinimumDoesNotChangeTheHeading() {
    assertEquals(120.0, heading(30.0, 0.0, -0.5, 4.0, 0.0), DELTA)
  }

  /**
   * Breaks if a camera looking straight down, which faces no direction, gives a heading or throws:
   * the phone is held that way to tap the ground under it.
   */
  @Test
  fun aCameraLookingStraightDownHasNoHeading() {
    assertNull(anchorHeadingDegrees(30.0, 0.0, 0.0, 0.0, -1.0))
  }

  /** Breaks if an anchor whose forward axis is vertical gives a heading or throws. */
  @Test
  fun anAnchorFacingNoDirectionHasNoHeading() {
    assertNull(anchorHeadingDegrees(30.0, 0.0, -1.0, 0.0, 0.0))
  }

  /** Breaks if the minimum length is not where it is said to be: just below it, no heading. */
  @Test
  fun aDirectionJustShorterThanTheMinimumHasNoHeading() {
    assertNull(anchorHeadingDegrees(0.0, 0.0, -MIN_HORIZONTAL_FORWARD_LENGTH * 0.99, 0.0, -1.0))
  }

  /** Breaks if a direction exactly as long as the minimum gives no heading. */
  @Test
  fun aDirectionAsLongAsTheMinimumHasAHeading() {
    assertEquals(0.0, heading(0.0, 0.0, -MIN_HORIZONTAL_FORWARD_LENGTH, 0.0, -1.0), DELTA)
  }

  /**
   * Breaks if an infinite or NaN direction gives a heading, or is taken for a camera looking down,
   * instead of being refused as a bug of the caller.
   */
  @Test
  fun aDirectionThatIsNotFiniteIsRefused() {
    listOf(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN).forEach { bad ->
      listOf(
              { anchorHeadingDegrees(0.0, bad, 0.0, 0.0, -1.0) },
              { anchorHeadingDegrees(0.0, 0.0, bad, 0.0, -1.0) },
              { anchorHeadingDegrees(0.0, 0.0, -1.0, bad, 0.0) },
              { anchorHeadingDegrees(0.0, 0.0, -1.0, 0.0, bad) },
          )
          .forEach { call ->
            assertThrows("with $bad", IllegalArgumentException::class.java) { call() }
          }
    }
  }

  /**
   * Breaks if a camera heading that is not finite gives no heading when the phone is held down,
   * which would make a broken compass look like a user holding the phone down, or is only refused
   * for some directions.
   */
  @Test
  fun aCameraHeadingThatIsNotFiniteIsRefusedWhateverTheDirections() {
    listOf(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN).forEach { bad ->
      listOf(
              { anchorHeadingDegrees(bad, 0.0, -1.0, 0.0, -1.0) },
              { anchorHeadingDegrees(bad, 0.0, 0.0, 0.0, -1.0) },
              { anchorHeadingDegrees(bad, 0.0, -1.0, 0.0, 0.0) },
          )
          .forEach { call ->
            assertThrows("with $bad", IllegalArgumentException::class.java) { call() }
          }
    }
  }
}
