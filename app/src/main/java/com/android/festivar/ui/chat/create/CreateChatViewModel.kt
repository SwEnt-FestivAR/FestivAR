// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.chat.create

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

/** State displayed by the Create chat screen. */
data class CreateChatUiState(
    override val event: Event? = null,
    override val form: ChatFormState = ChatFormState(),
    override val members: List<User> = emptyList(),
    /** Selected IDs exclude the current user, who is included automatically. */
    override val selectedMemberIds: List<String> = emptyList(),
    override val currentUserId: String = "",
    override val isLoading: Boolean = false,
    val isCreating: Boolean = false,
    val isCreated: Boolean = false,
    override val isAuthorized: Boolean? = null,
    @param:StringRes val errorMsg: Int? = null,
) : ChatFormUiState {
  override val isSaving: Boolean
    get() = isCreating

  override val isSaved: Boolean
    get() = isCreated

  override val needsDiscardConfirmation: Boolean
    get() = !isCreated && (form.trimmedName.isNotEmpty() || selectedMemberIds.isNotEmpty())

  val canCreate: Boolean
    get() = canSubmit
}

private const val TAG = "CreateChatViewModel"

/**
 * Loads an event's members and creates a named chat for that event.
 *
 * @param eventId Event whose members can join the chat. Must not be blank.
 * @param currentUserId Signed-in member, automatically included in the new chat. Must not be blank.
 * @param dataRepository Repositories used to load the event and create the linked chat.
 */
class CreateChatViewModel(
    private val eventId: String,
    private val currentUserId: String,
    private val dataRepository: DataRepository,
) : ViewModel(), ChatFormEditor {

  init {
    require(eventId.isNotBlank()) { "eventId must not be blank" }
    require(currentUserId.isNotBlank()) { "currentUserId must not be blank" }
  }

  private val _uiState = MutableStateFlow(CreateChatUiState(currentUserId = currentUserId))

  /** The state of the form and event members, read by the screen. */
  val uiState: StateFlow<CreateChatUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  /** Loads the event once; a failed load can be retried without losing the form name. */
  fun load() {
    if (loadJob?.isActive == true || _uiState.value.event != null) return
    _uiState.update { it.copy(isLoading = true, errorMsg = null) }
    loadJob = viewModelScope.launch {
      try {
        val event = dataRepository.eventsRepository.getEvent(eventId)
        val isAuthorized = event.canManageChat(currentUserId)
        if (!isAuthorized) {
          _uiState.update { it.copy(isLoading = false, isAuthorized = false) }
          return@launch
        }
        _uiState.update {
          it.copy(
              event = event,
              members = event.members,
              isLoading = false,
              isAuthorized = true,
              errorMsg = null,
          )
        }
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isLoading = false) }
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Error loading event $eventId for chat creation", e)
        _uiState.update {
          it.copy(isLoading = false, errorMsg = R.string.create_chat_error_load_failed)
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

  /** Creates the chat once and links it to its event through [DataRepository]. */
  fun createChat() {
    val before = _uiState.getAndUpdate { state ->
      if (state.canCreate) state.copy(isCreating = true, errorMsg = null) else state
    }
    if (!before.canCreate) return

    viewModelScope.launch {
      try {
        val event = dataRepository.eventsRepository.getEvent(eventId)
        if (!event.canManageChat(currentUserId)) {
          _uiState.update { it.copy(isCreating = false, isAuthorized = false) }
          return@launch
        }
        val chatRepository =
            dataRepository.chatRepository
                ?: throw IllegalStateException("Chat repository is not configured.")
        val memberIds =
            selectedChatMemberIds(before.members, currentUserId, before.selectedMemberIds)
        val chat =
            Chat(
                chatId = chatRepository.getNewUid(),
                eventId = eventId,
                name = before.form.trimmedName,
                members = memberIds,
            )
        dataRepository.createChat(chat)
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isCreating = false) }
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Error creating chat for event $eventId", e)
        _uiState.update {
          it.copy(isCreating = false, errorMsg = R.string.create_chat_error_save_failed)
        }
        return@launch
      }
      _uiState.update { it.copy(isCreating = false, isCreated = true, errorMsg = null) }
    }
  }
}
