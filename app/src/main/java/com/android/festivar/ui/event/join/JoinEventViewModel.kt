// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.join

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.JOIN_CODE_LENGTH
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOG_TAG = "JoinEventViewModel"

/**
 * An event a typed code matched.
 *
 * @property id the event identifier, passed back to [JoinEventViewModel.join] it.
 * @property name the event title shown in the result card.
 * @property start when it starts; the screen formats it, e.g. `Sat 17 Oct, 10:00`.
 * @property members how many people already belong to it.
 * @property isMember true when the signed-in person already belongs to it; the card then says so
 *   and its button opens the event, still through [JoinEventViewModel.join], which repairs a
 *   membership written on one side only.
 */
data class FoundEventUi(
    val id: String,
    val name: String,
    val start: ZonedDateTime,
    val members: Int,
    val isMember: Boolean = false,
)

/**
 * UI state of the join screen.
 *
 * @property code what was typed: uppercase letters and digits of the basic Latin alphabet, at most
 *   six.
 * @property isLookingUp whether the events of a complete code are being read, so the screen shows
 *   it: on a slow network nothing else would tell the person their code was taken.
 * @property matches every event the code matched, one card each; usually one, more when two event
 *   ids share their first six letters and digits, so the person picks the right one.
 * @property notFound true when six characters match no event.
 * @property isJoining whether a join is in progress, so a second tap is ignored.
 * @property joinedEventId the id of the event just joined, or `null`; once set the screen opens the
 *   event and [JoinEventViewModel.onEventOpened] consumes it.
 * @property errorRes the string resource of the message to show when the lookup or the join fails,
 *   or `null`; the raw exception text never reaches the screen.
 */
data class JoinEventUIState(
    val code: String = "",
    val isLookingUp: Boolean = false,
    val matches: List<FoundEventUi> = emptyList(),
    val notFound: Boolean = false,
    val isJoining: Boolean = false,
    val joinedEventId: String? = null,
    @StringRes val errorRes: Int? = null,
)

/**
 * Looks events up by their code as it is typed, and joins the chosen one as the signed-in person.
 *
 * @property userId The uid of the signed-in person who joins; their stored [User] is read by it.
 * @property dataRepository The repository used to look the events up and to join one, keeping the
 *   [Event] members and the [User] joined events consistent.
 */
