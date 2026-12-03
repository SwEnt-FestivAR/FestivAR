// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.mychats

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOG_TAG = "MyChatsViewModel"

/**
 * One event of My chats, with what its row shows about its last message.
 *
 * @property eventId The unique identifier of the event.
 * @property eventTitle The title of the event.
 * @property lastMessage The most recent message over the chats of the event the user can see, with
 *   its `sentAt` in the time zone of the ViewModel's clock, or `null` if nobody wrote yet.
 * @property lastMessageAuthor The stored [User] who sent [lastMessage], or `null` without message
 *   or when the author no longer exists.
 * @property isLastMessageOwn Whether the signed-in user sent [lastMessage], so that the row can say
 *   "You" instead of their name.
 */
data class MyChatsItem(
    val eventId: String,
    val eventTitle: String,
    val lastMessage: ChatMessage? = null,
    val lastMessageAuthor: User? = null,
    val isLastMessageOwn: Boolean = false,
)

/**
 * Represents the UI state of My chats.
 *
 * @property chats One item per event of the user with a chat they can see, the one with the most
 *   recent message first, and those without message last.
 * @property isLoading Whether the chats are currently being fetched.
 * @property errorMsg The string resource of the failed fetch, or `null` if there is no error. It
 *   stays until a fetch succeeds, so the screen can keep showing the error with a retry.
 */
data class MyChatsUIState(
    val chats: List<MyChatsItem> = emptyList(),
    val isLoading: Boolean = false,
    @StringRes val errorMsg: Int? = null,
) {
  /** Also true during the first load: the screen checks [isLoading] first. */
  val hasNoChats: Boolean
    get() = chats.isEmpty()
}

/**
 * ViewModel of My chats: one item per event of the signed-in user that has a chat they can see.
 *
 * Nothing is fetched until [refreshUIState] is called, which the screen does each time it is shown,
 * when the user pulls to refresh and when they click on "Retry". Until the first fetch, the UI
 * state is already loading.
 *
 * The General chat of an event (its identifier is the identifier of the event) is visible to every
 * member whose role may see the chats, whoever its members are. Any other chat is visible only to
 * its members. An event in which the user can see no chat at all is left out.
 *
 * @property dataRepository Gives the repositories of the chats, the events and the users.
 * @property currentUserId The unique identifier of the signed-in user.
 * @property clock Gives the time zone of the last messages' `sentAt`. The device's clock by
 *   default.
 */
