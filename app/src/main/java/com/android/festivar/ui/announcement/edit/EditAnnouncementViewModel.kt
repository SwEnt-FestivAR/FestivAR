// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.announcement.edit

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.event.canEditAnnouncement
import com.android.festivar.ui.announcement.ANNOUNCEMENT_SAVE_TIMEOUT_MS
import com.android.festivar.ui.announcement.AnnouncementFormEditor
import com.android.festivar.ui.announcement.AnnouncementFormState
import java.time.Clock
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * UI state of the Edit announcement screen. The form is an [AnnouncementFormState], filled from
 * [announcement].
 *
 * @property announcement The announcement as stored, or null until it is loaded (or if it could not
 *   be loaded). Also null once it is found deleted (see [isDeleted]).
 * @property form What the user edits, with the field rules of an announcement form.
 * @property canEdit Whether the current user is a member of the event whose role can edit the
 *   announcement (see [Event.canEditAnnouncement]). True until the load says otherwise, so the
 *   screen does not treat the user as refused before anything is read; nothing can be saved before
 *   the load anyway, since [canSave] needs [hasChanges]. Set at load, and set to false when a save
 *   finds on the latest stored event that the user can no longer edit it.
 * @property isLoading True while a load runs; false before [EditAnnouncementViewModel.load] is
 *   called.
 * @property isSaving True while a save is running, so a second tap does nothing.
 * @property isSaved True once the edit is stored; the form is then final.
 * @property isDeleted True once a load or a save found that the event no longer holds the
 *   announcement. It is final: the screen says so and leaves.
 * @property errorMsg The string resource of the last failure, or null.
 */
data class EditAnnouncementUiState(
    val announcement: Announcement? = null,
    val form: AnnouncementFormState = AnnouncementFormState(),
    val canEdit: Boolean = true,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val isDeleted: Boolean = false,
    @StringRes val errorMsg: Int? = null,
) {
  /**
   * Whether the form differs from [announcement] on a field the user can edit (see
   * [AnnouncementFormState.matches]).
   */
  val hasChanges: Boolean
    get() = announcement != null && !form.matches(announcement)

  /** Whether going back must ask first: a saved edit has nothing left to lose. */
  val needsDiscardConfirmation: Boolean
    get() = hasChanges && !isSaved

  /**
   * Whether the "Save" button can be pressed. [hasChanges] implies that an announcement is loaded.
   */
  val canSave: Boolean
    get() = canEdit && form.isValid && hasChanges && !isSaving && !isSaved

  /**
   * Whether the inputs can be changed. They lock during a save and once the edit is saved, when the
   * form is final, so what is shown stays what was stored.
   */
  val isEditable: Boolean
    get() = !isSaving && !isSaved
}

// The model allows a blank content but the form requires one, so the reason "Save" is disabled must
// be visible from the start.
private fun Announcement.toForm(): AnnouncementFormState =
    AnnouncementFormState(
        title = title,
        content = content,
        priority = priority,
        contentEdited = content.isBlank(),
    )

private const val TAG = "EditAnnouncementViewModel"

/**
 * Holds the state of the Edit announcement screen: loads the announcement, edits it in an
 * [AnnouncementFormState] and saves it through the [EventsRepository] of [dataRepository]. Only a
 * member whose role can edit the announcement (see [Event.canEditAnnouncement]) can save: it is
 * checked at load, and again on the latest stored event before each save.
 *
 * @param eventId The event the announcement belongs to. It cannot be blank.
 * @param announcementId The announcement to edit. It cannot be blank.
 * @param userId The uid of the signed-in user, whose role decides whether they can edit. The
 *   signed-in gate closes the screen on sign-out, so it stays the same for the life of the view
 *   model.
 * @param dataRepository Gives the [EventsRepository] the announcement is read from and saved to.
 * @param clock Gives the time of the edit. The device's clock by default.
 * @param saveTimeoutMs How long a save may last before it is reported as failed. A failed save is
 *   followed by a read under the same timeout.
 */
