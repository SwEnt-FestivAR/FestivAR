package com.android.festivar.ui.event

// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.datetime.END_OF_DAY
import com.android.festivar.ui.components.datetime.START_OF_DAY
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.components.map.LocationFormViewModel
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeout

/**
 * The base of the create and edit event ViewModels: the form setters, the image and, from
 * [LocationFormViewModel], the location field.
 *
 * @param initialState The state of the form when it opens.
 * @param locationRepository Where the places suggested for the location are searched.
 */
abstract class EventFormViewModel<S : EventImageState<S>>(
    initialState: S,
    locationRepository: LocationRepository,
) : LocationFormViewModel(locationRepository) {
  private val _uiState = MutableStateFlow(initialState)
  protected val formState: StateFlow<S> = _uiState.asStateFlow()
  protected val currentState: S
    get() = _uiState.value

  protected abstract val imageHandler: EventImageHandler
  @get:StringRes protected abstract val imageSaveErrorResId: Int

  protected abstract fun clearError(state: S): S

  protected abstract fun updateNameState(state: S, newName: String): S

  protected abstract fun updateRangeState(state: S, range: DateTimeRange): S

  protected abstract fun updateLocationState(state: S, query: String, selectedPlace: Location?): S

  protected abstract fun updateNotesState(state: S, newNotes: String): S

  protected open fun updateState(change: (S) -> S) {
    _uiState.update(change)
  }

  private fun edit(change: (S) -> S) {
    _uiState.update { clearError(change(it)) }
  }

  fun updateName(newName: String) = edit { updateNameState(it, newName) }

  fun updateRange(range: DateTimeRange) = edit { updateRangeState(it, range) }

  fun updateNotes(newNotes: String) = edit { updateNotesState(it, newNotes) }

  override fun setLocation(query: String, selectedPlace: Location?) = edit {
    updateLocationState(it, query, selectedPlace)
  }

  internal fun deleteTemporaryImageForTesting(file: File) = imageHandler.deleteTemporaryImage(file)

  /** Opens the delete image confirmation dialog if an image is present. */
  fun requestDeleteImage() {
    imageHandler.requestDeleteImage(currentState, ::updateState)
  }

  internal fun setImageUrlForTesting(url: String?) {
    updateState { imageHandler.setImageUrl(it, url) }
  }

  /** Closes the delete image confirmation dialog without deleting the image. */
  fun cancelDeleteImage() {
    imageHandler.cancelDeleteImage(::updateState)
  }

  /** Confirms deleting the image from storage and removes it from the form state. */
  fun confirmDeleteImage() {
    imageHandler.confirmDeleteImage(currentState, viewModelScope, ::updateState)
  }

  fun updateImage(uri: Uri, contentResolver: ContentResolver, cacheDir: File) {
    imageHandler.updateImage(
        uri = uri,
        contentResolver = contentResolver,
        cacheDir = cacheDir,
        currentState = currentState,
        coroutineScope = viewModelScope,
        saveErrorResId = imageSaveErrorResId,
        updateState = ::updateState,
    )
  }
}

internal fun computeStartDateTime(
    date: LocalDate?,
    time: LocalTime?,
    zone: ZoneId,
): ZonedDateTime? = date?.atTime(time ?: START_OF_DAY)?.atZone(zone)

internal fun computeEndDateTime(
    date: LocalDate?,
    time: LocalTime?,
    zone: ZoneId,
): ZonedDateTime? = date?.atTime(time ?: END_OF_DAY)?.atZone(zone)

internal fun validateEventName(name: String, edited: Boolean): FieldError? =
    if (edited && name.isBlank()) FieldError.EMPTY_EVENT_NAME else null

internal fun isEventFormValid(
    isLoaded: Boolean,
    name: String,
    startDateTime: ZonedDateTime?,
    endDateTime: ZonedDateTime?,
    nameError: FieldError?,
    endDateError: FieldError?,
): Boolean =
    isLoaded &&
        name.isNotBlank() &&
        startDateTime != null &&
        endDateTime != null &&
        nameError == null &&
        endDateError == null

/** Checks whether the event was successfully stored despite an exception during save/create. */
internal suspend fun checkStoredEventOnSaveFailed(
    eventId: String,
    eventsRepository: EventsRepository,
    saveTimeoutMs: Long,
    logTag: String,
    error: Exception,
): Event? {
  Log.w(logTag, "Saving event failed; checking whether it was stored", error)
  return try {
    withTimeout(saveTimeoutMs) { eventsRepository.getEvent(eventId) }
  } catch (e: TimeoutCancellationException) {
    Log.e(logTag, "Could not verify event save before timeout", e)
    null
  } catch (e: CancellationException) {
    throw e
  } catch (checkError: Exception) {
    Log.e(logTag, "Could not verify event save", checkError)
    null
  }
}
