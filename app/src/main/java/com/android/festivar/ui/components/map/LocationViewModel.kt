// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOG_TAG = "LocationViewModel"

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
 * The ViewModel of a [LocationScreen]. It holds the state, the place being chosen and how loading
 * and saving begin; a subclass reads where the map starts and writes the place.
 */
abstract class LocationViewModel : ViewModel() {
  /** The state of the screen, for a subclass to update as it loads and saves. */
  protected val _uiState = MutableStateFlow(LocationUiState())

  /** The state of the screen. */
  val uiState: StateFlow<LocationUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  /** What the screen places, such as "task 12", named in the log of a failed load. */
  protected abstract val subject: String

  /** Reads where the map starts. Returns null when the current user cannot set the place. */
  protected abstract suspend fun loadCameraCenter(): GeoPosition?

  /**
   * Writes [location] as the chosen place, once [save] has started. It must end the save in
   * [_uiState]: saved, failed, or not allowed any more.
   */
  protected abstract suspend fun saveLocation(location: Location)

  /**
   * Loads where the map starts. Does nothing once loaded or while a load runs, so a resume never
   * moves the map; after a failure it can be called again.
   */
  fun load() {
    if (loadJob?.isActive == true || _uiState.value.cameraCenter != null) return
    _uiState.update { it.copy(isLoading = true) }
    loadJob = viewModelScope.launch {
      try {
        val center = loadCameraCenter()
        _uiState.update {
          if (center != null) {
            it.copy(cameraCenter = center, isLoading = false)
          } else {
            it.copy(canEdit = false, isLoading = false)
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Could not load the position screen of $subject", e)
        _uiState.update { it.copy(isLoading = false) }
      }
    }
  }

  /** Stores the chosen place. Does nothing unless [LocationUiState.canSave]. */
  fun save() {
    val state = _uiState.value
    val location = state.choice.location?.takeIf { state.canSave } ?: return
    _uiState.update { it.copy(isSaving = true, errorMsg = null) }
    viewModelScope.launch { saveLocation(location) }
  }

  /** Puts the pin on [position]. Ignored while a save runs and once it has succeeded. */
  fun placeAt(position: GeoPosition) = edit { it.placeAt(position) }

  /** Names the place [name]. Ignored while a save runs and once it has succeeded. */
  fun rename(name: String) = edit { it.rename(name) }

  private fun edit(change: (LocationChoice) -> LocationChoice) = _uiState.update {
    if (it.isSaving || it.isSaved) it else it.copy(choice = change(it.choice))
  }
}
