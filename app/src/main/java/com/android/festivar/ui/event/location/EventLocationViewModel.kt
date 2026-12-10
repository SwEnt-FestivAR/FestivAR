// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.location

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.components.map.LocationUiState
import com.android.festivar.ui.components.map.LocationViewModel
import com.android.festivar.ui.event.checkStoredEventOnSaveFailed
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val LOG_TAG = "EventLocationViewModel"

private const val SAVE_TIMEOUT_MS = 15_000L

/**
 * Holds the state of the position screen of an event, where a member with
 * [Permission.CAN_EDIT_EVENT] chooses its place. The permission is checked when loading and again
 * when saving.
 *
 * @param eventId The event to place.
 * @param userId The uid of the signed-in user.
 * @param dataRepository Gives the events repository.
 * @param saveTimeoutMs How long each step of a save may last before it is reported as failed.
 */
class EventLocationViewModel(
    private val eventId: String,
    private val userId: String,
    dataRepository: DataRepository,
    private val saveTimeoutMs: Long = SAVE_TIMEOUT_MS,
) : LocationViewModel() {
  private val eventsRepository = dataRepository.eventsRepository

  private var loadJob: Job? = null

  /**
   * Checks that the user can edit the event, then starts the map on EPFL. Does nothing once loaded
   * or while a load runs, so a resume never moves the map. After a failure it can be called again.
   */
  override fun load() {
    if (loadJob?.isActive == true || _uiState.value.cameraCenter != null) return
    _uiState.update { it.copy(isLoading = true) }
    loadJob = viewModelScope.launch {
      try {
        val event = eventsRepository.getEvent(eventId)
        _uiState.update {
          if (canEdit(event)) {
            it.copy(cameraCenter = EPFL_LOCATION, isLoading = false)
          } else {
            it.copy(canEdit = false, isLoading = false)
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Could not load the event $eventId", e)
        _uiState.update { it.copy(isLoading = false) }
      }
    }
  }

  /**
   * Stores the chosen place as the location of the event. Does nothing unless
   * [LocationUiState.canSave]. Only the location of the latest stored event changes. A user who can
   * no longer edit the event writes nothing and [LocationUiState.canEdit] becomes false. A failed
   * or timed-out save is read back to determine whether it succeeded.
   */
  override fun save() {
    val state = _uiState.value
    val location = state.choice.location?.takeIf { state.canSave } ?: return
    _uiState.update { it.copy(isSaving = true, errorMsg = null) }
    viewModelScope.launch {
      try {
        val event = withTimeout(saveTimeoutMs.milliseconds) { eventsRepository.getEvent(eventId) }
        if (!canEdit(event)) {
          Log.w(LOG_TAG, "The current user can no longer edit event $eventId")
          _uiState.update { it.copy(isSaving = false, canEdit = false) }
          return@launch
        }
        withTimeout(saveTimeoutMs.milliseconds) {
          eventsRepository.editEvent(eventId, event.copy(location = location))
        }
        showSaved()
      } catch (e: TimeoutCancellationException) {
        onSaveFailed(location, e)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        onSaveFailed(location, e)
      }
    }
  }

  private suspend fun onSaveFailed(location: Location, error: Exception) {
    val storedEvent =
        checkStoredEventOnSaveFailed(eventId, eventsRepository, saveTimeoutMs, LOG_TAG, error)
    if (storedEvent?.location == location) {
      showSaved()
    } else {
      _uiState.update { it.copy(isSaving = false, errorMsg = R.string.event_location_save_failed) }
    }
  }

  private fun showSaved() = _uiState.update { it.copy(isSaving = false, isSaved = true) }

  // A non-member (kicked out) is checked first, since canAct throws for them.
  private fun canEdit(event: Event): Boolean =
      userId in event.roles && event.canAct(userId, Permission.CAN_EDIT_EVENT)
}
