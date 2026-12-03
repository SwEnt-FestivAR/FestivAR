// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.chat.create

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.festivar.R
import com.android.festivar.model.event.Event
import com.android.festivar.model.user.User
import com.android.festivar.ui.chat.ChatFormContent
import com.android.festivar.ui.chat.ChatFormLabels
import com.android.festivar.ui.chat.ChatFormState
import com.android.festivar.ui.theme.AppTheme
import java.time.ZonedDateTime

/**
 * Create-chat screen. It loads the event members through [viewModel] and reports completion to its
 * caller; navigation remains outside this screen.
 */
@Composable
fun CreateChatScreen(
    viewModel: CreateChatViewModel,
    onBack: () -> Unit,
    onChatCreated: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsState()
  val currentOnChatCreated by rememberUpdatedState(onChatCreated)
  val currentOnBack by rememberUpdatedState(onBack)

  LaunchedEffect(viewModel) { viewModel.load() }
  LaunchedEffect(state.isCreated) { if (state.isCreated) currentOnChatCreated() }
  LaunchedEffect(state.isAuthorized) { if (state.isAuthorized == false) currentOnBack() }

  ChatFormContent(
      form = state.form,
      event = state.event,
      members = state.members,
      selectedMemberIds = state.selectedMemberIds.toSet() + state.currentUserId,
      pinnedMemberIds = setOf(state.currentUserId),
      isLoading = state.isLoading,
      isEditable = state.isEditable,
      isSaving = state.isCreating,
      canSubmit = state.canCreate,
      errorMessage = state.errorMsg,
      showRetry = state.errorMsg == R.string.create_chat_error_load_failed && state.event == null,
      labels =
          ChatFormLabels(
              R.string.create_chat_title,
              R.string.create_chat_button,
              R.string.create_chat_description,
              R.string.create_chat_member_hint,
          ),
      onBack = onBack,
      onNameChange = viewModel::updateName,
      onToggleMember = viewModel::toggleMember,
      onRetryLoad = viewModel::load,
      onSubmit = viewModel::createChat,
      modifier = modifier,
  )
}

@Preview(name = "Create chat", showBackground = true, heightDp = 800)
@Composable
internal fun CreateChatScreenPreview() {
  val owner = User("owner-1", name = "Marie", surname = "Daron")
  val member = User("member-1", name = "Noah", surname = "Favre")
  val event =
      Event(
          eventId = "event-1",
          ownerId = owner.uid,
          title = "Fête de l'Asso 2026",
          members = listOf(owner, member),
          startDate = ZonedDateTime.parse("2026-11-06T16:00:00+01:00"),
          endDate = ZonedDateTime.parse("2026-11-07T04:00:00+01:00"),
      )

  AppTheme {
    ChatFormContent(
        form = ChatFormState(name = "Bar crew", nameEdited = true),
        event = event,
        members = event.members,
        selectedMemberIds = setOf(owner.uid, member.uid),
        pinnedMemberIds = setOf(owner.uid),
        isLoading = false,
        isEditable = true,
        isSaving = false,
        canSubmit = true,
        errorMessage = null,
        showRetry = false,
        labels =
            ChatFormLabels(
                R.string.create_chat_title,
                R.string.create_chat_button,
                R.string.create_chat_description,
                R.string.create_chat_member_hint,
            ),
        onBack = {},
        onNameChange = {},
        onToggleMember = {},
        onRetryLoad = {},
        onSubmit = {},
    )
  }
}
