// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.details

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOG_TAG = "ChatDetailsViewModel"

/**
 * What the signed-in user may do on the chat details, from their role in the chat's event.
 *
 * @property canSeeChat whether they may see the chat. `true` until a load proves otherwise, so the
 *   screen is not left before the first load.
 * @property canEditChat whether the screen offers to edit the chat. Never true for the General
 *   chat.
 * @property canDeleteChat whether the screen offers to delete the chat. Never true for the General
 *   chat.
 */
data class ChatDetailsPermissions(
    val canSeeChat: Boolean = true,
    val canEditChat: Boolean = false,
    val canDeleteChat: Boolean = false,
)

/**
 * One member row.
 *
 * @property user the stored [User], or `User(uid)` if it no longer exists.
 * @property role their role in the event, or null if they are no longer a member of it.
 * @property isCurrentUser whether this is the signed-in user.
 */
data class ChatDetailsMember(
    val user: User,
    val role: Role? = null,
    val isCurrentUser: Boolean = false,
)

/**
 * UI state of the chat details screen.
 *
 * @property chat the loaded chat, or null until a load succeeds or if the user may not see it.
 * @property eventTitle the title of the chat's event.
 * @property members the members, highest role first, then by name.
 * @property permissions what the signed-in user may do.
 * @property isLoading true while a load runs, and before the first one.
 * @property isDeleting true while the chat is being deleted, so a second tap does nothing.
 * @property isDeleted true once the chat is deleted; the screen then leaves.
 * @property errorMsg the string resource of the failed deletion, or null. A failed load sets
 *   [hasLoadError] instead.
 * @property hasLoadError true when the latest load failed, until a load succeeds. The chat already
 *   loaded is kept.
 * @property isGone true when the latest load, or a deletion, found that the chat or its event no
 *   longer exists. The state then holds no chat and no members. It stays until a load succeeds.
 */
data class ChatDetailsUIState(
    val chat: Chat? = null,
    val eventTitle: String = "",
    val members: List<ChatDetailsMember> = emptyList(),
    val permissions: ChatDetailsPermissions = ChatDetailsPermissions(),
    val isLoading: Boolean = true,
    val isDeleting: Boolean = false,
    val isDeleted: Boolean = false,
    @StringRes val errorMsg: Int? = null,
    val hasLoadError: Boolean = false,
    val isGone: Boolean = false,
) {
  /** Whether the chat is the General chat of its event, whose id is the id of the event. */
  val isGeneralChat: Boolean
    get() = chat != null && chat.chatId == chat.eventId

  /** Whether the chat can be deleted now: with the right, and not while or after a deletion. */
  val canDelete: Boolean
    get() = chat != null && permissions.canDeleteChat && !isDeleting && !isDeleted
}

/**
 * Loads and exposes the chat shown by the chat details screen, and deletes it.
 *
 * Nothing is fetched until the screen calls [load].
 *
 * @param chatId the chat to show.
 * @param dataRepository gives the chat, event and user repositories, and deletes the chat.
 * @param currentUserId the signed-in user, whose role in the event decides the permissions.
 */
