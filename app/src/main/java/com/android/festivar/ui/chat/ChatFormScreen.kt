// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.ViewModel
import com.android.festivar.R
import com.android.festivar.model.event.Event
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.dialogs.FestivarDiscardDialog
import com.android.festivar.ui.theme.AppTheme
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun <S : ChatFormUiState> ChatFormScreen(
    viewModel: ViewModel,
    uiState: StateFlow<S>,
    onLoad: () -> Unit,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onNameChange: (String) -> Unit,
    onToggleMember: (String) -> Unit,
    onRetryLoad: () -> Unit,
    onSubmit: () -> Unit,
    labels: ChatFormLabels,
    canSubmit: (S) -> Boolean,
    errorMessage: (S) -> Int?,
    showRetry: (S) -> Boolean,
    modifier: Modifier = Modifier,
) {
  val state by uiState.collectAsState()
  val currentOnSaved by rememberUpdatedState(onSaved)
  val currentOnBack by rememberUpdatedState(onBack)
  var showDiscardConfirmation by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(viewModel) { onLoad() }
  LaunchedEffect(state.isSaved) { if (state.isSaved) currentOnSaved() }
  LaunchedEffect(state.isAuthorized) { if (state.isAuthorized == false) currentOnBack() }

  val requestBack = {
    if (!state.isSaving) {
      if (state.needsDiscardConfirmation) showDiscardConfirmation = true else onBack()
    }
  }
  BackHandler(onBack = requestBack)

  ChatFormContent(
      form = state.form,
      event = state.event,
      members = state.members,
      selectedMemberIds = state.selectedMemberIds.toSet() + state.currentUserId,
      pinnedMemberIds = setOf(state.currentUserId),
      isLoading = state.isLoading,
      isEditable = state.isEditable,
      isSaving = state.isSaving,
      canSubmit = canSubmit(state),
      errorMessage = errorMessage(state),
      showRetry = showRetry(state),
      labels = labels,
      onBack = requestBack,
      onNameChange = onNameChange,
      onToggleMember = onToggleMember,
      onRetryLoad = onRetryLoad,
      onSubmit = onSubmit,
      modifier = modifier,
  )

  if (showDiscardConfirmation) {
    FestivarDiscardDialog(
        title = stringResource(labels.discardTitle),
        onConfirm = {
          showDiscardConfirmation = false
          onBack()
        },
        onDismiss = { showDiscardConfirmation = false },
        modifier = Modifier.testTag(ChatFormTestTags.DISCARD_DIALOG),
        confirmModifier = Modifier.testTag(ChatFormTestTags.DISCARD_BUTTON),
        dismissModifier = Modifier.testTag(ChatFormTestTags.KEEP_EDITING_BUTTON),
    )
  }
}

@Composable
internal fun ChatFormPreviewContent(labels: ChatFormLabels) {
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
        labels = labels,
        onBack = {},
        onNameChange = {},
        onToggleMember = {},
        onRetryLoad = {},
        onSubmit = {},
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun ChatFormPreview() {
  ChatFormPreviewContent(
      ChatFormLabels(
          R.string.create_chat_title,
          R.string.create_chat_button,
          R.string.create_chat_description,
          R.string.create_chat_member_hint,
          R.string.create_chat_discard_title,
      )
  )
}
