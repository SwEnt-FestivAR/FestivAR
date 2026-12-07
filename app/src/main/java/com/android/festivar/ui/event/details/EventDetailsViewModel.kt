package com.android.festivar.ui.event.details

// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.canKick
import com.android.festivar.model.event.canSetRole
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOG_TAG = "EventDetailsViewModel"

/**
 * What the current user can do on one member, offered in the dialog of this member.
 *
 * @property assignableRoles the roles the current user can give them, from the highest. It includes
 *   their current role when it could be given, so the picker marks it. Empty if none.
 * @property canKick whether the dialog offers to kick them.
 */
data class MemberPermissions(
    val assignableRoles: List<Role> = emptyList(),
    val canKick: Boolean = false,
) {
  /** Whether the window offers to change the role of this member. */
  val canChangeRole: Boolean
    get() = assignableRoles.isNotEmpty()
}

/**
 * What the current user can do on the Event Details screen, decided by their role in the event.
 * Everything is `false` or empty by default, so nothing is offered while the event loads or after
 * an error.
 *
 * @property canEditEvent whether the screen offers to edit (and close) the event.
 * @property canDeleteEvent whether the screen offers to delete the event.
 * @property canSeeMembers whether the screen shows the members of the event.
 * @property canSeeTasks whether the screen shows the number of open tasks and the "See tasks"
 *   button.
 * @property canManageRoles whether the role of the current user lets them change roles at all. What
 *   they can do on each member is in [members].
 * @property canSeeChats whether the screen shows the "Chats" row opening the chats of the event.
 * @property canLeaveEvent whether the screen offers to leave the event: every member but its owner.
 * @property members what the current user can do on each member, by [User.uid]. A member who is
 *   missing gets no action: [MemberPermissions] by default.
 */
data class EventDetailsPermissions(
    val canEditEvent: Boolean = false,
    val canDeleteEvent: Boolean = false,
    val canSeeMembers: Boolean = false,
    val canSeeTasks: Boolean = false,
    val canManageRoles: Boolean = false,
    val canSeeChats: Boolean = false,
    val canLeaveEvent: Boolean = false,
    val members: Map<String, MemberPermissions> = emptyMap(),
) {
  /** What the current user can do on the member [userId]: no action if they are unknown. */
  fun onMember(userId: String): MemberPermissions = members[userId] ?: MemberPermissions()
}

/**
 * UI state of the Event Details screen.
 *
 * @property event the loaded event, or null until loading succeeds.
 * @property permissions what the current user can do in the loaded event; nothing until it loads.
 * @property isUpdating true while a change of role, a kick or a leave is being saved, so a second
 *   tap does nothing. It stays true after the user has left, since the screen is left for good.
 * @property isDeleting true while the event is being deleted, so a second tap does nothing.
 * @property isDeleted true once the event is deleted; the screen then leaves.
 * @property isKicked true once a load finds that the current user is no longer a member of the
 *   event (e.g. they were kicked); the screen then leaves.
 * @property isGone true once a load finds that the event cannot be found (e.g. it was deleted); the
 *   screen then leaves.
 * @property hasLeft true once the current user has left the event; the screen then leaves.
 * @property errorMsg the string resource of the latest failure, or null. Without an [event], the
 *   loading failed; with one, a change or the deletion failed and the event shown is unchanged.
 */
data class EventDetailsUIState(
    val event: Event? = null,
    val permissions: EventDetailsPermissions = EventDetailsPermissions(),
    val isUpdating: Boolean = false,
    @StringRes val errorMsg: Int? = null,
    val isDeleting: Boolean = false,
    val isDeleted: Boolean = false,
    val isKicked: Boolean = false,
    val isGone: Boolean = false,
    val hasLeft: Boolean = false,
) {
  /**
   * Whether the event can be deleted now: only with the permission, and never while a deletion or
   * another change is running.
   */
  val canDelete: Boolean
    get() = permissions.canDeleteEvent && !isUpdating && !isDeleting

  /**
   * Whether the event can be left now: only with the permission, and never while a leave, a
   * deletion or another change is running.
   */
  val canLeave: Boolean
    get() = permissions.canLeaveEvent && !isUpdating && !isDeleting
}

