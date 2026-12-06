// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

private const val DELTA = 1e-9

class AnchorHeadingTest {

  /** Breaks if an anchor that faces the way the camera looks does not get the camera heading. */
  @Test
  fun anAnchorFacingLikeTheCameraHasTheCameraHeading() {
    assertEquals(30.0, anchorHeadingDegrees(30.0, 0.0, -1.0, 0.0, -1.0), DELTA)
  }

  /**
   * Breaks if the turn is counted the wrong way: an anchor facing 90 degrees to the right of the
   * camera, seen from above, faces 90 degrees more on the compass.
   */
  @Test
  fun anAnchorFacingRightOfTheCameraIsClockwiseFromIt() {
    assertEquals(120.0, anchorHeadingDegrees(30.0, 0.0, -1.0, 1.0, 0.0), DELTA)
  }

  /** Breaks if an anchor facing left of the camera is not counted counter-clockwise. */
  @Test
  fun anAnchorFacingLeftOfTheCameraIsCounterClockwiseFromIt() {
    assertEquals(300.0, anchorHeadingDegrees(30.0, 0.0, -1.0, -1.0, 0.0), DELTA)
  }

  /** Breaks if a heading past north is not brought back within 0 and 360. */
  @Test
  fun theHeadingWrapsAcrossNorth() {
    assertEquals(80.0, anchorHeadingDegrees(350.0, 0.0, -1.0, 1.0, 0.0), DELTA)
  }

  /**
   * Breaks if only the anchor's direction is read: the camera itself may face any way in the world
   * of ARCore, here +x, and the anchor +z, a quarter turn clockwise from it.
   */
  @Test
  fun theTurnIsMeasuredFromTheCameraDirection() {
    assertEquals(90.0, anchorHeadingDegrees(0.0, 1.0, 0.0, 0.0, 1.0), DELTA)
  }

  /** Breaks if a direction that is not of unit length gives another heading. */
  @Test
  fun theLengthOfADirectionDoesNotMatter() {
    assertEquals(120.0, anchorHeadingDegrees(30.0, 0.0, -0.5, 4.0, 0.0), DELTA)
  }

  /** Breaks if a camera looking straight down, which faces no direction, gives a heading. */
  @Test
  fun aCameraLookingStraightDownIsRefused() {
    assertThrows(IllegalArgumentException::class.java) {
      anchorHeadingDegrees(30.0, 0.0, 0.0, 0.0, -1.0)
    }
  }

  /** Breaks if an anchor whose forward axis is vertical gives a heading. */
  @Test
  fun anAnchorFacingNoDirectionIsRefused() {
    assertThrows(IllegalArgumentException::class.java) {
      anchorHeadingDegrees(30.0, 0.0, -1.0, 0.0, 0.0)
    }
  }

  /** Breaks if the minimum length is not where it is said to be: just below it is refused. */
  @Test
  fun aDirectionJustShorterThanTheMinimumIsRefused() {
    assertThrows(IllegalArgumentException::class.java) {
      anchorHeadingDegrees(0.0, 0.0, -MIN_HORIZONTAL_FORWARD_LENGTH * 0.99, 0.0, -1.0)
    }
  }

  /** Breaks if a direction exactly as long as the minimum is refused. */
  @Test
  fun aDirectionAsLongAsTheMinimumIsAccepted() {
    assertEquals(
        0.0,
        anchorHeadingDegrees(0.0, 0.0, -MIN_HORIZONTAL_FORWARD_LENGTH, 0.0, -1.0),
        DELTA,
    )
  }
}
