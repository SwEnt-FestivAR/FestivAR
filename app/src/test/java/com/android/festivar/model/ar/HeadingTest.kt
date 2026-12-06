// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadingTest {

  private val tolerance = 1e-9

  /** Breaks if a clockwise turn across north is not a small positive turn. */
  @Test
  fun aClockwiseTurnAcrossNorthIsSmallAndPositive() {
    assertEquals(20.0, headingDifference(350.0, 10.0), tolerance)
  }

  /** Breaks if the sign of the turn is flipped, so an anticlockwise turn reads as clockwise. */
  @Test
  fun anAnticlockwiseTurnAcrossNorthIsSmallAndNegative() {
    assertEquals(-20.0, headingDifference(10.0, 350.0), tolerance)
  }

  /** Breaks if exactly half a turn is given as -180 instead of 180, out of the stated range. */
  @Test
  fun exactlyHalfATurnIsPositive() {
    assertEquals(180.0, headingDifference(0.0, 180.0), tolerance)
    assertEquals(180.0, headingDifference(180.0, 0.0), tolerance)
  }

  /** Breaks if headings beyond a full turn or below zero are not wrapped before comparing. */
  @Test
  fun headingsBeyondAFullTurnOrNegativeAreWrapped() {
    assertEquals(20.0, headingDifference(-10.0, 730.0), tolerance)
    assertEquals(-30.0, headingDifference(400.0, -350.0), tolerance)
  }

  /** Breaks if the first sample is not taken as it is, wrapped within a turn. */
  @Test
  fun withNoPreviousHeadingTheSampleIsTaken() {
    assertEquals(90.0, smoothHeading(null, 90.0, DEFAULT_HEADING_WEIGHT), tolerance)
    assertEquals(350.0, smoothHeading(null, -10.0, DEFAULT_HEADING_WEIGHT), tolerance)
  }

  /** Breaks if the heading does not move towards the sample by the weight away from north. */
  @Test
  fun farFromNorthTheHeadingMovesByTheWeight() {
    assertEquals(110.0, smoothHeading(100.0, 200.0, 0.1), tolerance)
  }

  /** Breaks if smoothing 350 towards 10 goes the long way round through 180. */
  @Test
  fun smoothingClockwiseAcrossNorthTakesTheShortWay() {
    assertEquals(0.0, smoothHeading(350.0, 10.0, 0.5), tolerance)
    assertEquals(352.0, smoothHeading(350.0, 10.0, 0.1), tolerance)
  }

  /** Breaks if smoothing 10 towards 350 goes the long way round through 180. */
  @Test
  fun smoothingAnticlockwiseAcrossNorthTakesTheShortWay() {
    assertEquals(8.0, smoothHeading(10.0, 350.0, 0.1), tolerance)
  }

  /** Breaks if a weight of 1 does not jump straight to the sample. */
  @Test
  fun aWeightOfOneGivesTheSample() {
    assertEquals(350.0, smoothHeading(10.0, 350.0, 1.0), tolerance)
  }

  /** Breaks if a tiny weight moves the heading by more than its share. */
  @Test
  fun aTinyWeightBarelyMoves() {
    assertEquals(100.001, smoothHeading(100.0, 200.0, 1e-5), tolerance)
  }

  /** Breaks if a smoothed heading can leave the range 0 included to 360 excluded. */
  @Test
  fun theResultStaysWithinATurn() {
    val previous = listOf(0.0, 1.0, 179.0, 359.0, 359.999999)
    val samples = listOf(-720.0, -1.0, 0.0, 180.0, 359.999999, 360.0, 1000.0)
    for (from in previous) {
      for (to in samples) {
        val result = smoothHeading(from, to, DEFAULT_HEADING_WEIGHT)
        assertTrue("$from towards $to gave $result", result >= 0.0 && result < 360.0)
      }
    }
  }

  /** Breaks if a weight of 0, below 0, above 1 or not a number is accepted. */
  @Test
  fun aWeightOutOfRangeIsRefused() {
    for (weight in listOf(0.0, -0.1, 1.1, Double.NaN)) {
      assertThrows(IllegalArgumentException::class.java) { smoothHeading(10.0, 20.0, weight) }
    }
  }

  /** Breaks if a heading that is infinite or not a number is let through into the filter. */
  @Test
  fun aHeadingThatIsNotFiniteIsRefused() {
    val notFinite = listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
    for (value in notFinite) {
      assertThrows(IllegalArgumentException::class.java) { smoothHeading(null, value, 0.5) }
      assertThrows(IllegalArgumentException::class.java) { smoothHeading(value, 10.0, 0.5) }
      assertThrows(IllegalArgumentException::class.java) { smoothHeading(10.0, value, 0.5) }
    }
  }
}
