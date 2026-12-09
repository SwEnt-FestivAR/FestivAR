// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.chat.create

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.festivar.R
import com.android.festivar.ui.chat.ChatFormLabels
import com.android.festivar.ui.chat.ChatFormPreviewContent
import com.android.festivar.ui.chat.ChatFormScreen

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
  ChatFormScreen(
      viewModel = viewModel,
      uiState = viewModel.uiState,
      onLoad = viewModel::load,
      onBack = onBack,
      onSaved = onChatCreated,
      onNameChange = viewModel::updateName,
      onToggleMember = viewModel::toggleMember,
      onRetryLoad = viewModel::load,
      onSubmit = viewModel::createChat,
      labels = createChatLabels(),
      canSubmit = { it.canCreate },
      errorMessage = { it.errorMsg },
      showRetry = { it.errorMsg == R.string.create_chat_error_load_failed && it.event == null },
      modifier = modifier,
  )
}

private fun createChatLabels() =
    ChatFormLabels(
        R.string.create_chat_title,
        R.string.create_chat_button,
        R.string.create_chat_description,
        R.string.create_chat_member_hint,
        R.string.create_chat_discard_title,
    )

@Preview(name = "Create chat", showBackground = true, heightDp = 800)
@Composable
internal fun CreateChatScreenPreview() {
  ChatFormPreviewContent(createChatLabels())
}