class ChatDetailsViewModel(
    private val chatId: String,
    private val dataRepository: DataRepository,
    private val currentUserId: String,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ChatDetailsUIState())
  val uiState: StateFlow<ChatDetailsUIState> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  /**
   * Loads the chat, its event, the permissions and the members. A user who may not see the chat
   * gets no chat and no members. A chat or event that no longer exists sets
   * [ChatDetailsUIState.isGone], which a success clears. Another failure keeps what is shown and
   * sets [ChatDetailsUIState.hasLoadError], which a success clears. A deletion error is kept. Does
   * nothing while a load runs or a deletion has started.
   */
  fun load() {
    if (loadJob?.isActive == true || _uiState.value.isDeleting) return
    _uiState.update { it.copy(isLoading = true) }
    loadJob = viewModelScope.launch {
      try {
        val (chat, event, permissions) = readChat()
        val members = if (permissions.canSeeChat) membersOf(chat, event) else emptyList()
        _uiState.update {
          it.copy(
              chat = chat.takeIf { permissions.canSeeChat },
              eventTitle = event.title,
              members = members,
              permissions = permissions,
              isLoading = false,
              hasLoadError = false,
              isGone = false,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: NoSuchElementException) {
        markGone(e)
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error loading chat $chatId", e)
        _uiState.update { it.copy(isLoading = false, hasLoadError = true) }
      }
    }
  }

  /**
   * Deletes the chat and unlinks it from its event, then sets [ChatDetailsUIState.isDeleted].
   * [ChatDetailsUIState.isDeleting] stays true after a success, since the screen is left for good.
   * The chat, its event and the permissions are read again first: a user who may no longer delete
   * the chat deletes nothing and gets the new permissions, with no error. A chat or event that no
   * longer exists sets [ChatDetailsUIState.isGone]. Another failure keeps the chat shown and sets
   * [ChatDetailsUIState.errorMsg]. Does nothing unless [ChatDetailsUIState.canDelete].
   */
  fun deleteChat() {
    val before = _uiState.getAndUpdate {
      if (it.canDelete) it.copy(isDeleting = true, errorMsg = null) else it
    }
    if (!before.canDelete) return

    viewModelScope.launch {
      try {
        val (chat, _, permissions) = readChat()
        if (!permissions.canDeleteChat) {
          Log.w(LOG_TAG, "The user may no longer delete chat $chatId")
          _uiState.update {
            it.copy(
                chat = chat.takeIf { permissions.canSeeChat },
                members = if (permissions.canSeeChat) it.members else emptyList(),
                permissions = permissions,
                isDeleting = false,
            )
          }
          return@launch
        }
        dataRepository.deleteChat(chatId)
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isDeleting = false) }
        throw e
      } catch (e: NoSuchElementException) {
        markGone(e)
        return@launch
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error deleting chat $chatId", e)
        _uiState.update {
          it.copy(isDeleting = false, errorMsg = R.string.chat_details_delete_failed)
        }
        return@launch
      }
      _uiState.update { it.copy(isDeleted = true) }
    }
  }

  /** Clears [ChatDetailsUIState.errorMsg] once the screen has shown it. */
  fun clearError() = _uiState.update { it.copy(errorMsg = null) }

  /** The chat, its event and the permissions of the current user in them, as just read. */
  private data class ChatRead(
      val chat: Chat,
      val event: Event,
      val permissions: ChatDetailsPermissions,
  )

  /** Reads the chat and its event, which throw [NoSuchElementException] if either is not stored. */
  private suspend fun readChat(): ChatRead {
    val chat = checkNotNull(dataRepository.chatRepository).getChat(chatId)
    val event = dataRepository.eventsRepository.getEvent(chat.eventId)
    return ChatRead(chat, event, permissionsIn(chat, event))
  }

  // The repositories throw NoSuchElementException for a chat or an event that is not stored.
  // isDeleted is kept: a load that was running when the user deleted the chat must not undo it.
  private fun markGone(e: NoSuchElementException) {
    Log.w(LOG_TAG, "Chat $chatId or its event exists no more", e)
    _uiState.update {
      ChatDetailsUIState(isLoading = false, isDeleted = it.isDeleted, isGone = true)
    }
  }

  /**
   * The permissions of the current user. A user who is not in the event, or not in a chat other
   * than the General chat, may not see it. [Event.canAct] throws for a non-member, hence the check.
   * Editing and deleting both need [Permission.CAN_CREATE_CHAT], since no permission of their own
   * exists, and are never allowed on the General chat.
   */
  private fun permissionsIn(chat: Chat, event: Event): ChatDetailsPermissions {
    val isGeneral = chat.chatId == chat.eventId
    val canSee =
        currentUserId in event.roles &&
            event.canAct(currentUserId, Permission.CAN_SEE_CHAT) &&
            (isGeneral || currentUserId in chat.members)
    val canEdit = canSee && !isGeneral && event.canAct(currentUserId, Permission.CAN_CREATE_CHAT)
    return ChatDetailsPermissions(
        canSeeChat = canSee,
        canEditChat = canEdit,
        canDeleteChat = canEdit,
    )
  }

  /**
   * The members of [chat], highest role first, then members with a name, then by name ignoring
   * case. The General chat has no stored members: it takes the members of the event who may see
   * chats.
   */
  private suspend fun membersOf(chat: Chat, event: Event): List<ChatDetailsMember> {
    val ids =
        if (chat.chatId == chat.eventId) {
          event.roles.keys.filter { event.canAct(it, Permission.CAN_SEE_CHAT) }
        } else {
          chat.members
        }
    val usersRepository = dataRepository.usersRepository
    return coroutineScope {
          ids.map { id ->
                async {
                  val user =
                      try {
                        usersRepository.getUser(id)
                      } catch (_: NoSuchElementException) {
                        User(id)
                      }
                  ChatDetailsMember(user, event.roles[id], isCurrentUser = id == currentUserId)
                }
              }
              .awaitAll()
        }
        .sortedWith(
            compareByDescending<ChatDetailsMember> { it.role?.ordinal ?: -1 }
                .thenBy { it.user.name.isBlank() && it.user.surname.isBlank() }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayName() }
        )
  }

  private fun ChatDetailsMember.displayName() = "${user.name} ${user.surname}".trim()
}
