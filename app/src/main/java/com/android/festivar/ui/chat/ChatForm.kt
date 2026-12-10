// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.chat

import com.android.festivar.model.chat.CHAT_NAME_MAX_LENGTH
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.forms.FieldError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Name field shared by create and edit chat forms.
 *
 * @property name The name as typed. The saved value is [trimmedName].
 * @property nameEdited Whether the user has edited the field.
 */
data class ChatFormState(
    val name: String = "",
    val nameEdited: Boolean = false,
) {
  /** The name error, shown only after the user edits the field. */
  val nameError: FieldError?
    get() =
        when {
          !nameEdited -> null
          trimmedName.isEmpty() -> FieldError.EMPTY_CHAT_NAME
          trimmedName.length > CHAT_NAME_MAX_LENGTH -> FieldError.TOO_LONG_CHAT_NAME
          else -> null
        }

  /** Whether the name can be saved. */
  val isValid: Boolean
    get() = trimmedName.isNotEmpty() && trimmedName.length <= CHAT_NAME_MAX_LENGTH

  /** The name without surrounding whitespace. */
  val trimmedName: String
    get() = name.trim()
}

/** The name setter shared by create and edit chat ViewModels. */
interface ChatFormEditor {
  /** Applies a form change; the ViewModel decides when edits are allowed. */
  fun applyEdit(change: (ChatFormState) -> ChatFormState)

  /** Sets the name and marks it as edited. */
  fun updateName(name: String) = applyEdit { it.copy(name = name, nameEdited = true) }
}

/** Common state and validation rules shared by create-chat and edit-chat forms. */
interface ChatFormUiState {
  val event: Event?
  val form: ChatFormState
  val members: List<User>
  /** Selected IDs exclude the current user, who is included automatically. */
  val selectedMemberIds: List<String>
  val currentUserId: String
  val isLoading: Boolean
  val isSaving: Boolean
  val isSaved: Boolean
  val isAuthorized: Boolean?
  val needsDiscardConfirmation: Boolean

  /** Total selected members, including the current user. */
  val selectedMemberCount: Int
    get() = selectedMemberIds.size + if (currentUserId.isNotBlank()) 1 else 0

  /** Whether the required name and at least one other event member are selected. */
  val canSubmit: Boolean
    get() {
      val eventMemberIds = members.mapTo(mutableSetOf()) { it.uid }
      return event != null &&
          isAuthorized == true &&
          form.isValid &&
          currentUserId in eventMemberIds &&
          selectedMemberIds.isNotEmpty() &&
          selectedMemberIds.all { it != currentUserId && it in eventMemberIds } &&
          !isLoading &&
          !isSaving &&
          !isSaved
    }

  /** Whether the form can still be changed. */
  val isEditable: Boolean
    get() = !isSaving && !isSaved
}

internal fun <T : ChatFormUiState> MutableStateFlow<T>.applyChatFormEdit(
    change: (ChatFormState) -> ChatFormState,
    copyState: (T, ChatFormState) -> T,
) {
  update { state -> if (!state.isEditable) state else copyState(state, change(state.form)) }
}

internal fun <T : ChatFormUiState> MutableStateFlow<T>.toggleChatMember(
    userId: String,
    copyState: (T, List<String>) -> T,
) {
  update { state ->
    if (!state.isEditable) {
      state
    } else {
      val selected = state.toggleMember(userId) ?: return@update state
      copyState(state, selected)
    }
  }
}

internal fun Event.canManageChat(userId: String): Boolean =
    userId in roles && canAct(userId, Permission.CAN_CREATE_CHAT)

/** Returns the updated selection, or null if [userId] cannot be toggled. */
internal fun ChatFormUiState.toggleMember(userId: String): List<String>? {
  if (event == null || userId == currentUserId || members.none { it.uid == userId }) {
    return null
  }
  return if (userId in selectedMemberIds) selectedMemberIds - userId else selectedMemberIds + userId
}

/** Builds member IDs in event order, including the current user automatically. */
internal fun selectedChatMemberIds(
    members: List<User>,
    currentUserId: String,
    selectedMemberIds: List<String>,
): List<String> =
    members
        .asSequence()
        .map { it.uid }
        .filter { it == currentUserId || it in selectedMemberIds }
        .toList()
