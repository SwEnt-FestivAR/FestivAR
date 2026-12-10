// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.geometry.GeoPosition
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs [magneticDeclinationDegrees] on the world magnetic model of Robolectric's Android. */
@RunWith(AndroidJUnit4::class)
class DeclinationTest {

  /**
   * Breaks if the declination of Lausanne, where magnetic north lies a few degrees east of true
   * north, is not a small positive number of degrees: a wrong sign would turn every layout there
   * the wrong way, and a value that is not finite would hide it.
   */
  @Test
  fun lausanneHasASmallEastDeclination() {
    val declination = magneticDeclinationDegrees(GeoPosition(46.52, 6.63))

    assertTrue(declination.isFinite())
    assertTrue("$declination is not within 0 and 30", declination > 0.0 && declination <= 30.0)
  }
}
