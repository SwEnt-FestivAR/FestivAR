// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.model.ar.ArAvailability
import com.android.festivar.model.ar.ArSupport
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.role.Permission
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val LOG_TAG = "ArEntryViewModel"

/** What the way into AR shows. */
sealed interface ArEntryUiState {
  /** The availability of AR or the camera permission is not known yet. */
  data object Checking : ArEntryUiState

  /**
   * The phone can run AR once Google Play Services for AR is installed or updated. The camera is
   * asked for after that.
   */
  data object NeedsInstall : ArEntryUiState

  /**
   * AR can run but the camera is not granted.
   *
   * @property refusedForGood the system no longer shows its dialog, so the camera can only be
   *   granted in the app settings.
   */
  data class NeedsCamera(val refusedForGood: Boolean) : ArEntryUiState

  /**
   * AR cannot be shown; the map is offered instead.
   *
   * @property canRetry the check could not tell whether this phone can do AR, so it may be run
   *   again. False means the phone cannot do AR.
   */
  data class Unavailable(val canRetry: Boolean) : ArEntryUiState

  /** AR can run and the camera is granted. */
  data object Ready : ArEntryUiState

  /**
   * The role of the user in the event does not let them see the AR view, or they are not a member
   * of it, or the event exists no more. The route leaves with no message, as the other screens of
   * the app do for a refused user.
   */
  data object Refused : ArEntryUiState
}

/**
 * Decides whether the user may go into AR: it asks [arSupport] when built and again on [retry], and
 * the route tells it about the camera permission. AR that cannot run gives
 * [ArEntryUiState.Unavailable] whatever the camera; a check that could not tell or that throws
 * gives it with a retry. A phone that lacks Google Play Services for AR gives
 * [ArEntryUiState.NeedsInstall], so that the AR view never starts without them. Otherwise the state
 * is [ArEntryUiState.Checking] until both answers are in, then [ArEntryUiState.Ready] with the
 * camera granted or [ArEntryUiState.NeedsCamera] without it.
 *
 * Before any of that, the role of [userId] in [eventId] must have [Permission.CAN_SEE_AR]. It is
 * read from [eventsRepository] when built, on [retry], and on [checkRole], which the route calls
 * each time the screen comes back. A refusal gives [ArEntryUiState.Refused] whatever the phone,
 * even while the AR view is open. Until the role is known the state stays
 * [ArEntryUiState.Checking]; a first read that fails gives [ArEntryUiState.Unavailable] with a
 * retry, and a later read that fails keeps the answer of the one before.
 *
 * @param arSupport tells whether this phone can show AR.
 * @param eventId the event whose AR view is opened.
 * @param userId the signed-in user, whose role in the event decides whether they may see it.
 * @param eventsRepository where the event, and the role of the user in it, is read.
 */
class ArEntryViewModel(
    private val arSupport: ArSupport,
    private val eventId: String,
    private val userId: String,
    private val eventsRepository: EventsRepository,
) : ViewModel() {
  private var availability: ArAvailability? = null
  private var cameraGranted: Boolean? = null
  private var refusedForGood = false
  // Whether the role lets the user see the AR view; null until a read answered.
  private var mayOpen: Boolean? = null
  // The read of the role failed and no read answered before it.
  private var roleUnknown = false

  private val _uiState = MutableStateFlow<ArEntryUiState>(ArEntryUiState.Checking)

  /** The one state of the screen. */
  val uiState: StateFlow<ArEntryUiState> = _uiState.asStateFlow()

  private var checkJob: Job? = null
  private var roleJob: Job? = null

  init {
    checkAvailability()
    checkRole()
  }

  /**
   * Runs the availability check again: after it could not tell, or when the user comes back from
   * the install of Google Play Services for AR. The role is read again too.
   */
  fun retry() {
    availability = null
    roleUnknown = false
    publish()
    checkAvailability()
    checkRole()
  }

  /**
   * Reads the role of the user in the event again, as the route does each time the screen comes
   * back: it may have been lowered meanwhile. A read still running is cancelled first.
   */
  fun checkRole() {
    roleJob?.cancel()
    roleJob = viewModelScope.launch {
      try {
        val event = eventsRepository.getEvent(eventId)
        // A non-member is refused, instead of the exception thrown by Event.canAct.
        mayOpen = userId in event.roles && event.canAct(userId, Permission.CAN_SEE_AR)
        roleUnknown = false
      } catch (e: CancellationException) {
        throw e
      } catch (_: NoSuchElementException) {
        // The event exists no more: there is nothing to show.
        mayOpen = false
      } catch (e: Exception) {
        Log.w(LOG_TAG, "Reading the role in the event failed", e)
        roleUnknown = mayOpen == null
      }
      publish()
    }
  }

  /**
   * Asks [arSupport] and publishes its answer. A check still running is cancelled first, so that
   * the answer on show is always the one of the newest check, whichever finishes last.
   */
  private fun checkAvailability() {
    checkJob?.cancel()
    checkJob = viewModelScope.launch {
      availability =
          try {
            arSupport.check()
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            Log.w(LOG_TAG, "AR availability check failed", e)
            ArAvailability.UNKNOWN
          }
      publish()
    }
  }

  /**
   * Whether the camera is granted right now, read by the route when the screen shows or comes back
   * from the settings. It keeps an earlier refusal for good while the camera is still not granted,
   * and forgets it once the camera is granted: a permission taken away later is asked for again.
   */
  fun onCameraChecked(granted: Boolean) {
    cameraGranted = granted
    if (granted) refusedForGood = false
    publish()
  }

  /**
   * The answer to a camera request. [rationaleBefore] and [rationaleAfter] are what the system said
   * about showing a rationale before the request and after the answer, and [answeredAtOnce] is
   * whether the answer came back too fast for anyone to have read a dialog.
   *
   * A refusal is for good, so that the user is sent to the settings, when the system stopped
   * recommending a rationale (true before, false after: this refusal was the last the system asks
   * about), or when it came back at once with no rationale, which means no dialog showed. A dialog
   * the user dismissed without answering also has no rationale on either side, but it took its
   * time, and it shows again the next time.
   */
  fun onCameraAnswered(
      granted: Boolean,
      rationaleBefore: Boolean,
      rationaleAfter: Boolean,
      answeredAtOnce: Boolean,
  ) {
    cameraGranted = granted
    refusedForGood = !granted && !rationaleAfter && (rationaleBefore || answeredAtOnce)
    publish()
  }

  private fun publish() {
    _uiState.value =
        when {
          mayOpen == false -> ArEntryUiState.Refused
          roleUnknown -> ArEntryUiState.Unavailable(canRetry = true)
          mayOpen == null -> ArEntryUiState.Checking
          availability == ArAvailability.UNSUPPORTED -> ArEntryUiState.Unavailable(canRetry = false)
          availability == ArAvailability.UNKNOWN -> ArEntryUiState.Unavailable(canRetry = true)
          availability == ArAvailability.NEEDS_INSTALL -> ArEntryUiState.NeedsInstall
          availability == null || cameraGranted == null -> ArEntryUiState.Checking
          cameraGranted == true -> ArEntryUiState.Ready
          else -> ArEntryUiState.NeedsCamera(refusedForGood)
        }
  }
}