class MyChatsViewModel(
    private val dataRepository: DataRepository,
    private val currentUserId: String,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

  private val eventsRepository: EventsRepository = dataRepository.eventsRepository
  private val usersRepository: UsersRepository = dataRepository.usersRepository

  // Loading from the start: nothing is fetched until the screen calls refreshUIState on resume, and
  // until then the screen must show its progress indicator, not its empty state.
  private val _uiState = MutableStateFlow(MyChatsUIState(isLoading = true))
  val uiState: StateFlow<MyChatsUIState> = _uiState.asStateFlow()

  /** The fetch of the chats in progress, cancelled when a newer one starts. */
  private var getMyChatsJob: Job? = null

  /**
   * Refreshes the UI state by fetching the chats from the repositories, e.g. when the screen is
   * shown again, or when the user pulls to refresh or retries.
   */
  fun refreshUIState() {
    getMyChats()
  }

  /**
   * Fetches the events of the user, their visible chats and the authors of the last messages, and
   * updates the UI state. Cancels the previous fetch, so that an older result never overwrites a
   * newer one. A failure keeps the chats already shown, and the error stays until a fetch succeeds.
   */
  private fun getMyChats() {
    getMyChatsJob?.cancel()
    _uiState.update { it.copy(isLoading = true) }
    getMyChatsJob = viewModelScope.launch {
      try {
        // Not every data repository has chats yet. Without them the fetch fails like any
        // other, so the screen shows its error instead of crashing.
        val chatRepository: ChatRepository =
            checkNotNull(dataRepository.chatRepository) { "Chat repository is not configured." }
        // getEventsForUser only returns events the user is a member of, and every member of
        // an Event has a role, so canAct cannot throw here.
        val events =
            eventsRepository.getEventsForUser(currentUserId).filter {
              it.canAct(currentUserId, Permission.CAN_SEE_CHAT)
            }
        val lastMessages = getLastMessages(chatRepository, events)
        val authors = getAuthors(lastMessages.mapNotNull { it.second?.authorId }.distinct())
        // A newer fetch may have cancelled this one while the repositories were fetching. A
        // repository that ignores cancellation still returns its data, so stop here before
        // these stale chats reach the UI state.
        ensureActive()

        val items =
            lastMessages
                .map { (event, lastMessage) -> event.toItem(lastMessage, authors) }
                .sortedByDescending { it.lastMessage?.sentAt?.toInstant() ?: Instant.MIN }
        _uiState.update { it.copy(chats = items, isLoading = false, errorMsg = null) }
      } catch (e: Exception) {
        // A cancelled fetch must not touch the state, whatever it failed with. A
        // CancellationException is never a load error, even from a repository, so rethrow it.
        ensureActive()
        if (e is CancellationException) throw e

        Log.e(LOG_TAG, "Error loading the chats of the user $currentUserId", e)
        _uiState.update { it.copy(isLoading = false, errorMsg = R.string.my_chats_load_failed) }
      }
    }
  }

  /**
   * Fetches, in parallel, the visible chats of each of [events] and returns each event that has at
   * least one, with the most recent last message over them (`null` if none has a message), in the
   * order of [events]. An event without any visible chat is left out.
   */
  private suspend fun getLastMessages(
      chatRepository: ChatRepository,
      events: List<Event>,
  ): List<Pair<Event, ChatMessage?>> = coroutineScope {
    events
        .map { event ->
          async {
            val visible = getChatsByIds(chatRepository, event).filter { it.isVisibleIn(event) }
            if (visible.isEmpty()) {
              null
            } else {
              val lastMessage =
                  visible
                      .mapNotNull { it.messages.lastOrNull() }
                      .maxByOrNull { it.sentAt.toInstant() }
              event to lastMessage
            }
          }
        }
        .awaitAll()
        .filterNotNull()
  }

  /** Whether the user sees this chat in [event]: its General chat, or one they are a member of. */
  private fun Chat.isVisibleIn(event: Event): Boolean =
      chatId == event.eventId || currentUserId in members

  /**
   * Fetches the chats listed in the `chatIds` of [event] in parallel. A chat that is missing, e.g.
   * one deleted while still listed in the event, is left out instead of failing the fetch. Any
   * other failure fails the fetch.
   */
  private suspend fun getChatsByIds(chatRepository: ChatRepository, event: Event): List<Chat> =
      coroutineScope {
        event.chatIds
            .map { id -> async { getChatOrNull(chatRepository, id, event.eventId) } }
            .awaitAll()
            .filterNotNull()
      }

  /** The chat with this [id] of the event [eventId], or `null` if it is missing. */
  private suspend fun getChatOrNull(
      chatRepository: ChatRepository,
      id: String,
      eventId: String,
  ): Chat? =
      try {
        chatRepository.getChat(id)
      } catch (e: NoSuchElementException) {
        Log.w(LOG_TAG, "The chat $id of event $eventId is missing", e)
        null
      }

  /**
   * Fetches the stored users with these [ids] in parallel, by their uid. A user who no longer
   * exists is left out instead of failing the fetch: their event is still shown, without author.
   * Any other failure fails the fetch.
   */
  private suspend fun getAuthors(ids: List<String>): Map<String, User> = coroutineScope {
    ids.map { id -> async { getAuthorOrNull(id) } }
        .awaitAll()
        .filterNotNull()
        .associateBy { it.uid }
  }

  /** The stored user with this [id], or `null` if they no longer exist. */
  private suspend fun getAuthorOrNull(id: String): User? =
      try {
        usersRepository.getUser(id)
      } catch (e: NoSuchElementException) {
        Log.w(LOG_TAG, "The author $id of a last message no longer exists", e)
        null
      }

  /** What the row of this event shows, with [lastMessage] put in the time zone of the clock. */
  private fun Event.toItem(lastMessage: ChatMessage?, authors: Map<String, User>): MyChatsItem =
      MyChatsItem(
          eventId = eventId,
          eventTitle = title,
          lastMessage =
              lastMessage?.copy(sentAt = lastMessage.sentAt.withZoneSameInstant(clock.zone)),
          lastMessageAuthor = lastMessage?.let { authors[it.authorId] },
          isLastMessageOwn = lastMessage?.authorId == currentUserId,
      )
}
