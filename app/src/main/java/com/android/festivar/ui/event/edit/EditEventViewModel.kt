// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.edit

// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.LocationRepositoryProvider
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.datetime.endDateError as validateEndDateError
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.event.EventFormViewModel
import com.android.festivar.ui.event.EventImageHandler
import com.android.festivar.ui.event.EventImageState
import com.android.festivar.ui.event.checkStoredEventOnSaveFailed
import com.android.festivar.ui.event.computeEndDateTime
import com.android.festivar.ui.event.computeStartDateTime
import com.android.festivar.ui.event.isEventFormValid
import com.android.festivar.ui.event.validateEventName
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val SAVE_TIMEOUT_MS = 15_000L
private const val LOG_TAG = "EditEventViewModel"

/** The location text of the form for this event: the name of its location, empty without one. */
private val Event.locationName: String
  get() = location?.name.orEmpty()

data class EditEventUIState(
    /** The event currently being edited, or null before a record has been loaded. */
    val event: Event? = null,
    /** The user-entered event title shown in the form. */
    val name: String = "",
    /**
     * Tracks whether the title field has been touched so empty-name validation can trigger
     * correctly.
     */
    val nameEdited: Boolean = false,
    /** The days and times of the event, picked in one dates and times component. */
    val range: DateTimeRange = DateTimeRange(),
    /** Location text entered by the user for the event. */
    val query: String = "",
    /** The place to save for [query], `null` for a text without a position. */
    val selectedPlace: Location? = null,
    /** Notes or description entered by the user for the event. */
    val notes: String = "",
    /** True while the existing event is being fetched from the repository. */
    val isLoading: Boolean = false,
    /** True while the updated event is being saved. */
    override val isSaving: Boolean = false,
    /** Event id returned after a successful save, used to prevent duplicate saves. */
    val savedEventId: String? = null,
    /** True when the discard confirmation dialog should be shown. */
    val showDiscardConfirmation: Boolean = false,
    /** True when the user has confirmed the form should be discarded. */
    val isDiscarded: Boolean = false,
    /** True when the delete image confirmation dialog should be shown. */
    override val showDeleteImageConfirmation: Boolean = false,
    /**
     * False when the current user is not a member of the event or their role cannot edit it, so the
     * screen must leave. True until the event is loaded.
     */
    val canEditEvent: Boolean = true,
    /** Resource id for an event fetch error, or null when loading succeeded. */
    @param:StringRes val errorFetchMsg: Int? = null,
    /** Time zone used for the start date/time when building the event timestamp. */
    val zone: ZoneId = ZoneId.systemDefault(),
    /** Time zone used for the end date/time when building the event timestamp. */
    val endZone: ZoneId = ZoneId.systemDefault(),
    /** Resource id for the latest form error message displayed to the user. */
    @param:StringRes override val errorMsg: Int? = null,
    /** URL of the event image, or null when there is none. */
    override val imageUrl: String? = null,
) : EventImageState<EditEventUIState> {
  override val hasImage: Boolean
    get() = !imageUrl.isNullOrEmpty()

  override val defersImageDeletion: Boolean
    get() = true

  override fun withImageFields(
      imageUrl: String?,
      isSaving: Boolean,
      errorMsg: Int?,
      showDeleteImageConfirmation: Boolean,
  ) =
      copy(
          imageUrl = imageUrl,
          isSaving = isSaving,
          errorMsg = errorMsg,
          showDeleteImageConfirmation = showDeleteImageConfirmation,
      )

  /** Full start timestamp assembled from the selected start date, time, and zone. */
  val startDateTime: ZonedDateTime?
    get() = computeStartDateTime(range.startDate, range.startTime, zone)

  /** Full end timestamp assembled from the selected end date, time, and zone. */
  val endDateTime: ZonedDateTime?
    get() = computeEndDateTime(range.endDate, range.endTime, endZone)

  /** Validation error for the title field when it has been edited and left blank. */
  val nameError: FieldError?
    get() = validateEventName(name, nameEdited)

  /**
   * The error shown under the times, or `null`. See [validateEndDateError]. The past is allowed on
   * purpose: an event that has ended must still be saveable without changing its dates. The cost is
   * that an upcoming event can also be moved into the past, which is accepted.
   */
  val endDateError: FieldError?
    get() = validateEndDateError(range, zone, endZone = endZone, allowPast = true)

  /** True when the loaded event data is complete and satisfies the form validation rules. */
  val isValid: Boolean
    get() =
        isEventFormValid(
            isLoaded = event != null,
            name = name,
            startDateTime = startDateTime,
            endDateTime = endDateTime,
            nameError = nameError,
            endDateError = endDateError,
        )

  /** True when the current draft differs from the original event and therefore needs saving. */
  val hasChanges: Boolean
    get() =
        event != null &&
            (name != event.title ||
                range != event.range() ||
                query.trim() != event.locationName.trim() ||
                selectedPlace != event.location ||
                notes != event.description ||
                (imageUrl ?: "") != event.imageUrl)

  /** True when the form is valid, changed, not busy, and not already saved. */
  val canSave: Boolean
    get() = isValid && hasChanges && !isLoading && !isSaving && savedEventId == null

  /** Builds the edited event while preserving fields not owned by this form. */
  fun toEvent(): Event {
    val original = checkNotNull(event) { "No event is loaded." }
    require(isValid) { "The form is not valid." }
    return original.copy(
        title = name,
        description = notes,
        startDate = startDateTime!!,
        endDate = endDateTime!!,
        location = selectedPlace,
        imageUrl = imageUrl ?: "",
    )
  }

  /** Loads [event] into the form and resets transient edit state. */
  internal fun load(event: Event): EditEventUIState =
      copy(
          event = event,
          name = event.title,
          nameEdited = false,
          range = event.range(),
          query = event.locationName,
          selectedPlace = event.location,
          notes = event.description,
          isLoading = false,
          isSaving = false,
          savedEventId = null,
          showDiscardConfirmation = false,
          isDiscarded = false,
          showDeleteImageConfirmation = false,
          errorFetchMsg = null,
          zone = event.startDate.zone,
          endZone = event.endDate.zone,
          errorMsg = null,
          imageUrl = event.imageUrl.ifBlank { null },
      )
}