class JoinEventViewModel(
    private val userId: String,
    private val dataRepository: DataRepository,
) : ViewModel() {

  private val eventsRepository: EventsRepository = dataRepository.eventsRepository
  private val usersRepository: UsersRepository = dataRepository.usersRepository
  private val _uiState = MutableStateFlow(JoinEventUIState())
  val uiState: StateFlow<JoinEventUIState> = _uiState.asStateFlow()

  /** The running lookup of the typed code, if any. */
  private var lookup: Job? = null

  /**
   * Keeps the letters and digits of [raw] an event id can hold, uppercased, and looks the code up
   * once complete. A letter with an accent or a digit of another script matches no id, so it is
   * dropped like a space instead of taking a cell.
   */
  fun setCode(raw: String) {
    val code = raw.filter(::isCodeCharacter).uppercase().take(JOIN_CODE_LENGTH)
    val current = _uiState.value
    // A keystroke that filtering drops changes nothing, unless the last attempt failed: retyping
    // the same code then retries.
    if (code == current.code && current.errorRes == null) return
    startLookUp(code)
  }

  /**
   * Looks the typed code up again, even unchanged: the screen calls it when the connection comes
   * back, since a lookup made offline only saw the events stored on the phone. Ignored, like
   * [setCode], while a join runs or once one succeeded.
   */
  fun lookUpAgain() = startLookUp(_uiState.value.code)

  /**
   * Shows [code] with no result yet and, once complete, looks it up in place of the previous
   * lookup. Ignored while a join runs or once one succeeded: a join keeps its code.
   */
  private fun startLookUp(code: String) {
    val current = _uiState.value
    if (current.isJoining || current.joinedEventId != null) return
    val isComplete = code.length == JOIN_CODE_LENGTH
    _uiState.update {
      it.copy(
          code = code,
          isLookingUp = isComplete,
          matches = emptyList(),
          notFound = false,
          errorRes = null,
      )
    }
    // The lookup of the previous code is stale now: a later keystroke owns the state.
    lookup?.cancel()
    lookup = if (isComplete) viewModelScope.launch { lookUp(code) } else null
  }

  /** Whether [character] is a letter or a digit of the basic Latin alphabet. */
  private fun isCodeCharacter(character: Char) =
      character in 'a'..'z' || character in 'A'..'Z' || character in '0'..'9'

  /**
   * Lists every event whose code is [code]. [setCode] cancels it when the code changes, so its
   * result always belongs to the typed code.
   */
  private suspend fun lookUp(code: String) {
    try {
      val matches = eventsRepository.getEventsByJoinCode(code).map(::cardOf)
      _uiState.update {
        it.copy(isLookingUp = false, matches = matches, notFound = matches.isEmpty())
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(LOG_TAG, "Error looking up the code $code", e)
      _uiState.update { it.copy(isLookingUp = false, errorRes = R.string.join_event_lookup_failed) }
    }
  }

  private fun cardOf(event: Event) =
      FoundEventUi(
          id = event.eventId,
          name = event.title,
          start = event.startDate,
          members = event.members.size,
          isMember = event.members.any { it.uid == userId },
      )

  /**
   * Makes the signed-in person a member of the matched event [eventId]. Ignored unless [eventId] is
   * among [JoinEventUIState.matches] and no join is running. A failure on a card the person already
   * belongs to reads as a failed open, not a failed join. An event deleted since the code matched
   * loses its card and is said to be gone: a retry could never succeed.
   *
   * The [Event] members are the source of truth: a member is not joined again, and a user side that
   * disagrees with them is repaired, so a join that stopped halfway never blocks the person.
   */
  fun join(eventId: String) {
    val state = _uiState.value
    val match = state.matches.firstOrNull { it.id == eventId }

    if (state.isJoining || match == null) return

    val failure =
        if (match.isMember) R.string.join_event_open_failed else R.string.join_event_join_failed

    _uiState.update { it.copy(isJoining = true, errorRes = null) }

    viewModelScope.launch {
      try {
        // Both sides are read again: joinEvent throws if either already holds the membership.
        val event =
            try {
              eventsRepository.getEvent(eventId)
            } catch (e: NoSuchElementException) {
              Log.w(LOG_TAG, "Event $eventId was deleted before it was joined", e)
              _uiState.update { state ->
                state.copy(
                    isJoining = false,
                    matches = state.matches.filterNot { it.id == eventId },
                    errorRes = R.string.join_event_gone,
                )
              }
              return@launch
            }
        val user = usersRepository.getUser(userId)
        val isMember = event.members.any { it.uid == userId }
        val hasJoined = eventId in user.joinedEvents

        when {
          // Neither side: a normal join.
          !isMember && !hasJoined -> dataRepository.joinEvent(eventId, userId)

          // A member for the event: only the user side is missing.
          isMember && !hasJoined -> usersRepository.editUser(userId, user.addJoinedEvent(eventId))

          // Not a member for the event: the user side is stale, drop it and join normally.
          !isMember && hasJoined -> {
            usersRepository.editUser(userId, user.removeJoinedEvent(eventId))
            dataRepository.joinEvent(eventId, userId)
          }

          // A member on both sides needs no write.
          else -> Unit
        }
        _uiState.update { it.copy(isJoining = false, joinedEventId = eventId) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error joining event $eventId", e)
        _uiState.update { it.copy(isJoining = false, errorRes = failure) }
      }
    }
  }

  /** Called by the screen once it navigated, so a re-entry does not open the event again. */
  fun onEventOpened() {
    _uiState.update { it.copy(joinedEventId = null) }
  }
}
