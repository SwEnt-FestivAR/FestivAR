// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.geometry

import org.junit.Assert.assertEquals
import org.junit.Test

class MapCenterTest {

  /** Breaks if the EPFL location is not the campus coordinates (46.5191, 6.5668). */
  @Test
  fun theEpflLocationIsTheOneOfTheCampus() {
    assertEquals(GeoPosition(46.5191, 6.5668), EPFL_LOCATION)
  }
}