private fun Event.range() =
    DateTimeRange(
        startDate.toLocalDate(),
        startDate.toLocalTime(),
        endDate.toLocalDate(),
        endDate.toLocalTime(),
    )

/**
 * State and actions of the Edit event screen.
 *
 * @param dataRepository Where the event is read and saved.
 * @param userId The uid of the signed-in user, blank when nobody is.
 * @param saveTimeoutMs How long a save may last before it is checked and reported as failed.
 * @param locationRepository Where the places suggested for the location are searched.
 */
class EditEventViewModel(
    private val dataRepository: DataRepository,
    private val userId: String,
    private val saveTimeoutMs: Long = SAVE_TIMEOUT_MS,
    private val ioDispatcher: CoroutineDispatcher = IO,
    locationRepository: LocationRepository = LocationRepositoryProvider.repository,
) : EventFormViewModel<EditEventUIState>(EditEventUIState(), locationRepository) {
  private val eventsRepository: EventsRepository = dataRepository.eventsRepository
  private val imageStorage = dataRepository.imageStorage
  override val imageHandler = EventImageHandler(imageStorage, ioDispatcher)
  override val imageSaveErrorResId = R.string.edit_event_error_save_failed
  val uiState: StateFlow<EditEventUIState> = formState
  private var loadJob: Job? = null

  private var originalImageUrl: String? = null
  private val uploadedImageUrls = mutableSetOf<String>()

  init {
    require(saveTimeoutMs > 0) { "saveTimeoutMs must be positive" }
  }

  override fun updateState(change: (EditEventUIState) -> EditEventUIState) {
    super.updateState { oldState ->
      val newState = change(oldState)
      val newUrl = newState.imageUrl
      if (!newUrl.isNullOrBlank() && newUrl != originalImageUrl) {
        uploadedImageUrls.add(newUrl)
      }
      newState
    }
  }

  override fun clearError(state: EditEventUIState) = state.copy(errorMsg = null)

  override fun updateNameState(state: EditEventUIState, newName: String) =
      state.copy(name = newName, nameEdited = true)

  override fun updateRangeState(state: EditEventUIState, range: DateTimeRange) =
      state.copy(range = range)

  override fun updateLocationState(
      state: EditEventUIState,
      query: String,
      selectedPlace: Location?,
  ) = state.copy(query = query, selectedPlace = selectedPlace)

  override fun updateNotesState(state: EditEventUIState, newNotes: String) =
      state.copy(notes = newNotes)

  /**
   * Makes the place of [event] the stored one of the location search, then loads the event into the
   * form and applies [then] to the loaded state.
   */
  private fun loadStoredEvent(event: Event, then: (EditEventUIState) -> EditEventUIState = { it }) {
    seedLocation(event.location)
    updateState { then(it.load(event)) }
  }

  /**
   * Loads [eventId] and populates the form when the current user can edit the event; otherwise sets
   * [EditEventUIState.canEditEvent] to false without loading it. Does nothing for a blank id, an
   * active load, an active save, or an already-loaded event.
   */
  fun fetchEvent(eventId: String) {
    if (eventId.isBlank()) {
      Log.e(LOG_TAG, "Cannot load an event with a blank id")
      updateState {
        if (it.event == null) {
          it.copy(isLoading = false, errorFetchMsg = R.string.edit_event_error_fetch_failed)
        } else {
          it
        }
      }
      return
    }
    if (currentState.event != null || currentState.isSaving || loadJob?.isActive == true) return

    updateState { it.copy(isLoading = true, errorFetchMsg = null) }
    loadJob = viewModelScope.launch {
      try {
        val event = eventsRepository.getEvent(eventId)
        if (canEdit(event)) {
          originalImageUrl = event.imageUrl.ifBlank { null }
          loadStoredEvent(event)
        } else {
          updateState { it.copy(isLoading = false, canEditEvent = false) }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Loading event $eventId failed", e)
        updateState {
          it.copy(isLoading = false, errorFetchMsg = R.string.edit_event_error_fetch_failed)
        }
      }
    }
  }

  /** Starts discard confirmation when the form has changes; otherwise discards immediately. */
  fun requestDiscard() {
    updateState {
      if (it.hasChanges) it.copy(showDiscardConfirmation = true) else it.copy(isDiscarded = true)
    }
  }

  /** Closes discard confirmation without changing the current draft. */
  fun cancelDiscard() {
    updateState { it.copy(showDiscardConfirmation = false) }
  }

  /** Discards the draft and restores the loaded event, or marks an unloaded form as discarded. */
  fun confirmDiscard() {
    val urlsToDelete = uploadedImageUrls.filter { it != originalImageUrl }
    uploadedImageUrls.clear()
    deleteImagesFromStorage(urlsToDelete, "discard")

    val original = currentState.event
    if (original == null) {
      updateState { it.copy(showDiscardConfirmation = false, isDiscarded = true) }
    } else {
      loadStoredEvent(original) { it.copy(isDiscarded = true) }
    }
  }

  /**
   * Saves the changed form when a user is signed in. The latest stored event is read first: if the
   * current user can no longer edit it, nothing is written and [EditEventUIState.canEditEvent] is
   * set to false. A failed or timed-out write is read back to determine whether it succeeded.
   */
  fun saveChanges() {
    val state = currentState
    if (!state.canSave) return
    val updatedEvent = state.toEvent()
    updateState { it.copy(isSaving = true, errorMsg = null) }
    viewModelScope.launch {
      try {
        val latestEvent =
            withTimeout(saveTimeoutMs) { eventsRepository.getEvent(updatedEvent.eventId) }

        if (!canEdit(latestEvent)) {
          updateState { it.copy(isSaving = false, canEditEvent = false) }
          return@launch
        }

        val eventToSave =
            latestEvent.copy(
                title = updatedEvent.title,
                description = updatedEvent.description,
                startDate = updatedEvent.startDate,
                endDate = updatedEvent.endDate,
                location = updatedEvent.location,
                imageUrl = updatedEvent.imageUrl,
            )
        withTimeout(saveTimeoutMs) { eventsRepository.editEvent(eventToSave.eventId, eventToSave) }
        val savedImageUrl = eventToSave.imageUrl.ifBlank { null }
        cleanUpSupersededImagesOnSave(savedImageUrl)
        loadStoredEvent(eventToSave) { it.copy(savedEventId = eventToSave.eventId) }
      } catch (e: TimeoutCancellationException) {
        onSaveFailed(updatedEvent, e)
      } catch (e: CancellationException) {
        updateState { it.copy(isSaving = false) }
        throw e
      } catch (e: Exception) {
        onSaveFailed(updatedEvent, e)
      }
    }
  }

  private suspend fun onSaveFailed(updatedEvent: Event, error: Exception) {
    val storedEvent =
        checkStoredEventOnSaveFailed(
            eventId = updatedEvent.eventId,
            eventsRepository = eventsRepository,
            saveTimeoutMs = saveTimeoutMs,
            logTag = LOG_TAG,
            error = error,
        )

    if (storedEvent != null && storedEvent.hasSameFormValuesAs(updatedEvent)) {
      val savedImageUrl = storedEvent.imageUrl.ifBlank { null }
      cleanUpSupersededImagesOnSave(savedImageUrl)
      loadStoredEvent(storedEvent) { it.copy(savedEventId = storedEvent.eventId) }
    } else {
      updateState { it.copy(isSaving = false, errorMsg = R.string.edit_event_error_save_failed) }
    }
  }

  private fun cleanUpSupersededImagesOnSave(savedImageUrl: String?) {
    val urlsToDelete = mutableListOf<String>()
    val original = originalImageUrl
    if (!original.isNullOrBlank() && original != savedImageUrl) {
      urlsToDelete.add(original)
    }
    urlsToDelete.addAll(uploadedImageUrls.filter { it != savedImageUrl })
    uploadedImageUrls.clear()
    originalImageUrl = savedImageUrl
    deleteImagesFromStorage(urlsToDelete, "save")
  }

  private fun deleteImagesFromStorage(urls: List<String>, actionTag: String) {
    if (urls.isEmpty()) return
    CoroutineScope(ioDispatcher + NonCancellable).launch {
      for (url in urls) {
        try {
          imageStorage.delete(url)
        } catch (e: Exception) {
          Log.e(LOG_TAG, "Error deleting image on $actionTag: $url", e)
        }
      }
    }
  }

  override fun onCleared() {
    if (currentState.savedEventId == null) {
      val urlsToDelete = uploadedImageUrls.filter { it != originalImageUrl }
      uploadedImageUrls.clear()
      deleteImagesFromStorage(urlsToDelete, "ViewModel cleared")
    }
  }

  private fun Event.hasSameFormValuesAs(other: Event): Boolean =
      title == other.title &&
          description == other.description &&
          startDate == other.startDate &&
          endDate == other.endDate &&
          location == other.location &&
          imageUrl == other.imageUrl

  /**
   * Tells whether the current user can edit [event]: they must be a member of it and their role
   * must have [Permission.CAN_EDIT_EVENT]. A non-member gets `false` instead of the exception
   * thrown by [Event.canAct].
   *
   * @param event The [Event] the current user wants to edit.
   * @return `true` if the current user is a member of [event] whose role can edit it, `false`
   *   otherwise.
   */
  private fun canEdit(event: Event): Boolean =
      userId in event.roles && event.canAct(userId, Permission.CAN_EDIT_EVENT)
}