class EditAnnouncementViewModel(
    private val eventId: String,
    private val announcementId: String,
    private val userId: String,
    private val dataRepository: DataRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val saveTimeoutMs: Long = ANNOUNCEMENT_SAVE_TIMEOUT_MS,
) : ViewModel(), AnnouncementFormEditor {

  init {
    require(eventId.isNotBlank()) { "eventId must not be blank" }
    require(announcementId.isNotBlank()) { "announcementId must not be blank" }
  }

  private val eventsRepository: EventsRepository = dataRepository.eventsRepository

  private val _uiState = MutableStateFlow(EditAnnouncementUiState())

  /** The state of the form, read by the screen. */
  val uiState: StateFlow<EditAnnouncementUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  /**
   * Loads the announcement once; a running load is not started twice, and a resume never wipes
   * unsaved edits. After a failed load it can be called again. An announcement the event no longer
   * holds sets [EditAnnouncementUiState.isDeleted] instead of an error, and nothing is read again.
   */
  fun load() {
    val current = _uiState.value
    if (loadJob?.isActive == true || current.announcement != null || current.isDeleted) return
    _uiState.update { it.copy(isLoading = true, errorMsg = null) }
    loadJob = viewModelScope.launch {
      try {
        val event = eventsRepository.getEvent(eventId)
        val announcement = event.announcementOrNull(announcementId)
        if (announcement == null) {
          markDeleted()
          return@launch
        }
        val canEdit = canEdit(event, announcement)
        _uiState.update {
          it.copy(
              announcement = announcement,
              form = announcement.toForm(),
              canEdit = canEdit,
              isLoading = false,
              errorMsg = null,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Error loading announcement $announcementId of event $eventId", e)
        _uiState.update {
          it.copy(isLoading = false, errorMsg = R.string.edit_announcement_error_load_failed)
        }
      }
    }
  }

  /**
   * Applies a change of a form field, for the setters of [AnnouncementFormEditor]. A form that is
   * not loaded yet, being saved or already saved ignores every change, since the screen leaves on
   * save. So does a form the current user cannot edit.
   *
   * @param change Gives the new form from the current one.
   */
  override fun applyEdit(change: (AnnouncementFormState) -> AnnouncementFormState) =
      _uiState.update {
        if (it.announcement == null || it.isSaving || it.isSaved || !it.canEdit) it
        else it.copy(form = change(it.form))
      }

  /**
   * Saves the edited announcement. Does nothing unless [EditAnnouncementUiState.canSave]. If the
   * latest stored event no longer lets the current user edit the announcement, nothing is written
   * and [EditAnnouncementUiState.canEdit] is set to false. If the event no longer holds the
   * announcement, nothing is written (or what was written is gone) and
   * [EditAnnouncementUiState.isDeleted] is set.
   */
  fun save() {
    val state = _uiState.value
    if (!state.canSave) return
    // A snapshot: typing during the save changes nothing that is stored.
    val form = state.form
    _uiState.update { it.copy(isSaving = true, errorMsg = null) }
    viewModelScope.launch {
      val saved: Announcement? =
          try {
            editOrStoredCopy(form)
          } catch (e: CancellationException) {
            // Also reached when the read-back is cancelled, so the form never stays in saving.
            _uiState.update { it.copy(isSaving = false) }
            throw e
          }
      _uiState.update {
        when {
          saved != null -> it.copy(announcement = saved, isSaving = false, isSaved = true)
          !it.canEdit || it.isDeleted -> it.copy(isSaving = false)
          else -> it.copy(isSaving = false, errorMsg = R.string.edit_announcement_error_save_failed)
        }
      }
    }
  }

  /**
   * Saves [form], or reads the announcement back when the save failed. A save refused by
   * [editLatest] is not read back, since nothing was written. A cancellation is rethrown from the
   * save and from the read-back alike, for [save] to handle in one place.
   *
   * @return The stored announcement, or null if the edit is not stored.
   */
  private suspend fun editOrStoredCopy(form: AnnouncementFormState): Announcement? =
      try {
        withTimeout(saveTimeoutMs) { editLatest(form) }
      } catch (e: TimeoutCancellationException) {
        storedCopy(form, e)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        storedCopy(form, e)
      }

  /**
   * Applies the three form fields to the latest stored copy and saves it. It starts from the latest
   * stored copy, not the one loaded when the screen opened, so a pin toggled or a link changed
   * since then is kept. It runs inside the try of the save on purpose, since it depends on a fresh
   * read.
   *
   * @return The saved announcement, or null if nothing is written: the latest stored event no
   *   longer lets the current user edit it ([EditAnnouncementUiState.canEdit] is set to false), or
   *   no longer holds the announcement ([EditAnnouncementUiState.isDeleted] is set).
   */
  private suspend fun editLatest(form: AnnouncementFormState): Announcement? {
    val event = eventsRepository.getEvent(eventId)
    val latest = event.announcementOrNull(announcementId)
    if (latest == null) {
      markDeleted()
      return null
    }
    if (!canEdit(event, latest)) {
      Log.w(TAG, "The current user can no longer edit announcement $announcementId")
      _uiState.update { it.copy(canEdit = false) }
      return null
    }
    // A device clock behind the stored time keeps the stored time, so the model's edit-time rule
    // never fails.
    val now = ZonedDateTime.now(clock)
    val at = if (now.isBefore(latest.updatedAt)) latest.updatedAt else now
    val edited =
        latest
            .editTitle(form.trimmedTitle, at)
            .editContent(form.trimmedContent, at)
            .editPriority(form.priority, at)
    eventsRepository.editAnnouncement(eventId, edited)
    return edited
  }

  /**
   * A failed save may still have reached the server (for example a timeout): reads the announcement
   * back and returns it if it holds the edit. If the event is read and no longer holds the
   * announcement (removed between the read and the write), sets [EditAnnouncementUiState.isDeleted]
   * and returns null.
   */
  private suspend fun storedCopy(form: AnnouncementFormState, e: Exception): Announcement? {
    Log.w(TAG, "Editing the announcement failed, checking whether it was stored", e)
    return try {
      withTimeout(saveTimeoutMs) {
        val stored = eventsRepository.getEvent(eventId).announcementOrNull(announcementId)
        if (stored == null) markDeleted()
        stored?.takeIf { form.matches(it) }
      }
    } catch (_: TimeoutCancellationException) {
      Log.e(TAG, "The announcement could not be checked in time")
      null
    } catch (e: CancellationException) {
      throw e
    } catch (checkError: Exception) {
      Log.e(TAG, "The announcement could not be checked", checkError)
      null
    }
  }

  /** Sets the final deleted state: the event no longer holds the announcement. */
  private fun markDeleted() {
    _uiState.update {
      it.copy(announcement = null, isDeleted = true, isLoading = false, errorMsg = null)
    }
  }

  /**
   * Tells whether the current user can edit [announcement] of [event]: they must be a member of it
   * and their role must allow it (see [Event.canEditAnnouncement]). A non-member gets `false`
   * instead of the exception thrown by [Event.roleOf].
   */
  private fun canEdit(event: Event, announcement: Announcement): Boolean =
      userId in event.roles && event.canEditAnnouncement(userId, announcement)
}