/**
 * Loads and exposes the event shown by the Event Details screen.
 *
 * Loading starts when the screen calls [fetchEvent], each time it comes back to the foreground. A
 * reload keeps the event shown until its result. A failed reload clears the currently displayed
 * event and exposes [EventDetailsUIState.errorMsg] so the screen can show an error. A reload that
 * finds the current user is no longer a member sets [EventDetailsUIState.isKicked], and one that
 * cannot find the event sets [EventDetailsUIState.isGone], so the screen leaves. A load still
 * running when a newer load, a change of role, a kick, a leave or the deletion starts is cancelled
 * and never reaches the state. Its organizer can also delete the event with [deleteEvent], and
 * every other member can leave it with [leaveEvent].
 *
 * @param dataRepository repository giving access to the events repository used to retrieve the
 *   event, and deleting the event with its tasks and the links of its members.
 * @param eventId identifier of the event to load.
 * @param currentUserId identifier of the signed-in user, whose role in the event decides the
 *   [EventDetailsUIState.permissions].
 */
class EventDetailsViewModel(
    private val dataRepository: DataRepository,
    private val eventId: String,
    private val currentUserId: String,
) : ViewModel() {

  private val eventsRepository: EventsRepository = dataRepository.eventsRepository

  private val _uiState = MutableStateFlow(EventDetailsUIState())
  val uiState: StateFlow<EventDetailsUIState> = _uiState.asStateFlow()

  /** The load in progress, cancelled when a newer load, a change or the deletion starts. */
  private var fetchJob: Job? = null

  /**
   * Loads [eventId] and updates the UI state with either the event and the permissions of the
   * current user in it, or a loading error. The event already shown stays until the result; only
   * the previous error is cleared at the start. If the current user is no longer a member of the
   * event (e.g. they were kicked), the state only has [EventDetailsUIState.isKicked] set, with no
   * event, permissions or error. An event that cannot be found ([NoSuchElementException]) does the
   * same with [EventDetailsUIState.isGone]. Any other failure clears the event and its permissions
   * and sets the loading error. It cancels the previous load so an older result never overwrites a
   * newer one, and a cancelled load changes nothing, not even with an error. Does nothing while a
   * change is being saved or the event is being deleted.
   */
  fun fetchEvent() {
    if (_uiState.value.isUpdating || _uiState.value.isDeleting) return
    fetchJob?.cancel()
    fetchJob = viewModelScope.launch {
      _uiState.update { it.copy(errorMsg = null) }
      try {
        val event = eventsRepository.getEvent(eventId)
        // A repository that ignores cancellation still returns: stop before the older event (or
        // isKicked) overwrites a newer result.
        ensureActive()
        if (currentUserId !in event.roles) {
          _uiState.update { EventDetailsUIState(isKicked = true) }
        } else {
          _uiState.update { it.copy(event = event, permissions = permissionsIn(event)) }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: NoSuchElementException) {
        ensureActive()
        _uiState.update { EventDetailsUIState(isGone = true) }
      } catch (_: Exception) {
        // A cancelled load must not blank the event with its error either.
        ensureActive()
        _uiState.update {
          it.copy(
              event = null,
              permissions = EventDetailsPermissions(),
              errorMsg = R.string.event_details_fetch_error,
          )
        }
      }
    }
  }

  /**
   * Deletes the event, its tasks and the links of its members, then sets
   * [EventDetailsUIState.isDeleted] so the screen leaves. [EventDetailsUIState.isDeleting] stays
   * true after a success, since the screen is left for good. A failure keeps the event shown and
   * sets [EventDetailsUIState.errorMsg]. It cancels the load in progress, whose older event would
   * otherwise overwrite the shown one or replace it with the loading error; the load is not
   * restarted, so after a failed deletion the event from before that load stays until the next
   * [fetchEvent]. Does nothing unless [EventDetailsUIState.canDelete].
   */
  fun deleteEvent() {
    val before = _uiState.getAndUpdate {
      if (it.canDelete) it.copy(isDeleting = true, errorMsg = null) else it
    }
    if (!before.canDelete) return
    fetchJob?.cancel()

    viewModelScope.launch {
      try {
        dataRepository.deleteEvent(eventId)
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isDeleting = false) }
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error deleting event $eventId", e)
        _uiState.update {
          it.copy(isDeleting = false, errorMsg = R.string.event_details_delete_error)
        }
        return@launch
      }
      _uiState.update { it.copy(isDeleted = true) }
    }
  }

  /**
   * Gives [newRole] to the member [userId] and saves it, on the latest stored event so that changes
   * made meanwhile are kept.
   *
   * @param newRole The [Role] they get, among [MemberPermissions.assignableRoles].
   */
  fun changeRole(userId: String, newRole: Role) {
    save(R.string.event_details_change_role_failed) {
      val updated = eventsRepository.getEvent(eventId).setRole(currentUserId, userId, newRole)
      eventsRepository.editEvent(eventId, updated)
      updated
    }
  }

  /** Kicks the member [userId] out of the event with [DataRepository.kickMember]. */
  fun kickMember(userId: String) =
      save(R.string.event_details_kick_failed) {
        dataRepository.kickMember(eventId, currentUserId, userId)
        eventsRepository.getEvent(eventId)
      }

  /**
   * Leaves the event with [DataRepository.quitEvent], then sets [EventDetailsUIState.hasLeft] so
   * the screen leaves. [EventDetailsUIState.isUpdating] stays true after a success, since the
   * screen is left for good. A failure keeps the event shown and sets
   * [EventDetailsUIState.errorMsg]. Does nothing unless [EventDetailsPermissions.canLeaveEvent], so
   * never for the owner, and under the guard of [save].
   */
  fun leaveEvent() {
    if (!_uiState.value.permissions.canLeaveEvent) return
    save(R.string.event_details_leave_failed) {
      dataRepository.quitEvent(eventId, currentUserId)
      null
    }
  }

  /** Clears [EventDetailsUIState.errorMsg] once the screen has shown it. */
  fun clearError() = _uiState.update { it.copy(errorMsg = null) }

  /**
   * Runs [applyAndResult] unless the event is not loaded, another change is being saved or the
   * event is being deleted, then shows the event it returns with the permissions recomputed, or
   * sets [EventDetailsUIState.hasLeft] if it returns null (the user is out of the event, and
   * [EventDetailsUIState.isUpdating] stays true), or shows [failedMsg] if it fails.
   * [EventDetailsUIState.isUpdating] is set before the save starts, so a second tap does nothing
   * until it ends. It cancels the load in progress, whose older event would overwrite the saved one
   * or replace it with the loading error; the load is not restarted, so after a failed save the
   * event from before that load stays until the next [fetchEvent].
   */
  private fun save(@StringRes failedMsg: Int, applyAndResult: suspend () -> Event?) {
    val state = _uiState.value
    val canSave = state.event != null && !state.isUpdating && !state.isDeleting
    if (!canSave) return
    fetchJob?.cancel()
    _uiState.update { it.copy(isUpdating = true, errorMsg = null) }

    viewModelScope.launch {
      try {
        val saved = applyAndResult()
        _uiState.update {
          if (saved == null) it.copy(hasLeft = true)
          else it.copy(event = saved, permissions = permissionsIn(saved), isUpdating = false)
        }
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isUpdating = false) }
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error saving a change of event $eventId", e)
        _uiState.update { it.copy(isUpdating = false, errorMsg = failedMsg) }
      }
    }
  }

  /**
   * The permissions of the current user in [event].
   *
   * @throws IllegalArgumentException If the current user is not a member of [event].
   */
  private fun permissionsIn(event: Event): EventDetailsPermissions =
      EventDetailsPermissions(
          canEditEvent = event.canAct(currentUserId, Permission.CAN_EDIT_EVENT),
          canDeleteEvent = event.canAct(currentUserId, Permission.CAN_DELETE_EVENT),
          canSeeMembers = event.canAct(currentUserId, Permission.CAN_SEE_MEMBERS),
          canSeeTasks = event.canAct(currentUserId, Permission.CAN_SEE_TASK),
          canManageRoles = event.canAct(currentUserId, Permission.CAN_MANAGE_ROLES),
          canSeeChats = event.canAct(currentUserId, Permission.CAN_SEE_CHAT),
          canLeaveEvent = event.ownerId != currentUserId,
          members = event.members.associate { it.uid to memberPermissionsIn(event, it.uid) },
      )

  /** What the current user can do on the member [userId] of [event]. */
  private fun memberPermissionsIn(event: Event, userId: String): MemberPermissions =
      MemberPermissions(
          assignableRoles =
              Role.entries.reversed().filter { event.canSetRole(currentUserId, userId, it) },
          canKick = event.canKick(currentUserId, userId),
      )
}
