// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Unit tests of the place being chosen on a position screen. */
class LocationChoiceTest {

  /** Breaks if placing or moving the pin loses the typed name or keeps the old position. */
  @Test
  fun placeAt_movesThePinAndKeepsTheName() {
    val elsewhere = GeoPosition(latitude = 46.2, longitude = 6.1)

    val choice = LocationChoice().rename("Stage").placeAt(EPFL_LOCATION).placeAt(elsewhere)

    assertEquals(LocationChoice(elsewhere, "Stage"), choice)
  }

  /** Breaks if the name is cut at another length than 200 characters, or not at all. */
  @Test
  fun rename_cutsTheNameAt200Characters() {
    val choice = LocationChoice().rename("a".repeat(250))

    assertEquals("a".repeat(200), choice.name)
  }

  /** Breaks if a name typed in the middle of a full one pushes its end out. */
  @Test
  fun rename_ofAFullName_cutsWhatWasTyped() {
    val full = "a".repeat(199) + "z"

    val choice = LocationChoice(name = full).rename("a".repeat(199) + "xz")

    assertEquals(full, choice.name)
  }

  /** Breaks if a location is given before the map was tapped. */
  @Test
  fun location_withoutPosition_isNull() {
    assertNull(LocationChoice(name = "Stage").location)
  }

  /** Breaks if a location with a blank name is built, which would throw. */
  @Test
  fun location_withABlankName_isNull() {
    assertNull(LocationChoice(EPFL_LOCATION, "   ").location)
  }

  /** Breaks if the location keeps the spaces around the name or loses the tapped position. */
  @Test
  fun location_hasTheTrimmedNameAndThePosition() {
    val choice = LocationChoice(EPFL_LOCATION, "  Stage, north corner  ")

    assertEquals(Location("Stage, north corner", EPFL_LOCATION), choice.location)
  }
}
