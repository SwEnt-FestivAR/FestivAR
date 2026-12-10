// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.chat.edit

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.user.User
import com.android.festivar.ui.chat.ChatFormEditor
import com.android.festivar.ui.chat.ChatFormState
import com.android.festivar.ui.chat.ChatFormUiState
import com.android.festivar.ui.chat.applyChatFormEdit
import com.android.festivar.ui.chat.canManageChat
import com.android.festivar.ui.chat.selectedChatMemberIds
import com.android.festivar.ui.chat.toggleChatMember
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State displayed by the Edit chat screen. */
data class EditChatUiState(
    val chat: Chat? = null,
    override val event: Event? = null,
    override val form: ChatFormState = ChatFormState(),
    override val members: List<User> = emptyList(),
    /** Selected IDs exclude the current user, who is included automatically. */
    override val selectedMemberIds: List<String> = emptyList(),
    override val currentUserId: String = "",
    override val isLoading: Boolean = false,
    override val isSaving: Boolean = false,
    override val isSaved: Boolean = false,
    override val isAuthorized: Boolean? = null,
    @param:StringRes val errorMsg: Int? = null,
) : ChatFormUiState {
  override val needsDiscardConfirmation: Boolean
    get() {
      val originalChat = chat ?: return false
      val eventMemberIds = members.mapTo(mutableSetOf()) { it.uid }
      val originalSelectedMemberIds =
          originalChat.members.filter { it != currentUserId && it in eventMemberIds }.toSet()
      return !isSaved &&
          (form.trimmedName != originalChat.name.trim() ||
              selectedMemberIds.toSet() != originalSelectedMemberIds)
    }

  val canSave: Boolean
    get() = chat != null && canSubmit
}

private const val TAG = "EditChatViewModel"

/**
 * Loads an existing chat and edits its name and members.
 *
 * @param chatId Chat to edit. Must not be blank.
 * @param currentUserId Signed-in event member. Must not be blank.
 * @param dataRepository Repositories used to load and update the chat and its event.
 */
class EditChatViewModel(
    private val chatId: String,
    private val currentUserId: String,
    private val dataRepository: DataRepository,
) : ViewModel(), ChatFormEditor {

  init {
    require(chatId.isNotBlank()) { "chatId must not be blank" }
    require(currentUserId.isNotBlank()) { "currentUserId must not be blank" }
  }

  private val _uiState = MutableStateFlow(EditChatUiState(currentUserId = currentUserId))

  /** The state of the form and event members, read by the screen. */
  val uiState: StateFlow<EditChatUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  /** Loads the chat and its event once; a failed load can be retried. */
  fun load() {
    if (loadJob?.isActive == true || _uiState.value.chat != null) return
    _uiState.update { it.copy(isLoading = true, errorMsg = null) }
    loadJob = viewModelScope.launch {
      try {
        val chatRepository =
            dataRepository.chatRepository
                ?: throw IllegalStateException("Chat repository is not configured.")
        val chat = chatRepository.getChat(chatId)
        val event = dataRepository.eventsRepository.getEvent(chat.eventId)
        val isAuthorized = event.canManageChat(currentUserId)
        if (!isAuthorized) {
          _uiState.update { it.copy(isLoading = false, isAuthorized = false) }
          return@launch
        }
        val eventMemberIds = event.members.mapTo(mutableSetOf()) { it.uid }
        _uiState.update {
          it.copy(
              chat = chat,
              event = event,
              form = ChatFormState(name = chat.name),
              members = event.members,
              selectedMemberIds =
                  chat.members.filter { userId ->
                    userId != currentUserId && userId in eventMemberIds
                  },
              isLoading = false,
              isAuthorized = true,
              errorMsg = null,
          )
        }
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isLoading = false) }
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Error loading chat $chatId for editing", e)
        _uiState.update {
          it.copy(isLoading = false, errorMsg = R.string.edit_chat_error_load_failed)
        }
      }
    }
  }

  override fun applyEdit(change: (ChatFormState) -> ChatFormState) {
    _uiState.applyChatFormEdit(change) { state, form -> state.copy(form = form, errorMsg = null) }
  }

  /**
   * Selects or deselects an event member. The current user stays included automatically.
   *
   * @param userId ID of the event member to toggle.
   */
  fun toggleMember(userId: String) {
    _uiState.toggleChatMember(userId) { state, selected ->
      state.copy(selectedMemberIds = selected, errorMsg = null)
    }
  }

  /** Saves the edited chat once, preserving its identifier, event, and messages. */
  fun saveChat() {
    val before = _uiState.getAndUpdate { state ->
      if (state.canSave) state.copy(isSaving = true, errorMsg = null) else state
    }
    if (!before.canSave) return

    viewModelScope.launch {
      try {
        val event = dataRepository.eventsRepository.getEvent(checkNotNull(before.chat).eventId)
        if (!event.canManageChat(currentUserId)) {
          _uiState.update { it.copy(isSaving = false, isAuthorized = false) }
          return@launch
        }
        val chatRepository =
            dataRepository.chatRepository
                ?: throw IllegalStateException("Chat repository is not configured.")
        val memberIds =
            selectedChatMemberIds(before.members, currentUserId, before.selectedMemberIds)
        val updatedChat =
            before.chat.copy(
                name = before.form.trimmedName,
                members = memberIds,
            )
        chatRepository.editChat(chatId, updatedChat)
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isSaving = false) }
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Error saving chat $chatId", e)
        _uiState.update {
          it.copy(isSaving = false, errorMsg = R.string.edit_chat_error_save_failed)
        }
        return@launch
      }
      _uiState.update { it.copy(isSaving = false, isSaved = true, errorMsg = null) }
    }
  }
}
