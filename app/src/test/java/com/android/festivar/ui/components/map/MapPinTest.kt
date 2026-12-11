// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import com.android.festivar.model.map.geometry.GeoPosition
import com.google.android.gms.maps.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapPinTest {
  /** Breaks if the event pin is not larger than the task pin, so an event hides among its tasks. */
  @Test
  fun eventPin_isLargerThanTaskPin() {
    assertTrue(MapPinKind.EVENT.size > MapPinKind.TASK.size)
  }

  /** Breaks if the two kinds share a test tag, so a test cannot tell the pins apart. */
  @Test
  fun testTags_differByKind() {
    assertNotEquals(MapPinKind.EVENT.testTag, MapPinKind.TASK.testTag)
  }

  /**
   * Breaks if the anchor is not the ring centre as fractions: 13.33 / 32 across, 26.67 / 32 down.
   */
  @Test
  fun mapPinAnchor_isTheRingCentreAsFractions() {
    assertEquals(0.417f, MapPinAnchor.x, 0.001f)
    assertEquals(0.833f, MapPinAnchor.y, 0.001f)
  }

  /**
   * Breaks if the anchor of a titled pin is not on its ring: the title widens the image to the
   * right, so the ring is at a smaller fraction of its width and at the same height.
   */
  @Test
  fun mapPinAnchor_staysOnTheRingOfAWiderImage() {
    val anchor = mapPinAnchor(pinWidth = 40f, totalWidth = 160f)

    assertEquals(MapPinAnchor.x * 40f, anchor.x * 160f, 0.001f)
    assertEquals(MapPinAnchor.y, anchor.y, 0f)
  }

  /** Breaks if a tap on a pin with an action does not run it, or also moves the camera. */
  @Test
  fun handlePinTap_withAnActionRunsItAndConsumesTheTap() {
    listOf(true, false).forEach { centersOnTap ->
      var taps = 0

      val consumed = handlePinTap(centersOnTap) { taps++ }

      assertEquals(1, taps)
      assertTrue(consumed)
    }
  }

  /** Breaks if a pin without an action no longer lets the map centre on it, or ignores the flag. */
  @Test
  fun handlePinTap_withoutAnActionConsumesOnlyWhenThePinDoesNotCentre() {
    assertFalse(handlePinTap(centersOnTap = true, onClick = null))
    assertTrue(handlePinTap(centersOnTap = false, onClick = null))
  }

  /** Breaks if the latitude and the longitude are swapped or changed when placing a pin. */
  @Test
  fun toLatLng_keepsLatitudeFirstAndLongitudeSecond() {
    val latLng = GeoPosition(latitude = 46.52, longitude = 6.57).toLatLng()

    assertEquals(46.52, latLng.latitude, 0.0)
    assertEquals(6.57, latLng.longitude, 0.0)
  }

  /** Breaks if the latitude and the longitude are swapped or changed when reading a tap. */
  @Test
  fun toGeoPosition_keepsLatitudeAndLongitude() {
    val position = LatLng(46.52, 6.57).toGeoPosition()

    assertEquals(GeoPosition(latitude = 46.52, longitude = 6.57), position)
  }
}
