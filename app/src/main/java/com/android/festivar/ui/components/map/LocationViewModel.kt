// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import com.android.festivar.model.map.geometry.GeoPosition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * UI state of a position screen.
 *
 * @property choice The tapped position and the typed name.
 * @property cameraCenter Where the map starts, or null until the screen is loaded.
 * @property isLoading True until the load ends, and again while a retry runs.
 * @property isSaving True while a save runs.
 * @property isSaved True once the place is stored; the screen then leaves.
 * @property canEdit False when the current user cannot set the place, so the screen must leave.
 * @property errorMsg The string resource of the last failed save, or null.
 */
data class LocationUiState(
    val choice: LocationChoice = LocationChoice(),
    val cameraCenter: GeoPosition? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val canEdit: Boolean = true,
    @StringRes val errorMsg: Int? = null,
) {
  /** Whether the place can be saved. */
  val canSave: Boolean
    get() = canEdit && choice.location != null && !isSaving && !isSaved
}

/**
 * The ViewModel of a [LocationScreen]. It holds the state and the place being chosen; a subclass
 * loads where the map starts and saves the place.
 */
abstract class LocationViewModel : ViewModel() {
  /** The state of the screen, for a subclass to update as it loads and saves. */
  protected val _uiState = MutableStateFlow(LocationUiState())

  /** The state of the screen. */
  val uiState: StateFlow<LocationUiState> = _uiState.asStateFlow()

  /**
   * Loads where the map starts. Does nothing once loaded or while a load runs; after a failure it
   * can be called again.
   */
  abstract fun load()

  /** Stores the chosen place. Does nothing unless [LocationUiState.canSave]. */
  abstract fun save()

  /** Puts the pin on [position]. Ignored while a save runs and once it has succeeded. */
  fun placeAt(position: GeoPosition) = edit { it.placeAt(position) }

  /** Names the place [name]. Ignored while a save runs and once it has succeeded. */
  fun rename(name: String) = edit { it.rename(name) }

  private fun edit(change: (LocationChoice) -> LocationChoice) = _uiState.update {
    if (it.isSaving || it.isSaved) it else it.copy(choice = change(it.choice))
  }
}
