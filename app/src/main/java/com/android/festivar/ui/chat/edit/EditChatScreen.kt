// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.chat.edit

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.festivar.R
import com.android.festivar.ui.chat.ChatFormLabels
import com.android.festivar.ui.chat.ChatFormPreviewContent
import com.android.festivar.ui.chat.ChatFormScreen

/**
 * Edit-chat screen. It loads the chat through [viewModel] and reports completion to its caller;
 * navigation remains outside this screen.
 */
@Composable
fun EditChatScreen(
    viewModel: EditChatViewModel,
    onBack: () -> Unit,
    onChatSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
  ChatFormScreen(
      viewModel = viewModel,
      uiState = viewModel.uiState,
      onLoad = viewModel::load,
      onBack = onBack,
      onSaved = onChatSaved,
      onNameChange = viewModel::updateName,
      onToggleMember = viewModel::toggleMember,
      onRetryLoad = viewModel::load,
      onSubmit = viewModel::saveChat,
      labels = editChatLabels(),
      canSubmit = { it.canSave },
      errorMessage = { it.errorMsg },
      showRetry = { it.errorMsg == R.string.edit_chat_error_load_failed && it.chat == null },
      modifier = modifier,
  )
}

private fun editChatLabels() =
    ChatFormLabels(
        R.string.edit_chat_title,
        R.string.edit_chat_button,
        R.string.edit_chat_description,
        R.string.edit_chat_member_hint,
        R.string.edit_chat_discard_title,
    )

@Preview(name = "Edit chat", showBackground = true, heightDp = 800)
@Composable
internal fun EditChatScreenPreview() {
  ChatFormPreviewContent(editChatLabels())
}
