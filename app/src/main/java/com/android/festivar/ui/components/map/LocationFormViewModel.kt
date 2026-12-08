// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import kotlinx.coroutines.flow.StateFlow

/**
 * The base of the ViewModels of a form with a location field. It wires the field to one
 * [FormLocationSearch], which holds the rules; a subclass only says in [setLocation] how the field
 * is stored in its state.
 *
 * @param locationRepository Where the places suggested for the location are searched.
 */
abstract class LocationFormViewModel(locationRepository: LocationRepository) : ViewModel() {
  private val locationSearch: FormLocationSearch =
      FormLocationSearch(viewModelScope, locationRepository, ::onLocationTextChange)

  /** The places suggested for the text of the location field. */
  val locationSuggestions: StateFlow<LocationSearchState>
    get() = locationSearch.state

  /**
   * Stores the new [query] of the location field and the [selectedPlace] to save for it, `null` for
   * a text without a position.
   */
  protected abstract fun setLocation(query: String, selectedPlace: Location?)

  /** Sets the location to the typed [text] and searches the places that match it. */
  fun updateLocation(text: String) = locationSearch.onQueryChange(text)

  /** Sets the location to the name of [place], which is saved with its position. */
  fun selectLocation(place: Location) = locationSearch.select(place)

  /** Called when the location field loses the focus: see [FormLocationSearch.onFocusLost]. */
  fun onLocationFocusLost() = locationSearch.onFocusLost()

  /** Makes [place] the stored one of the form, `null` for a form stored without a place. */
  protected fun seedLocation(place: Location?) = locationSearch.seed(place)

  private fun onLocationTextChange(text: String) =
      setLocation(text, locationSearch.locationFor(text))
}
