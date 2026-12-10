// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.forms.limitEdit

/** Maximum number of characters of the name of a place chosen on the map. */
const val PLACE_NAME_MAX_LENGTH = 200

/**
 * The place being chosen on a position screen: where the user tapped and the name they typed. Each
 * screen keeps one in its UI state.
 *
 * @property position Where the pin is, `null` until the user taps the map.
 * @property name The name as typed, spaces included.
 */
data class LocationChoice(val position: GeoPosition? = null, val name: String = "") {

  /** The location to save, `null` until there is a position and a name which is not blank. */
  val location: Location?
    get() = if (position == null || name.isBlank()) null else Location(name.trim(), position)

  /** This choice with the pin on [position]. The name is kept. */
  fun placeAt(position: GeoPosition): LocationChoice = copy(position = position)

  /** This choice named [name], cut at [PLACE_NAME_MAX_LENGTH] characters. */
  fun rename(name: String): LocationChoice =
      copy(name = limitEdit(this.name, name, PLACE_NAME_MAX_LENGTH))
}
